package com.matura.app

import com.matura.app.data.BuiltInSets
import com.matura.app.data.SampleData
import com.matura.app.learn.Attempt
import com.matura.app.learn.Nagrody
import com.matura.app.learn.Odliczanie
import com.matura.app.learn.Outcome
import com.matura.app.learn.Podpisy
import com.matura.app.learn.Sesja
import com.matura.app.learn.Srs
import com.matura.app.learn.Udostepnianie
import com.matura.app.learn.Wplyw
import com.matura.app.model.Direction
import com.matura.app.model.Dorobek
import com.matura.app.model.Options
import com.matura.app.model.SaveData
import com.matura.app.model.ScoreRecord
import com.matura.app.learn.Odznaki
import com.matura.app.model.TaskKind
import com.matura.app.model.UiLanguage
import com.matura.app.model.WordProgress
import com.matura.app.ui.stanMenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Zdania menu, karty gracza i bloku nagrod: maja powtarzac liczby z ksiegi, nie wlasne. */
class PodpisyTest {
    private val pl = UiLanguage.PL
    private val dzien = 20_811
    private val kierunek = Direction.TERM_TO_DEF
    private val ids = SampleData.builtInSets().flatMap { z -> z.entries.map { it.id } }

    private fun postep(ile: Int, termin: Int) =
        ids.take(ile).associate { Srs.key(it, kierunek) to WordProgress(box = 1, dueDay = termin) }

    @Test
    fun `podpis sesji podaje liczby z planu`() {
        val plan = Sesja.zaplanuj(postep(3, dzien), ids, kierunek, dzien)
        val zdanie = Podpisy.sesji(plan, saNieznane = true, naJutro = 0, lang = pl)
        assertTrue(zdanie, zdanie.startsWith("Na dziś: 3 powtórki i "))
        assertTrue(zdanie, zdanie.contains("${plan.nowe.size} "))
        assertTrue(zdanie, zdanie.endsWith(" min"))
    }

    @Test
    fun `podpis ruszonej trasy mowi o tym, co zostalo, a nie o calym dniu`() {
        val plan = Sesja.zaplanuj(postep(3, dzien), ids, kierunek, dzien)
        val calosc = Podpisy.sesji(plan, saNieznane = true, naJutro = 0, lang = pl)
        val poKroku = Podpisy.sesji(plan, saNieznane = true, naJutro = 0, lang = pl, krok = 1)
        assertTrue(poKroku, poKroku.startsWith("Trasa zaczęta, zostało ok. "))
        fun minuty(z: String) = z.removeSuffix(" min").takeLastWhile { it.isDigit() }.toInt()
        assertTrue("$calosc / $poKroku", minuty(poKroku) < minuty(calosc))
        assertEquals(
            // Dochodzi sie tu takze samym DALEJ, wiec zdanie nie moze twierdzic, ze slowa sa zrobione.
            "Zostało samo podsumowanie trasy.",
            Podpisy.sesji(plan, saNieznane = true, naJutro = 0, lang = pl, krok = plan.kroki.lastIndex),
        )
    }

    @Test
    fun `pusty plan mowi, co czeka jutro, i nie zmysla zera`() {
        val plan = Sesja.zaplanuj(emptyMap(), emptyList(), kierunek, dzien)
        assertEquals("Na dziś nic nie czeka. Na jutro: 5 powtórek.", Podpisy.sesji(plan, false, 5, pl))
        assertEquals("Na dziś nic nie czeka.", Podpisy.sesji(plan, false, 0, pl))
    }

    @Test
    fun `na jutro liczy takze zalegle, a nie pozniejsze`() {
        val p = postep(2, dzien + 1) + mapOf(
            Srs.key(ids[5], kierunek) to WordProgress(box = 1, dueDay = dzien - 3),
            Srs.key(ids[6], kierunek) to WordProgress(box = 3, dueDay = dzien + 9),
        )
        assertEquals(3, Podpisy.naJutro(p, ids, kierunek, dzien))
    }

    @Test
    fun `nowe slowa omijaja znane i zmieniona kolejnosc nie powtarza hasla`() {
        val nowe = Podpisy.noweSlowa(BuiltInSets.all(), postep(4, dzien), kierunek)
        assertEquals(5, nowe.size)
        assertEquals(5, nowe.map { it.id }.toSet().size)
        assertTrue(nowe.none { it.id in ids.take(4) })
    }

    @Test
    fun `karta gracza jest jednym zdaniem z liczbami z ksiegi`() {
        val d = Dorobek(xp = 460, dzien = dzien, xpDzis = 25, seria = 4, seriaDzien = dzien - 1)
        val karta = Nagrody.stanKarty(d, Options(celDnia = 60), dzien, dzien)
        val zdanie = Podpisy.opisKarty(karta, pl, klikalna = true)
        assertTrue(zdanie, zdanie.startsWith("Etap 3 z 13: Klasówka. 460 z 500 XP. Dziś 25 z 60 XP. Seria dni: 4."))
        assertTrue(zdanie, zdanie.endsWith("Otwórz osiągnięcia."))
        assertFalse(Podpisy.opisKarty(karta, pl, klikalna = false).contains("Otwórz"))
    }

    // ---- blok nagrod ----------------------------------------------------------------------

    private fun proba(o: Outcome, zadanie: TaskKind = TaskKind.PRZYPOMNIENIE, id: String = ids[0]) =
        Attempt(id, kierunek, zadanie, o, "$id#$o")

    private fun nagroda(przed: Dorobek, po: Dorobek, wplywy: List<Wplyw> = emptyList()) = Nagrody.roznica(
        SaveData(dorobek = przed), SaveData(dorobek = po), wplywy, null, dzien,
    )

    @Test
    fun `runda bez zadnego sprawdzonego slowa mowi to wprost`() {
        val n = nagroda(Dorobek(), Dorobek())
        assertEquals(
            listOf("Ta runda nie sprawdziła żadnego słowa, więc XP stoi w miejscu."),
            Podpisy.wyjasnienia(n, emptyList(), pl),
        )
        assertEquals(
            listOf("Ta runda nie sprawdziła żadnego słowa, więc XP stoi w miejscu."),
            Podpisy.wyjasnienia(n, listOf(proba(Outcome.PRZERWANA)), pl),
        )
    }

    @Test
    fun `same pomylki nie dostaja zdania o zaliczonych slowach`() {
        val w = Podpisy.wyjasnienia(nagroda(Dorobek(), Dorobek()), listOf(proba(Outcome.BLEDNA)), pl)
        assertEquals(listOf("Słowa z pomyłką albo pokazaną odpowiedzią zaliczysz najwcześniej jutro."), w)
    }

    @Test
    fun `slowo wpisane dobrze po pomylce czeka do jutra, a nie jest juz zaliczone`() {
        val n = nagroda(Dorobek(), Dorobek())
        val czeka = listOf("Słowa z pomyłką albo pokazaną odpowiedzią zaliczysz najwcześniej jutro.")
        assertEquals(czeka, Podpisy.wyjasnienia(n, listOf(proba(Outcome.BLEDNA), proba(Outcome.POPRAWNA)), pl))

        // Pomylka z POPRZEDNIEJ rundy tego dnia: w tej rundzie sa same poprawne odpowiedzi.
        val zPomoca = mapOf(Srs.key(ids[0], kierunek) to WordProgress(mistakes = 1, assistedDay = dzien))
        assertEquals(czeka, Podpisy.wyjasnienia(n, listOf(proba(Outcome.POPRAWNA)), pl, zPomoca, dzien))
        val wczoraj = mapOf(Srs.key(ids[0], kierunek) to WordProgress(box = 1, mistakes = 1, assistedDay = dzien - 1))
        assertFalse(Podpisy.wyjasnienia(n, listOf(proba(Outcome.POPRAWNA)), pl, wczoraj, dzien) == czeka)
    }

    @Test
    fun `tryb wyboru nie obiecuje punktow na jutro`() {
        val w = Podpisy.wyjasnienia(
            nagroda(Dorobek(), Dorobek()), listOf(proba(Outcome.POPRAWNA, TaskKind.ROZPOZNANIE)), pl,
        ).single()
        assertTrue(w, w.contains("Gdy przyjdzie termin"))
        assertFalse(w, w.contains("jutro"))
    }

    @Test
    fun `wyjasnien nigdy nie ma wiecej niz trzy`() {
        val d = Dorobek(dzien = dzien, noweDzis = 40, wlasneDzis = 10, rozpoznaneDzis = 5)
        val n = nagroda(d, d).copy(
            limity = com.matura.app.learn.Limit.entries.toSet(), noweDzisPrzekroczone = true,
        )
        assertEquals(3, Podpisy.wyjasnienia(n, listOf(proba(Outcome.BLEDNA), proba(Outcome.POPRAWNA)), pl).size)
    }

    @Test
    fun `cel dnia ma jedno zdanie na kazdy stan`() {
        val baza = nagroda(Dorobek(), Dorobek(xp = 10, dzien = dzien, xpDzis = 10))
        assertEquals("Do celu dnia brakuje 20 XP.", Podpisy.celDnia(baza, pl))
        assertEquals("Cel dnia zaliczy następne słowo.", Podpisy.celDnia(baza.copy(xpDzisPo = 40), pl))
        assertEquals("Cel dnia zaliczony: 30 XP.", Podpisy.celDnia(baza.copy(xpDzisPo = 30, celZaliczony = true), pl))
        assertEquals(
            "Cel dnia 30 XP zaliczony. Dziś masz 45 XP, reszta to bonus.",
            Podpisy.celDnia(baza.copy(xpDzisPo = 45, celZaliczony = true), pl),
        )
    }

    @Test
    fun `cel zaliczony tuz przed zmiana doby nie jest dzisiejszym celem`() {
        val n = nagroda(Dorobek(), Dorobek()).copy(celZaliczonyTeraz = true, celZaliczony = false, xpDzisPo = 5)
        assertEquals("Cel zaliczony przed zmianą doby. W nowym dniu masz 5 z 30 XP.", Podpisy.celDnia(n, pl))
    }

    @Test
    fun `runda z punktami nigdy nie mowi, ze XP stoi w miejscu`() {
        val n = nagroda(Dorobek(), Dorobek(xp = 10, dzien = dzien, xpDzis = 10))
        assertEquals(emptyList<String>(), Podpisy.wyjasnienia(n, emptyList(), pl))
    }

    @Test
    fun `seria odzywa sie tylko w rundzie, ktora zaliczyla dzien`() {
        val n = nagroda(Dorobek(), Dorobek())
        assertNull(Podpisy.seria(n, pl))
        val teraz = n.copy(celZaliczonyTeraz = true, seriaPo = 5, dniNauki = 9)
        assertEquals("Seria dni: 5.", Podpisy.seria(teraz, pl))
        assertEquals("Pierwszy dzień zaliczony.", Podpisy.seria(teraz.copy(pierwszyDzien = true), pl))
        assertEquals("Dzień wolny wykorzystany. Seria trwa: 5.", Podpisy.seria(teraz.copy(wolneUzyte = 1), pl))
        assertEquals("Dwa dni wolne wykorzystane. Seria trwa: 5.", Podpisy.seria(teraz.copy(wolneUzyte = 2), pl))
        assertEquals("Nowa seria, dzień 1. Dni nauki razem: 9.", Podpisy.seria(teraz.copy(nowaSeria = true), pl))
    }

    // ---- menu i udostepnianie -------------------------------------------------------------

    @Test
    fun `powitanie XP widzi tylko dawny uczen przed pierwszym zaliczeniem`() {
        val nowy = SaveData(sets = BuiltInSets.all())
        assertNull(stanMenu(nowy, dzien, dzien).xpNaStart)
        val dawny = nowy.copy(progress = postep(3, dzien), dorobek = Dorobek(xp = 30))
        assertEquals(30, stanMenu(dawny, dzien, dzien).xpNaStart)
        // Dawny uczen bez punktow, ale z odznaka z zalozenia ksiegi, tez ma zobaczyc te karte.
        val zOdznaka = nowy.copy(dorobek = Dorobek(odznaki = mapOf("DNI_1" to Odznaki.DZIEN_SPRZED_KSIEGI)))
        assertEquals(0, stanMenu(zOdznaka, dzien, dzien).xpNaStart)
        // Nowy uczen, ktory zagral runde bez jednej zaliczonej odpowiedzi, dawnym nie jest.
        val bezZaliczen = nowy.copy(
            profile = nowy.profile.copy(gamesPlayed = 1),
            progress = mapOf(Srs.key(ids[0], kierunek) to WordProgress(assistedDay = dzien)),
        )
        assertNull("nowy uczen dostal karte o nauce z poprzedniej wersji", stanMenu(bezZaliczen, dzien, dzien).xpNaStart)
        val poRundzie = dawny.copy(dorobek = Dorobek(xp = 40, dzien = dzien, xpDzis = 10))
        assertNull(stanMenu(poRundzie, dzien, dzien).xpNaStart)
    }

    @Test
    fun `udostepniony wynik nie niesie nazwy gracza`() {
        val r = ScoreRecord("Kowalska", "Zdrowie", 910, 4, 9, 31, 0L)
        val tekst = Udostepnianie.wynik(
            "KLASYCZNY", r.setTitle, r.score, r.kills, r.bestStreak, true, Odliczanie.Dni(133), pl,
        )
        assertFalse(tekst.contains("Kowalska"))
        assertTrue(tekst, tekst.contains("910 pkt (nowy rekord), 31 trafień, seria 9"))
        assertTrue(tekst, tekst.contains("Do matury 133 dni."))
        assertTrue(tekst, tekst.endsWith(Udostepnianie.LINK))
    }
}
