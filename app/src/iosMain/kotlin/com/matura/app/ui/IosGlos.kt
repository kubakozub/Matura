package com.matura.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.matura.app.audio.SesjaAudio
import com.matura.app.platform.currentTimeMillis
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioEngine
import platform.Foundation.NSError
import platform.Foundation.NSLocale
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognitionResult
import platform.Speech.SFSpeechRecognitionTask
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFTranscription
import platform.UIKit.UIDevice
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_MSEC
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

/**
 * Tryb glosowy na iOS: SFSpeechRecognizer + AVAudioEngine.
 *
 *  - ciagly nasluch: po wyniku koncowym (albo limicie ~1 min na zadanie, ktory narzuca Apple)
 *    po krotkim odstepie rusza nowe zadanie; kazde ma wlasny numer [wypowiedz], wiec wynik
 *    czesciowy i koncowy tej samej wypowiedzi zaliczaja slowo najwyzej raz. Zadanie nie konczy
 *    sie samo po slowie, wiec po zaliczonej odpowiedzi zamyka je ekran ([zaliczono]): inaczej
 *    kazde nastepne slowo mialoby numer juz zaliczonej wypowiedzi i przepadalo;
 *  - rozpoznawanie na urzadzeniu, gdy iOS ma pobrany model jezyka, a gdy model offline nie jest
 *    pobrany (np. brak pakietu dyktowania EN na polskim iPhonie) — automatyczne zejscie na siec;
 *  - walidacja formatu wejscia przed `installTapOnBus`: w Kotlin/Native wyjatek Objective-C
 *    (`NSException` przy 0 Hz w symulatorze bez mikrofonu albo przy zmianie trasy Bluetooth)
 *    konczylby proces poza blokiem `try/catch`;
 *  - seria bledow pod rzad = drabinka wyczerpana -> [onExhausted] (ekran przechodzi na klawiature).
 */
@OptIn(ExperimentalForeignApi::class)
class IosGlos : Glos {

    override var mode by mutableStateOf(VoiceMode.UNAVAILABLE)
        private set
    override var listening by mutableStateOf(false)
        private set
    override var status by mutableStateOf("")
        private set
    override val oknoDostepne: Boolean = false
    override val maSilnik: Boolean get() = !wyczerpany && rozpoznawacz(jezyk) != null
    override val stan: VoiceStan
        get() = when {
            wyczerpany -> VoiceStan.BLAD
            !chceSluchac -> VoiceStan.BEZCZYNNY
            uruchamianie -> VoiceStan.URUCHAMIANIE
            listening -> VoiceStan.NASLUCH
            else -> VoiceStan.PONOWIENIE
        }
    override var wypowiedz: Int = 0
        private set

    // Te same domyslne teksty co na Androidzie; ekran gry podmienia je na wersje w jezyku interfejsu.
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
    override var tekstBrakModeluOnDevice: String = "Brak pakietu offline: %s — słucham przez sieć"

    override var onExhausted: (() -> Unit)? = null
    override var onBrakZgody: (() -> Unit)? = null

    private var silnikAudio: AVAudioEngine? = null
    private val rozpoznawacze = HashMap<String, SFSpeechRecognizer?>()
    /** Jezyki, dla ktorych `requiresOnDeviceRecognition = true` odrzucilo zadanie (brak pobranego pakietu). */
    private val bezPakietuOffline = HashSet<String>()
    private var zadanie: SFSpeechRecognitionTask? = null
    private var prosba: SFSpeechAudioBufferRecognitionRequest? = null
    private var tapZalozony = false

    private var jezyk = "pl-PL"
    private var podpowiedzi: List<String> = emptyList()
    private var kierunek = ""
    private var naWynik: ((List<String>, Boolean) -> Unit)? = null

    private var chceSluchac = false
    private var uruchamianie = false
    private var wyczerpany = false
    private var bledyPodRzad = 0
    private var ostatniStart = 0L
    /** Poczatek nasluchu w biezacym jezyku; osobno od [ostatniStart], ktory rusza sie z kazdym slowem. */
    private var ostatniJezyk = 0L
    /** Numer wyniku czesciowego: mowi, czy od danej chwili uczen cos jeszcze dopowiedzial. */
    private var nrCzesciowego = 0
    /** Zapisy biezacej wypowiedzi, ktore gra juz ocenila (patrz [zDopowiedzeniem]). */
    private var ocenione: List<String> = emptyList()
    /** Zapis biezacej wypowiedzi, ktory jest tylko koncowka odpowiedzi zaliczonej przed chwila. */
    private var reszta: String? = null
    private var zaliczona = ""
    private var odpowiedziZaliczonej: List<String> = emptyList()
    private var zaliczonoO = 0L
    private val dziennik = ArrayDeque<String>()

    private fun zapisz(co: String) {
        if (dziennik.size >= 40) dziennik.removeFirst()
        dziennik.addLast("${currentTimeMillis() % 100_000} $co")
    }

    private fun rozpoznawacz(tag: String): SFSpeechRecognizer? = rozpoznawacze.getOrPut(tag) {
        runCatching { SFSpeechRecognizer(locale = NSLocale(localeIdentifier = tag)) }.getOrNull()
    }

    private fun jezykDlaUcznia(tag: String) =
        if (tag.startsWith("pl")) tekstJezykPolski else tekstJezykAngielski

    override fun refresh() {
        val r = rozpoznawacz(jezyk)
        if (wyczerpany && (r?.available == true || currentTimeMillis() - ostatniStart > 3_000L)) {
            wyczerpany = false
            bledyPodRzad = 0
        }
        mode = when {
            r == null || !r.available -> VoiceMode.UNAVAILABLE
            r.supportsOnDeviceRecognition && jezyk !in bezPakietuOffline -> VoiceMode.ON_DEVICE
            else -> VoiceMode.ONLINE
        }
    }

    override fun start(
        language: String,
        biasing: List<String>,
        kierunek: String,
        onHeard: (List<String>, Boolean) -> Unit,
    ) {
        zatrzymajZadanie()
        jezyk = language
        podpowiedzi = biasing
        this.kierunek = kierunek
        naWynik = onHeard
        chceSluchac = true
        wyczerpany = false
        bledyPodRzad = 0
        status = ""
        ostatniJezyk = currentTimeMillis()
        zapisz("start $language kierunek=$kierunek")
        uruchom()
    }

    private fun uruchom() {
        if (!chceSluchac) return
        if (!zgodaNaGlos()) {
            zapisz("brak zgody")
            zatrzymajZadanie(zostawSilnik = false)
            status = tekstBrakZgody.wstaw("iOS")
            chceSluchac = false
            listening = false
            onBrakZgody?.invoke()
            return
        }
        val r = rozpoznawacz(jezyk)
        if (r == null) {
            porazka(tekstBrakPakietuJezyka.wstaw(jezykDlaUcznia(jezyk)), "brak rozpoznawacza $jezyk")
            return
        }
        if (!r.available) {
            porazka(tekstBrakSieci, "rozpoznawacz niedostepny $jezyk")
            return
        }
        uruchamianie = true
        try {
            if (!SesjaAudio.przygotuj(nagrywanie = true)) {
                uruchamianie = false
                porazka(tekstCiszy, "AVAudioSession nieaktywna")
                return
            }

            val req = SFSpeechAudioBufferRecognitionRequest()
            req.shouldReportPartialResults = true
            req.contextualStrings = podpowiedzi.take(100)
            val probujOffline = r.supportsOnDeviceRecognition && jezyk !in bezPakietuOffline
            req.requiresOnDeviceRecognition = probujOffline
            mode = if (probujOffline) VoiceMode.ON_DEVICE else VoiceMode.ONLINE

            val istniejacy = silnikAudio ?: AVAudioEngine().also { silnikAudio = it }
            val wejscieWstepne = istniejacy.inputNode
            if (tapZalozony) {
                runCatching { wejscieWstepne.removeTapOnBus(0u) }
                tapZalozony = false
            }
            val hwFormat = wejscieWstepne.inputFormatForBus(0u)
            val outFormat = wejscieWstepne.outputFormatForBus(0u)
            if (hwFormat.sampleRate <= 0.0 || hwFormat.channelCount == 0u ||
                outFormat.sampleRate <= 0.0 || outFormat.channelCount == 0u
            ) {
                uruchamianie = false
                porazka(tekstCiszy, "brak wejscia audio (${hwFormat.sampleRate} Hz)")
                return
            }
            // Po zmianie trasy audio (np. podlaczenie sluchawek Bluetooth) stary graf ma inne
            // probkowanie niz sprzet — swiezy AVAudioEngine zapobiega NSException w installTapOnBus.
            val silnik = if (hwFormat.sampleRate != outFormat.sampleRate) {
                if (istniejacy.running) istniejacy.stop()
                istniejacy.reset()
                AVAudioEngine().also { silnikAudio = it }
            } else {
                istniejacy
            }
            val wejscie = silnik.inputNode
            val format = wejscie.outputFormatForBus(0u)
            if (format.sampleRate <= 0.0 || format.channelCount == 0u) {
                uruchamianie = false
                porazka(tekstCiszy, "format wejscia niepoprawny po resecie")
                return
            }
            wejscie.installTapOnBus(0u, bufferSize = 1024u, format = format) { bufor, _ ->
                if (bufor != null) req.appendAudioPCMBuffer(bufor)
            }
            tapZalozony = true
            if (!silnik.running) {
                silnik.prepare()
                if (!silnik.startAndReturnError(null)) {
                    uruchamianie = false
                    porazka(tekstCiszy, "AVAudioEngine nie wystartowal")
                    return
                }
            }

            wypowiedz += 1
            val numer = wypowiedz
            prosba = req
            ostatniStart = currentTimeMillis()
            zadanie = r.recognitionTaskWithRequest(req) { wynik, blad ->
                naGlownym { obsluz(numer, wynik, blad) }
            }
            listening = true
            uruchamianie = false
            zapisz("nasluch #$numer ${mode.name}")
        } catch (t: Throwable) {
            uruchamianie = false
            porazka(tekstGlosNiedostepny.wstaw("iOS", t::class.simpleName ?: "?"), "wyjatek $t")
        }
    }

    private fun obsluz(numer: Int, wynik: SFSpeechRecognitionResult?, blad: NSError?) {
        // Spoznione wyniki zadania, ktore juz zastapilismy albo zatrzymalismy.
        if (numer != wypowiedz || !chceSluchac) return
        var wznowiono = false
        if (wynik != null) {
            bledyPodRzad = 0
            val alternatywy = buildList {
                add(wynik.bestTranscription.formattedString)
                for (t in wynik.transcriptions) (t as? SFTranscription)?.formattedString?.let(::add)
            }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            val koncowy = wynik.final
            val nowe = alternatywy.isNotEmpty() && !toReszta(alternatywy.first())
            if (nowe) naWynik?.invoke(zDopowiedzeniem(alternatywy, ocenione), koncowy)
            // Ekran zaliczyl odpowiedz i nastepne zadanie jest juz zamowione (patrz [zaliczono]).
            if (numer != wypowiedz) return
            if (koncowy) {
                wznowiono = true
                wznow("koniec wypowiedzi #$numer", opoznienieMs = 80L)
            } else if (alternatywy.isNotEmpty()) {
                czekajNaCisze(numer, alternatywy, ocenic = nowe)
            }
        }
        if (!wznowiono && blad != null) {
            // 301 = jawne anulowanie zadania (cancel).
            if (blad.code == 301L) return
            // 1110 = nie wykryto mowy (cisza) — normalny koniec tylko gdy zadanie trwalo >= 1 s.
            val cisza = blad.code == 1110L && currentTimeMillis() - ostatniStart >= 1_000L
            zapisz("blad ${blad.domain}/${blad.code} ${blad.localizedDescription}")
            if (mode == VoiceMode.ON_DEVICE && !cisza) {
                bezPakietuOffline.add(jezyk)
                status = tekstBrakModeluOnDevice.wstaw(jezykDlaUcznia(jezyk))
                wznow("fallback online $jezyk", opoznienieMs = 150L)
                return
            }
            if (!cisza) bledyPodRzad++
            if (bledyPodRzad >= MAKS_BLEDOW) {
                wyczerpany = true
                zatrzymajZadanie()
                chceSluchac = false
                listening = false
                status = tekstSilnikMilczy.wstaw(blad.domain ?: "?", blad.code.toString())
                onExhausted?.invoke()
            } else {
                wznow("po bledzie ${blad.code}", opoznienieMs = if (cisza) 80L else 300L)
            }
        }
    }

    /**
     * Cisza po slowie robi za wynik koncowy, tak jak na Androidzie. Zadanie Apple samo konczy sie
     * dopiero po okolo minucie, a slowo, od ktorego zaczyna sie dluzsza odpowiedz ("bluza" i
     * "bluza sportowa"), gra zalicza tylko z wyniku koncowego.
     *
     * Mikrofon slucha przy tym dalej, wiec "godny... zaufania" z zawahaniem w srodku zbiera sie
     * w jedna wypowiedz. Dopiero dluzsza cisza zaczyna nowe zadanie: bez tego kazda nastepna
     * proba doklejalaby sie do poprzedniej, nietrafionej.
     */
    private fun czekajNaCisze(numer: Int, alternatywy: List<String>, ocenic: Boolean) {
        nrCzesciowego += 1
        val nr = nrCzesciowego
        fun cisza() = chceSluchac && numer == wypowiedz && nr == nrCzesciowego
        if (ocenic) poMs(CISZA_PO_SLOWIE_MS) {
            if (cisza()) {
                zapisz("cisza po slowie #$numer")
                val doOceny = zDopowiedzeniem(alternatywy, ocenione)
                ocenione = ocenione + alternatywy
                naWynik?.invoke(doOceny, true)
            }
        }
        poMs(CISZA_PO_WYPOWIEDZI_MS) {
            if (cisza()) wznow("cisza po wypowiedzi #$numer", opoznienieMs = 80L)
        }
    }

    /** Koncowka zaliczonej odpowiedzi nie idzie do gry; to, co uczen powie po niej, juz tak. */
    private fun toReszta(uslyszane: String): Boolean {
        if (uslyszane == reszta) return true
        val swiezo = currentTimeMillis() - zaliczonoO < RESZTA_PO_ZALICZENIU_MS
        if (!swiezo || !resztaZaliczonej(uslyszane, zaliczona, odpowiedziZaliczonej)) return false
        reszta = uslyszane
        ocenione = ocenione + uslyszane
        return true
    }

    private fun poMs(ms: Long, co: () -> Unit) {
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, ms * NSEC_PER_MSEC.toLong()), dispatch_get_main_queue()) { co() }
    }

    /** Nowe zadanie rozpoznawania w tej samej sesji (Apple konczy kazde po wyniku albo ~1 min). */
    private fun wznow(powod: String, opoznienieMs: Long = 0L) {
        zapisz("wznowienie: $powod")
        zatrzymajZadanie(zostawSilnik = true)
        if (opoznienieMs <= 0L) {
            uruchom()
        } else {
            val oczekiwana = wypowiedz
            poMs(opoznienieMs) { if (chceSluchac && wypowiedz == oczekiwana) uruchom() }
        }
    }

    private fun porazka(komunikat: String, doDziennika: String) {
        zapisz(doDziennika)
        zatrzymajZadanie()
        status = komunikat
        chceSluchac = false
        listening = false
        wyczerpany = true
        onExhausted?.invoke()
    }

    private fun zatrzymajZadanie(zostawSilnik: Boolean = false) {
        wypowiedz += 1
        ocenione = emptyList()
        reszta = null
        if (!zostawSilnik) {
            val s = silnikAudio
            if (s != null) {
                if (tapZalozony) runCatching { s.inputNode.removeTapOnBus(0u) }
                tapZalozony = false
                runCatching { if (s.running) s.stop() }
            }
            silnikAudio = null
        }
        runCatching { prosba?.endAudio() }
        runCatching { zadanie?.cancel() }
        prosba = null
        zadanie = null
    }

    override fun przelaczJezyk(nowy: String): Boolean {
        if (nowy == jezyk) return true
        // Ten sam odstep co na Androidzie: seria przestawien w trybie losowym nie ma szarpac silnikiem.
        val teraz = currentTimeMillis()
        if (chceSluchac && teraz - ostatniJezyk < ODSTEP_JEZYKA_MS) return false
        ostatniJezyk = teraz
        jezyk = nowy
        if (chceSluchac) wznow("jezyk -> $nowy", opoznienieMs = 80L)
        return true
    }

    override fun zaliczono(odpowiedz: String, odpowiedzi: List<String>) {
        zaliczona = odpowiedz
        odpowiedziZaliczonej = odpowiedzi
        zaliczonoO = currentTimeMillis()
        if (chceSluchac) wznow("zaliczona wypowiedz #$wypowiedz", opoznienieMs = 80L)
    }

    override fun stop(powod: PowodStop) {
        zapisz("stop ${powod.name}")
        chceSluchac = false
        zatrzymajZadanie()
        listening = false
        status = ""
    }

    override fun release() = stop(PowodStop.NIEZNANY)

    override fun diagnostyka(): String = buildString {
        val r = rozpoznawacz(jezyk)
        appendLine("iOS ${UIDevice.currentDevice.systemVersion} · ${UIDevice.currentDevice.model}")
        appendLine("jezyk=$jezyk kierunek=$kierunek tryb=${mode.name} stan=${stan.name}")
        appendLine("rozpoznawacz: ${if (r == null) "brak" else "dostepny=${r.available} naUrzadzeniu=${r.supportsOnDeviceRecognition}"}")
        appendLine("zgoda: ${zgodaNaGlos()}  wypowiedz=#$wypowiedz  bledyPodRzad=$bledyPodRzad")
        appendLine("--- dziennik ---")
        dziennik.forEach { appendLine(it) }
    }

    private companion object {
        /** Tyle bledow (innych niz cisza) pod rzad i przechodzimy na klawiature. */
        const val MAKS_BLEDOW = 4
        /** Po takiej ciszy gra ocenia to, co uslyszala do tej pory. */
        const val CISZA_PO_SLOWIE_MS = 1_000L
        /** Po takiej ciszy nastepne slowa sa juz nowa wypowiedzia. */
        const val CISZA_PO_WYPOWIEDZI_MS = 2_500L
        /** Tak dlugo po zaliczeniu moze jeszcze dojsc koncowka tej samej odpowiedzi. */
        const val RESZTA_PO_ZALICZENIU_MS = 2_000L
    }
}

/** Podstawia argumenty w miejsce kolejnych "%s" (teksty komunikatow sa wspolne z Androidem). */
internal fun String.wstaw(vararg argumenty: String): String {
    var wynik = this
    for (a in argumenty) wynik = wynik.replaceFirst("%s", a)
    return wynik
}

@Composable
actual fun rememberGlos(): Glos {
    val glos = remember { IosGlos().also { it.refresh() } }
    DisposableEffect(glos) { onDispose { glos.release() } }
    return glos
}
