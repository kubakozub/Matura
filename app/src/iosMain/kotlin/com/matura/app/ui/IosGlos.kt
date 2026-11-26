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

/**
 * Tryb glosowy na iOS: SFSpeechRecognizer + AVAudioEngine.
 *
 * Duzo prostszy niz [VoiceInput] na Androidzie, bo iOS ma JEDEN silnik i nie ma kaprysow
 * uslug rozpoznawania roznych producentow — cala drabinka silnikow, wiazanie uslug i okno
 * systemowe nie maja tu odpowiednika. Zostaje to, czego wymaga ekran gry:
 *
 *  - ciagly nasluch: po wyniku koncowym (albo limicie ~1 min na zadanie, ktory narzuca Apple)
 *    od razu rusza nowe zadanie; kazde ma wlasny numer [wypowiedz], wiec wynik czesciowy
 *    i koncowy tej samej wypowiedzi zaliczaja slowo najwyzej raz;
 *  - rozpoznawanie na urzadzeniu, gdy iOS ma model jezyka (bez sieci), inaczej przez serwery Apple;
 *  - podpowiedzi slow z planszy (contextualStrings) — odpowiednik EXTRA_BIASING_STRINGS;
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
    override val maSilnik: Boolean get() = !wyczerpany && mode != VoiceMode.UNAVAILABLE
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

    private val silnikAudio by lazy { AVAudioEngine() }
    private val rozpoznawacze = HashMap<String, SFSpeechRecognizer?>()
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
        mode = when {
            r == null || !r.available -> VoiceMode.UNAVAILABLE
            r.supportsOnDeviceRecognition -> VoiceMode.ON_DEVICE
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
        zapisz("start $language kierunek=$kierunek")
        uruchom()
    }

    private fun uruchom() {
        if (!chceSluchac) return
        if (!zgodaNaGlos()) {
            zapisz("brak zgody")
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
            SesjaAudio.przygotuj()
            val req = SFSpeechAudioBufferRecognitionRequest()
            req.shouldReportPartialResults = true
            req.contextualStrings = podpowiedzi.take(100)
            if (r.supportsOnDeviceRecognition) req.requiresOnDeviceRecognition = true
            mode = if (r.supportsOnDeviceRecognition) VoiceMode.ON_DEVICE else VoiceMode.ONLINE

            val wejscie = silnikAudio.inputNode
            if (tapZalozony) { wejscie.removeTapOnBus(0u); tapZalozony = false }
            val format = wejscie.outputFormatForBus(0u)
            wejscie.installTapOnBus(0u, bufferSize = 1024u, format = format) { bufor, _ ->
                if (bufor != null) req.appendAudioPCMBuffer(bufor)
            }
            tapZalozony = true
            if (!silnikAudio.running) {
                silnikAudio.prepare()
                if (!silnikAudio.startAndReturnError(null)) {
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
        if (wynik != null) {
            bledyPodRzad = 0
            val alternatywy = buildList {
                add(wynik.bestTranscription.formattedString)
                for (t in wynik.transcriptions) (t as? SFTranscription)?.formattedString?.let(::add)
            }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            val koncowy = wynik.final
            if (alternatywy.isNotEmpty()) naWynik?.invoke(alternatywy, koncowy)
            if (koncowy) wznow("koniec wypowiedzi #$numer")
            return
        }
        if (blad != null) {
            // 1110 = nie wykryto mowy (cisza) — normalny koniec zadania, nie awaria.
            val cisza = blad.code == 1110L
            zapisz("blad ${blad.domain}/${blad.code} ${blad.localizedDescription}")
            if (!cisza) bledyPodRzad++
            if (bledyPodRzad >= MAKS_BLEDOW) {
                wyczerpany = true
                zatrzymajZadanie()
                chceSluchac = false
                listening = false
                status = tekstSilnikMilczy.wstaw(blad.domain ?: "?", blad.code.toString())
                onExhausted?.invoke()
            } else {
                wznow("po bledzie ${blad.code}")
            }
        }
    }

    /** Nowe zadanie rozpoznawania w tej samej sesji (Apple konczy kazde po wyniku albo ~1 min). */
    private fun wznow(powod: String) {
        zapisz("wznowienie: $powod")
        zatrzymajZadanie(zostawSilnik = true)
        uruchom()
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
        runCatching { prosba?.endAudio() }
        runCatching { zadanie?.cancel() }
        prosba = null
        zadanie = null
        if (!zostawSilnik) {
            if (tapZalozony) runCatching { silnikAudio.inputNode.removeTapOnBus(0u) }
            tapZalozony = false
            runCatching { if (silnikAudio.running) silnikAudio.stop() }
        }
    }

    override fun przelaczJezyk(nowy: String): Boolean {
        if (nowy == jezyk) return true
        // Ten sam odstep co na Androidzie: seria przestawien w trybie losowym nie ma szarpac silnikiem.
        if (chceSluchac && currentTimeMillis() - ostatniStart < ODSTEP_JEZYKA_MS) return false
        jezyk = nowy
        if (chceSluchac) wznow("jezyk -> $nowy")
        return true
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
