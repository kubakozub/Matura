package com.matura.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Zlozenie dwoch dostawcow [Glos]: [pierwszy] (silniki systemowe) i [zapasowy] (offline Vosk).
 *
 * Czysty Kotlin (zero odniesien do Androida), dzieki czemu cala maszyna przejecia sesji jest
 * testowalna zwyklym JUnitem:
 *  - na urzadzeniu bez uslugi rozpoznawania mowy (`!pierwszy.maSilnik`) start idzie od razu
 *    do [zapasowy] bez straty czasu;
 *  - na urzadzeniu z zepsuta / milczaca usluga (`pierwszy` wola `onExhausted` w trakcie rundy)
 *    i dostepnym modelem offline (`zapasowy.maSilnik`) sesja plynnie przechodzi na [zapasowy]
 *    bez przerywania gry i bez przechodzenia na klawiature;
 *  - na telefonie low-RAM albo bez rozpakowanych modeli (`!zapasowy.maSilnik`) dziala sam
 *    [pierwszy], a po wyczerpaniu drabinki ekran dostaje `onExhausted` (okno / klawiatura).
 */
class GlosZapasowy(
    private val pierwszy: Glos,
    private val zapasowy: Glos,
    private val przygotujZapasowy: ((String) -> Unit)? = null,
) : Glos {

    private var uzywaZapasowego by mutableStateOf(false)
    private var bazaWypowiedzi = 0

    private var ostatniJezyk = "pl-PL"
    private var ostatniePodpowiedzi: List<String> = emptyList()
    private var ostatniKierunek = ""
    private var ostatniCallback: ((List<String>, Boolean) -> Unit)? = null
    private var sesjaAktywna = false

    private val aktywny: Glos
        get() = if (uzywaZapasowego || !pierwszy.maSilnik) zapasowy else pierwszy

    init {
        pierwszy.onExhausted = { przejmijAlboZakoncz() }
        zapasowy.onExhausted = {
            sesjaAktywna = false
            onExhausted?.invoke()
        }
        pierwszy.onBrakZgody = {
            sesjaAktywna = false
            onBrakZgody?.invoke()
        }
        zapasowy.onBrakZgody = {
            sesjaAktywna = false
            onBrakZgody?.invoke()
        }
    }

    private fun przejmijAlboZakoncz() {
        val cb = ostatniCallback
        zapasowy.refresh()
        if (sesjaAktywna && !uzywaZapasowego && zapasowy.maSilnik && cb != null) {
            bazaWypowiedzi += pierwszy.wypowiedz + 1
            uzywaZapasowego = true
            zapasowy.start(
                language = ostatniJezyk,
                biasing = ostatniePodpowiedzi,
                kierunek = ostatniKierunek,
                onHeard = cb,
            )
        } else {
            sesjaAktywna = false
            onExhausted?.invoke()
        }
    }

    override val mode: VoiceMode get() = aktywny.mode
    override val listening: Boolean get() = aktywny.listening
    override val status: String get() = aktywny.status
    override val oknoDostepne: Boolean get() = pierwszy.oknoDostepne || zapasowy.oknoDostepne
    override val maSilnik: Boolean get() = pierwszy.maSilnik || zapasowy.maSilnik
    override val stan: VoiceStan get() = aktywny.stan
    override val wypowiedz: Int get() = bazaWypowiedzi + aktywny.wypowiedz

    override var tekstCiszy: String
        get() = aktywny.tekstCiszy
        set(v) { pierwszy.tekstCiszy = v; zapasowy.tekstCiszy = v }
    override var tekstInnySilnik: String
        get() = aktywny.tekstInnySilnik
        set(v) { pierwszy.tekstInnySilnik = v; zapasowy.tekstInnySilnik = v }
    override var tekstBrakMowy: String
        get() = aktywny.tekstBrakMowy
        set(v) { pierwszy.tekstBrakMowy = v; zapasowy.tekstBrakMowy = v }
    override var tekstBrakSieci: String
        get() = aktywny.tekstBrakSieci
        set(v) { pierwszy.tekstBrakSieci = v; zapasowy.tekstBrakSieci = v }
    override var tekstBrakPakietuJezyka: String
        get() = aktywny.tekstBrakPakietuJezyka
        set(v) { pierwszy.tekstBrakPakietuJezyka = v; zapasowy.tekstBrakPakietuJezyka = v }
    override var tekstBrakPakietu: String
        get() = aktywny.tekstBrakPakietu
        set(v) { pierwszy.tekstBrakPakietu = v; zapasowy.tekstBrakPakietu = v }
    override var tekstSilnikMilczy: String
        get() = aktywny.tekstSilnikMilczy
        set(v) { pierwszy.tekstSilnikMilczy = v; zapasowy.tekstSilnikMilczy = v }
    override var tekstGlosNiedostepny: String
        get() = aktywny.tekstGlosNiedostepny
        set(v) { pierwszy.tekstGlosNiedostepny = v; zapasowy.tekstGlosNiedostepny = v }
    override var tekstBrakZgody: String
        get() = aktywny.tekstBrakZgody
        set(v) { pierwszy.tekstBrakZgody = v; zapasowy.tekstBrakZgody = v }
    override var tekstJezykPolski: String
        get() = aktywny.tekstJezykPolski
        set(v) { pierwszy.tekstJezykPolski = v; zapasowy.tekstJezykPolski = v }
    override var tekstJezykAngielski: String
        get() = aktywny.tekstJezykAngielski
        set(v) { pierwszy.tekstJezykAngielski = v; zapasowy.tekstJezykAngielski = v }
    override var tekstBrakModeluOnDevice: String
        get() = aktywny.tekstBrakModeluOnDevice
        set(v) { pierwszy.tekstBrakModeluOnDevice = v; zapasowy.tekstBrakModeluOnDevice = v }
    override var tekstPrzygotowanie: String
        get() = zapasowy.tekstPrzygotowanie
        set(v) { pierwszy.tekstPrzygotowanie = v; zapasowy.tekstPrzygotowanie = v }
    override var tekstBrakModelu: String
        get() = zapasowy.tekstBrakModelu
        set(v) { pierwszy.tekstBrakModelu = v; zapasowy.tekstBrakModelu = v }
    override var tekstMalaPamiec: String
        get() = zapasowy.tekstMalaPamiec
        set(v) { pierwszy.tekstMalaPamiec = v; zapasowy.tekstMalaPamiec = v }
    override var tekstPrzelacznik: String
        get() = zapasowy.tekstPrzelacznik
        set(v) { pierwszy.tekstPrzelacznik = v; zapasowy.tekstPrzelacznik = v }

    override var onExhausted: (() -> Unit)? = null
    override var onBrakZgody: (() -> Unit)? = null

    override fun refresh() {
        pierwszy.refresh()
        zapasowy.refresh()
        if (!pierwszy.maSilnik && zapasowy.maSilnik) {
            uzywaZapasowego = true
            przygotujZapasowy?.invoke(ostatniJezyk)
        }
    }

    override fun start(
        language: String,
        biasing: List<String>,
        kierunek: String,
        onHeard: (List<String>, Boolean) -> Unit,
    ) {
        ostatniJezyk = language
        ostatniePodpowiedzi = biasing
        ostatniKierunek = kierunek
        ostatniCallback = onHeard
        sesjaAktywna = true

        if (!uzywaZapasowego && pierwszy.maSilnik) {
            zapasowy.stop(PowodStop.DOTKNIECIE)
            pierwszy.start(language, biasing, kierunek, onHeard)
        } else if (zapasowy.maSilnik) {
            pierwszy.stop(PowodStop.DOTKNIECIE)
            uzywaZapasowego = true
            zapasowy.start(language, biasing, kierunek, onHeard)
        } else {
            // Zaden nie jest gotowy: uruchom pierwszy (albo zapasowy), zeby wypisal czytelny komunikat.
            pierwszy.start(language, biasing, kierunek, onHeard)
        }
    }

    override fun przelaczJezyk(nowy: String): Boolean {
        ostatniJezyk = nowy
        return aktywny.przelaczJezyk(nowy)
    }

    override fun ustawSlownik(slowa: List<String>) {
        if (slowa.isNotEmpty()) ostatniePodpowiedzi = slowa
        aktywny.ustawSlownik(slowa)
    }

    override fun stop(powod: PowodStop) {
        sesjaAktywna = false
        pierwszy.stop(powod)
        zapasowy.stop(powod)
    }

    override fun release() {
        sesjaAktywna = false
        pierwszy.release()
        zapasowy.release()
    }

    override fun diagnostyka(): String =
        pierwszy.diagnostyka() + "\n\n--- zapasowy (offline) ---\n" + zapasowy.diagnostyka()
}
