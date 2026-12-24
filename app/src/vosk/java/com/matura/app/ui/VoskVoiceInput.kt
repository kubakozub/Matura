package com.matura.app.ui

import android.app.ActivityManager
import android.app.AppOpsManager
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.matura.app.BuildConfig
import java.io.File
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

/**
 * Rozpoznawanie mowy BEZ uslugi systemowej — wlasny mikrofon i model offline (Vosk).
 *
 * Implementuje wspolny interfejs [Glos], wiec wspolpracuje z [GlosZapasowy] oraz ekranem
 * gry bez dodatkowych adapterow.
 */
class VoskVoiceInput(private val context: Context) : Glos {

    override var mode by mutableStateOf(VoiceMode.UNAVAILABLE)
        private set
    override var listening by mutableStateOf(false)
        private set
    override var status by mutableStateOf("")
        private set

    override var oknoDostepne by mutableStateOf(false)
        private set

    /** Poziom dzwieku 0..1 na pasek glosu. Liczony z wlasnych probek, nie z onRmsChanged. */
    var poziomGlosu by mutableStateOf(0f)
        private set

    override var tekstCiszy: String = "Mikrofon milczy — wyłączony lub zajęty?"
    override var tekstInnySilnik: String = "próbuję innego silnika mowy…"
    override var tekstBrakMowy: String = "Nie rozpoznaję mowy — wpisz odpowiedź"
    override var tekstBrakSieci: String = "Brak internetu dla głosu — wpisz odpowiedź"
    override var tekstBrakPakietuJezyka: String = "Brak pakietu mowy: %s — wpisz odpowiedź"
    override var tekstBrakPakietu: String = "Brak pakietu mowy — wpisz odpowiedź"
    override var tekstSilnikMilczy: String = "Silnik mowy milczy (%s/%s) — wpisz odpowiedź"
    override var tekstGlosNiedostepny: String = "Głos niedostępny (%s/%s) — wpisz odpowiedź"
    override var tekstBrakZgody: String = "Brak zgody na mikrofon (%s)"
    override var tekstJezykPolski: String = "polski"
    override var tekstJezykAngielski: String = "angielski"
    override var tekstBrakModeluOnDevice: String = ""

    override var tekstPrzygotowanie: String = "Przygotowuję głos offline…"
    override var tekstBrakModelu: String = "Głos offline niedostępny — wpisz odpowiedź"
    override var tekstMalaPamiec: String = "Za mało pamięci na głos offline — wpisz odpowiedź"
    override var tekstPrzelacznik: String = "Mikrofon wyłączony przełącznikiem prywatności"

    override var onExhausted: (() -> Unit)? = null
    override var onBrakZgody: (() -> Unit)? = null

    override var wypowiedz = 0
        private set

    override val stan: VoiceStan
        get() = stanSesji(chceNasluchu, przygotowanie, cokolwiekSlychac, wyczerpany)

    override val maSilnik: Boolean
        get() = !wyczerpany && !malaPamiec && modelWPakiecie

    // ---- stan wewnetrzny -------------------------------------------------------------------

    private val handler = Handler(Looper.getMainLooper())
    private val dziennik = VoiceLog()

    private fun zapiszWDzienniku(co: String) {
        synchronized(dziennik) { dziennik.dodaj(System.currentTimeMillis(), co) }
    }

    @Volatile private var chceNasluchu = false
    @Volatile private var jezyk = "pl-PL"
    @Volatile private var slownik = VoskGrammar.PUSTY
    @Volatile private var pokolenie = 0
    @Volatile private var watek: Thread? = null
    @Volatile private var biezacyAudio: AudioRecord? = null
    @Volatile private var cokolwiekSlychac = false

    private var onHeard: ((List<String>, Boolean) -> Unit)? = null
    private var kierunek = ""
    private var wyczerpany = false
    private var przygotowanie = false
    private var ostatniStart = 0L
    @Volatile private var ostatniBlad = ""
    private var nieudaneProby = 0

    private val malaPamiec: Boolean by lazy { urzadzenieMaloplamieciowe() }
    private val modelWPakiecie: Boolean by lazy { KODY_JEZYKA.values.any { modelJestWPakiecie(it) } }

    init {
        try {
            if (BuildConfig.DEBUG) LibVosk.setLogLevel(LogLevel.WARNINGS)
            else LibVosk.vosk_set_log_level(-1)
        } catch (t: Throwable) {
            ostatniBlad = "LibVosk: " + t.javaClass.simpleName
        }
        oknoDostepne = sprawdzOkno()
    }

    // ---- sterowanie ------------------------------------------------------------------------

    override fun refresh() {
        oknoDostepne = sprawdzOkno()
        if (wyczerpany && nieudaneProby < MAX_PROB) wyczerpany = false
        if (malaPamiec) mode = VoiceMode.UNAVAILABLE
        else if (modelWPakiecie) mode = VoiceMode.ON_DEVICE
    }

    override fun start(
        language: String,
        biasing: List<String>,
        kierunek: String,
        onHeard: (List<String>, Boolean) -> Unit,
    ) {
        if (malaPamiec) {
            wyczerpane(tekstMalaPamiec, "mala pamiec")
            return
        }
        if (!modelWPakiecie) {
            wyczerpane(tekstBrakModelu, "brak modelu w pakiecie")
            return
        }
        stopWatek()
        this.jezyk = language
        this.kierunek = kierunek
        this.onHeard = onHeard
        this.slownik = VoskGrammar.zbuduj(biasing)
        if (slownik.slowa.isEmpty()) {
            wyczerpane(tekstBrakMowy, "pusta gramatyka")
            return
        }
        // Nowy start podnosi numer wypowiedzi tak jak w VoiceInput, zeby powtorzona po przerwie
        // ta sama odpowiedz nie zostala odrzucona jako duplikat poprzedniego przebiegu.
        wypowiedz += 1
        wyczerpany = false
        cokolwiekSlychac = false
        mode = VoiceMode.ON_DEVICE
        przygotowanie = true
        chceNasluchu = true
        listening = true
        status = ""
        poziomGlosu = 0f
        ostatniStart = android.os.SystemClock.elapsedRealtime()
        pokolenie += 1
        synchronized(dziennik) { dziennik.reset(System.currentTimeMillis()) }
        zapiszWDzienniku(
            "start (" + language + (if (kierunek.isEmpty()) "" else ", " + kierunek) +
                ", offline, slow " + slownik.slowa.size + ")",
        )
        log("start jezyk=" + language + " kierunek=" + kierunek + " slow=" + slownik.slowa.size +
            " sdk=" + Build.VERSION.SDK_INT)
        val moje = pokolenie
        val t = Thread({ petla(moje) }, "MaturaVosk")
        t.priority = Thread.NORM_PRIORITY + 1
        watek = t
        t.start()
    }

    override fun stop(powod: PowodStop) {
        log("stop " + powod.name + " (nasluch byl " + listening + ")")
        zapiszWDzienniku("stop: " + powod.name.lowercase())
        stopWatek()
        listening = false
        przygotowanie = false
        poziomGlosu = 0f
    }

    override fun release() {
        log("release")
        stop(PowodStop.NIEZNANY)
        onHeard = null
    }

    override fun przelaczJezyk(nowy: String): Boolean {
        if (!chceNasluchu || nowy == jezyk) return false
        val teraz = android.os.SystemClock.elapsedRealtime()
        if (teraz - ostatniStart < ODSTEP_JEZYKA_MS) {
            log("przelaczJezyk " + nowy + " odlozony — od startu " + (teraz - ostatniStart) + " ms")
            return false
        }
        jezyk = nowy
        ostatniStart = teraz
        cokolwiekSlychac = false
        zapiszWDzienniku("język -> " + nowy)
        log("przelaczJezyk -> " + nowy)
        return true
    }

    override fun ustawSlownik(slowa: List<String>) {
        val nowy = VoskGrammar.zbuduj(slowa)
        if (nowy.slowa.isEmpty() || nowy.json == slownik.json) return
        slownik = nowy
        log("slownik -> " + nowy.slowa.size + " slow")
    }

    fun przygotujWTle(language: String) {
        if (malaPamiec || !modelWPakiecie) return
        val kod = kodJezyka(language)
        Thread({ katalogGotowegoModelu(kod) }, "MaturaVoskPrep").apply {
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    // ---- watek nasluchu --------------------------------------------------------------------

    private fun petla(moje: Int) {
        var model: Model? = null
        var zaladowanyKod = ""
        var rozpoznawacz: Recognizer? = null
        var uzytySlownik = VoskGrammar.PUSTY
        var audio: AudioRecord? = null
        try {
            // Model rozpakowujemy i wczytujemy ZANIM otworzymy mikrofon: pierwsze rozpakowanie
            // zajmuje kilka sekund, wiec wyjscie z gry w tym oknie nie zostawia otwartego
            // AudioRecordu ani zapalonego wskaznika mikrofonu w tle.
            val kodPoczatkowy = kodJezyka(jezyk)
            naGlownym(moje) { przygotowanie = true; status = tekstPrzygotowanie }
            model = synchronized(zamekModelu) {
                if (!chceNasluchu || moje != pokolenie) null else wczytajModel(kodPoczatkowy)
            }
            if (!chceNasluchu || moje != pokolenie) return
            if (model == null) {
                naGlownym(moje) { wyczerpane(tekstBrakModelu, "model " + kodPoczatkowy + " nie wstal") }
                return
            }
            zaladowanyKod = kodPoczatkowy
            uzytySlownik = slownik
            rozpoznawacz = zbudujRozpoznawacz(model, uzytySlownik) ?: run {
                naGlownym(moje) { wyczerpane(tekstBrakModelu, "recognizer nie wstal") }
                return
            }
            if (!chceNasluchu || moje != pokolenie) return

            val mikrofon = otworzMikrofon(moje) ?: return
            audio = mikrofon
            biezacyAudio = mikrofon
            var proba = 0
            while (true) {
                try { mikrofon.startRecording() } catch (_: Throwable) {}
                if (mikrofon.recordingState == AudioRecord.RECORDSTATE_RECORDING) break
                proba += 1
                if (proba >= START_PROB || !chceNasluchu || moje != pokolenie) {
                    log("startRecording nieudane po " + proba + " probach")
                    naGlownym(moje) { wyczerpane(tekstCiszy, "mikrofon zajety") }
                    return
                }
                try { Thread.sleep(START_ODSTEP_MS) } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return
                }
            }
            naGlownym(moje) { przygotowanie = false; status = "" }

            val bufor = ShortArray(ROZMIAR_BUFORA)
            var probekWOdcinku = 0L
            var probekBezDzwieku = 0L
            var szczyt: Int
            var ciszaZgloszona = false

            while (chceNasluchu && moje == pokolenie && !Thread.currentThread().isInterrupted) {
                val kod = kodJezyka(jezyk)
                if (kod != zaladowanyKod) {
                    naGlownym(moje) { przygotowanie = true; status = tekstPrzygotowanie }
                    rozpoznawacz?.close()
                    rozpoznawacz = null
                    model?.close()
                    model = null
                    model = synchronized(zamekModelu) {
                        if (!chceNasluchu || moje != pokolenie) null else wczytajModel(kod)
                    }
                    if (!chceNasluchu || moje != pokolenie) return
                    if (model == null) {
                        naGlownym(moje) { wyczerpane(tekstBrakModelu, "model " + kod + " nie wstal") }
                        return
                    }
                    zaladowanyKod = kod
                    uzytySlownik = VoskGrammar.PUSTY
                    oproznijBufor(mikrofon, bufor)
                    naGlownym(moje) { przygotowanie = false; status = "" }
                }
                if (uzytySlownik.json != slownik.json) {
                    uzytySlownik = slownik
                    rozpoznawacz?.close()
                    rozpoznawacz = zbudujRozpoznawacz(model, uzytySlownik) ?: run {
                        naGlownym(moje) { wyczerpane(tekstBrakModelu, "recognizer nie wstal") }
                        return
                    }
                    probekWOdcinku = 0
                }
                val r = rozpoznawacz ?: run {
                    naGlownym(moje) { wyczerpane(tekstBrakModelu, "brak rozpoznawacza") }
                    return
                }

                val ile = mikrofon.read(bufor, 0, bufor.size)
                if (ile <= 0) {
                    if (!chceNasluchu || moje != pokolenie) return
                    log("read() = " + ile)
                    naGlownym(moje) {
                        if (ile == AudioRecord.ERROR_INVALID_OPERATION) brakZgody("read " + ile)
                        else wyczerpane(tekstCiszy, "read " + ile)
                    }
                    return
                }
                probekWOdcinku += ile

                szczyt = 0
                for (i in 0 until ile) {
                    val v = abs(bufor[i].toInt())
                    if (v > szczyt) szczyt = v
                }
                val poziom = poziomPaska(szczyt)
                naGlownym(moje) { poziomGlosu = poziom }
                if (szczyt > PROG_SYGNALU) {
                    probekBezDzwieku = 0
                    val byloCicho = ciszaZgloszona
                    ciszaZgloszona = false
                    if (!cokolwiekSlychac || byloCicho) {
                        cokolwiekSlychac = true
                        naGlownym(moje) {
                            nieudaneProby = 0
                            if (byloCicho) status = ""
                        }
                    }
                } else {
                    probekBezDzwieku += ile
                    if (!ciszaZgloszona && probekBezDzwieku > CISZA_PROBEK) {
                        ciszaZgloszona = true
                        val przelacznik = przelacznikPrywatnosci()
                        log("cisza absolutna " + (probekBezDzwieku / 16000) + " s, przelacznik=" + przelacznik)
                        zapiszWDzienniku("cisza (szczyt 0)")
                        naGlownym(moje) { status = if (przelacznik) tekstPrzelacznik else tekstCiszy }
                    }
                }

                // W gramatyce zamknietej zatwierdzamy WYLACZNIE wynik koncowy po bramce pewnosci
                // VoskGrammar.czytajWynik (PROG_PL / PROG_EN). Surowy PartialResult nie niesie
                // confidence, wiec kazdy niepusty czesciowy trafialby w dokladne slowo z planszy
                // ze score=1.0 i omijal bramke pewnosci.
                if (r.acceptWaveForm(bufor, ile)) {
                    val sekundy = probekWOdcinku / CZESTOTLIWOSC.toDouble()
                    probekWOdcinku = 0
                    val wynik = VoskGrammar.czytajWynik(
                        r.result, sekundy, uzytySlownik, kodJezyka(jezyk) == KOD_PL,
                    )
                    oddajKoncowy(moje, wynik, sekundy)
                }
            }
        } catch (t: Throwable) {
            log("watek nasluchu: " + t.javaClass.simpleName + " " + t.message)
            naGlownym(moje) { wyczerpane(tekstBrakModelu, t.javaClass.simpleName) }
        } finally {
            if (biezacyAudio === audio) biezacyAudio = null
            try { rozpoznawacz?.close() } catch (_: Throwable) {}
            try { model?.close() } catch (_: Throwable) {}
            try { audio?.stop() } catch (_: Throwable) {}
            try { audio?.release() } catch (_: Throwable) {}
            naGlownym(moje) { poziomGlosu = 0f }
        }
    }

    private fun oddajKoncowy(moje: Int, wynik: VoskGrammar.Wynik?, sekundy: Double) {
        if (wynik == null) {
            zapiszWDzienniku("cykl pusty")
            naGlownym(moje) { wypowiedz += 1 }
            return
        }
        val opis = "wynik %.0f conf/s %s".format(
            wynik.pewnoscNaSekunde, if (wynik.przyjete) "przyjety" else "ODRZUCONY",
        )
        zapiszWDzienniku(opis)
        log(opis + " (odcinek %.2f s)".format(sekundy))
        naGlownym(moje) {
            cokolwiekSlychac = true
            nieudaneProby = 0
            status = ""
            if (wynik.przyjete) onHeard?.invoke(wynik.hipotezy, true)
            wypowiedz += 1
        }
    }

    private fun naGlownym(moje: Int, co: () -> Unit) {
        handler.post {
            if (moje == pokolenie) co()
        }
    }

    private fun stopWatek() {
        chceNasluchu = false
        pokolenie += 1
        // Zatrzymanie AudioRecordu odblokowuje blokujace read() natychmiast.
        runCatching { biezacyAudio?.stop() }
        val t = watek ?: return
        watek = null
        t.interrupt()
        try { t.join(DOLACZENIE_MS) } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    // ---- mikrofon --------------------------------------------------------------------------

    private fun otworzMikrofon(moje: Int): AudioRecord? {
        val min = try {
            AudioRecord.getMinBufferSize(CZESTOTLIWOSC, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        } catch (_: Throwable) {
            AudioRecord.ERROR
        }
        if (min <= 0) {
            val komunikat = runCatching { tekstGlosNiedostepny.format("buf", 0) }.getOrDefault(tekstGlosNiedostepny)
            naGlownym(moje) { wyczerpane(komunikat, "getMinBufferSize " + min) }
            return null
        }
        val rozmiar = max(min * 4, ROZMIAR_BUFORA * 2 * 4)
        val audio = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                CZESTOTLIWOSC,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                rozmiar,
            )
        } catch (t: Throwable) {
            log("AudioRecord: " + t.javaClass.simpleName)
            naGlownym(moje) { brakZgody(t.javaClass.simpleName) }
            return null
        }
        if (audio.state != AudioRecord.STATE_INITIALIZED) {
            audio.release()
            naGlownym(moje) { brakZgody("state " + audio.state) }
            return null
        }
        return audio
    }

    private fun oproznijBufor(mikrofon: AudioRecord, bufor: ShortArray) {
        var rundy = 0
        while (rundy < MAX_OPROZNIEN) {
            val n = try {
                mikrofon.read(bufor, 0, bufor.size, AudioRecord.READ_NON_BLOCKING)
            } catch (_: Throwable) {
                return
            }
            if (n <= 0) return
            rundy += 1
        }
    }

    private fun przelacznikPrywatnosci(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        return try {
            ops.checkOpNoThrow(
                AppOpsManager.OPSTR_RECORD_AUDIO, Process.myUid(), context.packageName,
            ) == AppOpsManager.MODE_IGNORED
        } catch (_: Throwable) {
            false
        }
    }

    // ---- model -----------------------------------------------------------------------------

    private fun zbudujRozpoznawacz(model: Model?, slownik: VoskGrammar.Slownik): Recognizer? {
        val m = model ?: return null
        return try {
            Recognizer(m, CZESTOTLIWOSC.toFloat(), slownik.json).apply {
                setMaxAlternatives(VoskGrammar.MAX_ALTERNATIVES)
                setWords(true)
            }
        } catch (t: Throwable) {
            log("Recognizer: " + t.javaClass.simpleName + " " + t.message)
            null
        }
    }

    private fun wczytajModel(kod: String): Model? {
        val katalog = katalogGotowegoModelu(kod) ?: return null
        return try {
            val t0 = android.os.SystemClock.elapsedRealtime()
            val m = Model(katalog.absolutePath)
            log("model " + kod + " wczytany w " + (android.os.SystemClock.elapsedRealtime() - t0) + " ms")
            m
        } catch (t: Throwable) {
            ostatniBlad = "Model: " + t.javaClass.simpleName
            log("Model(" + katalog + "): " + t.javaClass.simpleName + " " + t.message)
            null
        }
    }

    private fun katalogBazowy(): File = context.noBackupFilesDir ?: context.filesDir

    private fun katalogGotowegoModelu(kod: String): File? {
        val cel = File(File(katalogBazowy(), KATALOG), kod)
        val znacznik = File(cel, ZNACZNIK)
        val oczekiwany = BuildConfig.VERSION_CODE.toString()
        if (znacznik.isFile && znacznik.readTextBezpiecznie() == oczekiwany) return cel
        return synchronized(zamekRozpakowania) {
            if (znacznik.isFile && znacznik.readTextBezpiecznie() == oczekiwany) return@synchronized cel
            try {
                cel.deleteRecursively()
                val bajty = rozpakuj(ZRODLO + "/" + kod, cel)
                if (bajty <= 0L) return@synchronized null
                znacznik.writeText(oczekiwany)
                log("model " + kod + " rozpakowany: " + (bajty / 1_000_000) + " MB do " + cel)
                cel
            } catch (t: Throwable) {
                ostatniBlad = "rozpakowanie: " + t.javaClass.simpleName
                log("rozpakowanie " + kod + ": " + t.javaClass.simpleName + " " + t.message)
                cel.deleteRecursively()
                null
            }
        }
    }

    private fun rozpakuj(sciezkaWPakiecie: String, cel: File): Long {
        val nazwy = context.assets.list(sciezkaWPakiecie) ?: return 0L
        if (nazwy.isEmpty()) {
            cel.parentFile?.mkdirs()
            return context.assets.open(sciezkaWPakiecie).use { we ->
                cel.outputStream().use { wy -> we.copyTo(wy, KOPIA_BUFOR) }
            }
        }
        cel.mkdirs()
        var suma = 0L
        for (nazwa in nazwy) suma += rozpakuj(sciezkaWPakiecie + "/" + nazwa, File(cel, nazwa))
        return suma
    }

    private fun modelJestWPakiecie(kod: String): Boolean = try {
        context.assets.list(ZRODLO + "/" + kod + "/am")?.isNotEmpty() == true
    } catch (_: Throwable) {
        false
    }

    private fun urzadzenieMaloplamieciowe(): Boolean = try {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
    } catch (_: Throwable) {
        false
    }

    // ---- drobiazgi -------------------------------------------------------------------------

    private fun wyczerpane(komunikat: String, powod: String) {
        log("wyczerpane: " + powod)
        zapiszWDzienniku("koniec: " + powod)
        ostatniBlad = powod
        nieudaneProby += 1
        chceNasluchu = false
        listening = false
        przygotowanie = false
        wyczerpany = true
        poziomGlosu = 0f
        status = komunikat
        onExhausted?.invoke()
    }

    private fun brakZgody(powod: String) {
        log("brak zgody: " + powod)
        zapiszWDzienniku("brak zgody")
        ostatniBlad = "zgoda/" + powod
        chceNasluchu = false
        listening = false
        przygotowanie = false
        poziomGlosu = 0f
        status = runCatching { tekstBrakZgody.format(powod) }.getOrDefault(tekstBrakZgody)
        onBrakZgody?.invoke()
    }

    private fun sprawdzOkno(): Boolean = try {
        val i = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.resolveActivity(context.packageManager) != null
    } catch (_: Throwable) {
        false
    }

    override fun diagnostyka(): String = buildString {
        append("Android ").append(Build.VERSION.SDK_INT)
        append(" · ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
        append("silnik: WBUDOWANY (Vosk, bez usługi systemowej)").append('\n')
        append("model w pakiecie: ").append(if (modelWPakiecie) "tak" else "NIE")
        append(" · mała pamięć: ").append(if (malaPamiec) "TAK" else "nie")
        append(" · okno: ").append(if (oknoDostepne) "tak" else "NIE").append('\n')
        for ((tag, kod) in KODY_JEZYKA) {
            val k = File(File(katalogBazowy(), KATALOG), kod)
            append(tag).append(": ")
            append(if (File(k, ZNACZNIK).isFile) "rozpakowany" else if (modelJestWPakiecie(kod)) "w pakiecie" else "brak")
            append(" · ")
        }
        append('\n')
        append("język: ").append(jezyk)
        append(" · kierunek: ").append(if (kierunek.isEmpty()) "—" else kierunek)
        append(" · słów w gramatyce: ").append(slownik.slowa.size).append('\n')
        append("stan: ").append(stan.name.lowercase())
        append(" · wypowiedź: ").append(wypowiedz)
        append(" · słychać dźwięk: ").append(if (cokolwiekSlychac) "tak" else "NIE")
        append(" · przełącznik prywatności: ").append(if (przelacznikPrywatnosci()) "TAK" else "nie").append('\n')
        append("ostatni błąd: ").append(ostatniBlad.ifEmpty { "—" })
        append(" · nieudanych prób: ").append(nieudaneProby).append('\n')
        append("— przebieg —\n").append(synchronized(dziennik) { dziennik.tekst() })
    }

    private fun log(co: String) {
        if (BuildConfig.DEBUG) Log.i(VOICE_TAG, "vosk: " + co)
    }

    private fun File.readTextBezpiecznie(): String = try {
        readText().trim()
    } catch (_: Throwable) {
        ""
    }

    internal companion object {
        const val CZESTOTLIWOSC = 16_000
        const val ROZMIAR_BUFORA = 3_200
        const val PROG_SYGNALU = 24
        const val CISZA_PROBEK = 3L * CZESTOTLIWOSC
        const val DOLACZENIE_MS = 120L
        const val MAX_OPROZNIEN = 25
        const val START_PROB = 3
        const val START_ODSTEP_MS = 120L
        const val MAX_PROB = 6

        const val KATALOG = "vosk"
        const val ZRODLO = "vosk"
        const val ZNACZNIK = ".gotowy"
        const val KOD_PL = "pl"
        const val KOPIA_BUFOR = 64 * 1024

        val KODY_JEZYKA = linkedMapOf("pl-PL" to "pl", "en-US" to "en")

        val zamekRozpakowania = Any()
        val zamekModelu = Any()

        fun kodJezyka(tag: String): String =
            KODY_JEZYKA[tag] ?: if (tag.startsWith("pl", ignoreCase = true)) "pl" else "en"

        fun poziomPaska(szczyt: Int): Float {
            if (szczyt <= 0) return 0f
            val db = 20.0 * log10(szczyt / 32768.0)
            return ((db + 48.0) / 48.0).coerceIn(0.0, 1.0).toFloat()
        }
    }
}

/** Trzyma [VoskVoiceInput] przy zyciu na czas ekranu i zwalnia mikrofon przy wyjsciu. */
@Composable
fun rememberVoskVoiceInput(context: Context): VoskVoiceInput {
    val voice = remember(context) { VoskVoiceInput(context).also { it.refresh() } }
    DisposableEffect(voice) { onDispose { voice.release() } }
    return voice
}
