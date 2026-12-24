package com.matura.app

import com.matura.app.ui.Glos
import com.matura.app.ui.GlosZapasowy
import com.matura.app.ui.PowodStop
import com.matura.app.ui.VoiceMode
import com.matura.app.ui.VoiceStan
import com.matura.app.ui.VoskGrammar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Testy maszyny przełączania [GlosZapasowy] (systemowy -> offline Vosk) oraz gramatyki z nawiasami.
 */
class GlosZapasowyTest {

    private class AtrapaGlosu(
        override var maSilnik: Boolean,
        override val mode: VoiceMode = VoiceMode.ON_DEVICE,
    ) : Glos {
        override var listening: Boolean = false
        override var status: String = ""
        override var oknoDostepne: Boolean = false
        override var stan: VoiceStan = VoiceStan.BEZCZYNNY
        override var wypowiedz: Int = 0

        override var tekstCiszy: String = ""
        override var tekstInnySilnik: String = ""
        override var tekstBrakMowy: String = ""
        override var tekstBrakSieci: String = ""
        override var tekstBrakPakietuJezyka: String = ""
        override var tekstBrakPakietu: String = ""
        override var tekstSilnikMilczy: String = ""
        override var tekstGlosNiedostepny: String = ""
        override var tekstBrakZgody: String = ""
        override var tekstJezykPolski: String = ""
        override var tekstJezykAngielski: String = ""
        override var tekstBrakModeluOnDevice: String = ""
        override var tekstPrzygotowanie: String = ""
        override var tekstBrakModelu: String = ""
        override var tekstMalaPamiec: String = ""
        override var tekstPrzelacznik: String = ""

        override var onExhausted: (() -> Unit)? = null
        override var onBrakZgody: (() -> Unit)? = null

        var starty = 0
        var ostatniSlownik: List<String> = emptyList()
        private var callback: ((List<String>, Boolean) -> Unit)? = null

        override fun refresh() {}
        override fun diagnostyka(): String = "atrapa($starty)"

        override fun start(
            language: String,
            biasing: List<String>,
            kierunek: String,
            onHeard: (List<String>, Boolean) -> Unit,
        ) {
            starty++
            wypowiedz++
            listening = true
            stan = VoiceStan.NASLUCH
            ostatniSlownik = biasing
            callback = onHeard
        }

        override fun przelaczJezyk(nowy: String): Boolean = true

        override fun ustawSlownik(slowa: List<String>) {
            ostatniSlownik = slowa
        }

        override fun stop(powod: PowodStop) {
            listening = false
            stan = VoiceStan.BEZCZYNNY
        }

        override fun release() {
            listening = false
        }

        fun symulujWynik(slowo: String) {
            callback?.invoke(listOf(slowo), true)
        }

        fun symulujWyczerpanie() {
            listening = false
            onExhausted?.invoke()
        }
    }

    @Test
    fun `gdy brak silnika systemowego start idzie od razu do Voska`() {
        val systemowy = AtrapaGlosu(maSilnik = false)
        val vosk = AtrapaGlosu(maSilnik = true)
        val zlozony = GlosZapasowy(systemowy, vosk)

        val uslyszane = mutableListOf<String>()
        zlozony.refresh()
        zlozony.start("pl-PL", listOf("łóżko"), "TERM_TO_DEF") { alt, _ ->
            uslyszane += alt.first()
        }

        assertEquals(0, systemowy.starty)
        assertEquals(1, vosk.starty)
        assertTrue(zlozony.listening)
        vosk.symulujWynik("łóżko")
        assertEquals(listOf("łóżko"), uslyszane)
    }

    @Test
    fun `wyczerpanie silnika systemowego plynnie przekazuje sesje do Voska z rosnacym numerem wypowiedzi`() {
        val systemowy = AtrapaGlosu(maSilnik = true, mode = VoiceMode.ONLINE)
        val vosk = AtrapaGlosu(maSilnik = true, mode = VoiceMode.ON_DEVICE)
        val zlozony = GlosZapasowy(systemowy, vosk)

        var zewnetrzneExhausted = 0
        zlozony.onExhausted = { zewnetrzneExhausted++ }

        val odebrane = mutableListOf<Pair<String, Int>>()
        zlozony.start("pl-PL", listOf("kolano"), "TERM_TO_DEF") { alt, _ ->
            odebrane += alt.first() to zlozony.wypowiedz
        }
        zlozony.ustawSlownik(listOf("głowa", "kolano"))

        systemowy.symulujWynik("kolano")
        val wypowiedzPrzed = odebrane.single().second

        // Silnik systemowy milczy / pada -> GlosZapasowy przejmuje na Vosku bez budzenia klawiatury.
        systemowy.symulujWyczerpanie()
        assertEquals(0, zewnetrzneExhausted)
        assertEquals(1, vosk.starty)
        assertEquals(listOf("głowa", "kolano"), vosk.ostatniSlownik)

        vosk.symulujWynik("kolano")
        assertEquals(2, odebrane.size)
        val wypowiedzPo = odebrane[1].second
        assertTrue(
            "Numer wypowiedzi po przejeciu musi rosnac ($wypowiedzPo <= $wypowiedzPrzed), " +
                "zeby to samo slowo nie zostalo odrzucone jako duplikat",
            wypowiedzPo > wypowiedzPrzed,
        )
    }

    @Test
    fun `gdy Vosk niedostepny wyczerpanie silnika systemowego dochodzi do ekranu`() {
        val systemowy = AtrapaGlosu(maSilnik = true)
        val vosk = AtrapaGlosu(maSilnik = false)
        val zlozony = GlosZapasowy(systemowy, vosk)

        var zewnetrzneExhausted = 0
        zlozony.onExhausted = { zewnetrzneExhausted++ }

        zlozony.start("en-US", listOf("apple"), "DEF_TO_TERM") { _, _ -> }
        systemowy.symulujWyczerpanie()

        assertEquals(0, vosk.starty)
        assertEquals(1, zewnetrzneExhausted)
        assertFalse(zlozony.listening)
    }

    @Test
    fun `gramatyka Vosk zawiera warianty bez nawiasowych dopowiedzen`() {
        val warianty = VoskGrammar.warianty("pociąg (ekspresowy), kolej (miejska)")
        assertTrue("Brak wariantu bez nawiasu 'pociąg' w: $warianty", "pociąg" in warianty)
        assertTrue("Brak wariantu bez nawiasu 'kolej' w: $warianty", "kolej" in warianty)
    }
}
