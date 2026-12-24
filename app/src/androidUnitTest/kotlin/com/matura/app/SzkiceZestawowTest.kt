package com.matura.app

import com.matura.app.data.PlikiJvm
import com.matura.app.data.Repository
import com.matura.app.data.SzkicZestawu
import com.matura.app.data.SzkiceZestawow
import com.matura.app.data.WierszSzkicu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Szkic edytora zestawow na dysku.
 *
 * Po co: stos ekranow zyje tylko w pamieci. Uczen w polowie wpisywania zestawu przechodzi do
 * slownika, system ubija gre i po powrocie aplikacja stoi na ekranie startowym, a trzydziesci
 * wpisanych wierszy nie istnieje nigdzie. Szkic ma to przezyc, wiec tutaj kazdy test konczy
 * sie NOWYM obiektem nad tym samym katalogiem: tak wyglada restart procesu.
 */
class SzkiceZestawowTest {

    /** Sklad dostaje katalog w konstruktorze, tak samo jak Repository w PersistenceTest. */
    @get:Rule
    val katalog = TemporaryFolder()

    private fun plik(nazwa: String) = File(katalog.root, nazwa)

    private fun poRestarcie() = SzkiceZestawow(PlikiJvm(katalog.root))

    private val nowy = SzkicZestawu(
        idZestawu = null,
        tytul = "Czasowniki nieregularne",
        jezykHasel = "English",
        jezykTlumaczen = "Polski",
        wiersze = listOf(
            WierszSzkicu("go", "iść"),
            WierszSzkicu("went", ""),
            WierszSzkicu("", ""),
        ),
    )

    private val poprawiany = SzkicZestawu(
        idZestawu = "user-1",
        tytul = "Moje słówka",
        jezykHasel = "English",
        jezykTlumaczen = "Polski",
        wiersze = listOf(WierszSzkicu("dog", "pies, piesek", "u0123456789ab")),
    )

    @Test
    fun `szkic przezywa restart razem z pustymi i niepelnymi wierszami`() {
        assertTrue(SzkiceZestawow(PlikiJvm(katalog.root)).zapisz(nowy))

        assertEquals(nowy, poRestarcie().wczytaj(null))
        assertTrue(plik(SzkiceZestawow.FILE_NAME).exists())
        assertFalse("plik tymczasowy zostal po udanym zapisie", plik(SzkiceZestawow.TEMP_NAME).exists())
    }

    @Test
    fun `wiersz szkicu pamieta identyfikator wpisu`() {
        // Bez identyfikatora przywrocony szkic bylby dla zapisu lista NOWYCH slow i gubil nauke
        // zestawu, ktory uczen tylko poprawial.
        SzkiceZestawow(PlikiJvm(katalog.root)).zapisz(poprawiany)

        assertEquals("u0123456789ab", poRestarcie().wczytaj("user-1")!!.wiersze.single().id)
    }

    @Test
    fun `bez szkicu nie ma czego wczytac i nie powstaje zaden plik`() {
        val szkice = SzkiceZestawow(PlikiJvm(katalog.root))

        assertNull(szkice.wczytaj(null))
        assertNull(szkice.wczytaj("user-1"))
        assertTrue(szkice.zestawyZeSzkicem().isEmpty())
        assertTrue("kasowanie szkicu, ktorego nie ma, tez jest udane", szkice.usun(null))
        assertFalse(plik(SzkiceZestawow.FILE_NAME).exists())
    }

    @Test
    fun `szkic innego zestawu zostaje nietkniety`() {
        // Niedokonczony NOWY zestaw czeka na przywrocenie, a uczen poprawia w tym czasie
        // literowke w innym. Przy jednym szkicu na caly plik poprawka nadpisywalaby po cichu
        // tamte wiersze.
        val szkice = SzkiceZestawow(PlikiJvm(katalog.root))
        szkice.zapisz(nowy)
        szkice.zapisz(poprawiany)

        val po = poRestarcie()
        assertEquals(nowy, po.wczytaj(null))
        assertEquals(poprawiany, po.wczytaj("user-1"))
        assertEquals(setOf(null, "user-1"), po.zestawyZeSzkicem())
    }

    @Test
    fun `nowsza wersja szkicu zastepuje starsza dla tego samego zestawu`() {
        val szkice = SzkiceZestawow(PlikiJvm(katalog.root))
        szkice.zapisz(nowy)
        val dalej = nowy.copy(wiersze = nowy.wiersze + WierszSzkicu("see", "widzieć"))
        szkice.zapisz(dalej)

        assertEquals(dalej, poRestarcie().wczytaj(null))
        assertEquals(setOf<String?>(null), poRestarcie().zestawyZeSzkicem())
    }

    @Test
    fun `skasowanie szkicu zostawia pozostale, a ostatni zabiera plik`() {
        val szkice = SzkiceZestawow(PlikiJvm(katalog.root))
        szkice.zapisz(nowy)
        szkice.zapisz(poprawiany)

        assertTrue(szkice.usun(null))
        assertNull(poRestarcie().wczytaj(null))
        assertEquals(poprawiany, poRestarcie().wczytaj("user-1"))

        assertTrue(szkice.usun("user-1"))
        assertFalse("po ostatnim szkicu nie ma zostac pusty plik", plik(SzkiceZestawow.FILE_NAME).exists())
    }

    @Test
    fun `nieczytelny plik szkicow jest pomijany i kasowany`() {
        plik(SzkiceZestawow.FILE_NAME).writeText("""{"szkice":[{"tytul":"Urwany w pol""")

        val szkice = SzkiceZestawow(PlikiJvm(katalog.root))
        assertNull(szkice.wczytaj(null))
        assertFalse(
            "nieczytelny szkic wracalby przy kazdym otwarciu edytora",
            plik(SzkiceZestawow.FILE_NAME).exists(),
        )

        // Po takim pliku sklad dziala dalej normalnie.
        assertTrue(szkice.zapisz(nowy))
        assertEquals(nowy, poRestarcie().wczytaj(null))
    }

    @Test
    fun `nieudany zapis szkicu zostawia poprzedni szkic w calosci`() {
        val szkice = SzkiceZestawow(PlikiJvm(katalog.root))
        assertTrue(szkice.zapisz(nowy))

        // Katalog podstawiony pod nazwe pliku tymczasowego: strumienia nie da sie otworzyc.
        // Ta sama sztuczka co w PersistenceTest (prawa dostepu nie blokuja uzytkownika root).
        val blokada = plik(SzkiceZestawow.TEMP_NAME)
        blokada.mkdirs()
        File(blokada, "zajete").writeText("x")

        assertFalse(szkice.zapisz(nowy.copy(tytul = "Nowszy")))
        assertEquals(
            "zapis przez plik tymczasowy nie moze uszkodzic tego, co juz lezy na dysku",
            nowy,
            poRestarcie().wczytaj(null),
        )
    }

    @Test
    fun `szkic lezy obok zapisu gry i go nie dotyka`() {
        val repo = Repository(katalog.root)
        assertTrue(repo.setOptions(repo.load().options.copy(soundEnabled = false)))
        val zapisPrzed = plik(Repository.FILE_NAME).readText()

        assertTrue(repo.szkice.zapisz(nowy))

        assertEquals(zapisPrzed, plik(Repository.FILE_NAME).readText())
        assertEquals(nowy, SzkiceZestawow(PlikiJvm(katalog.root)).wczytaj(null))
        // I w druga strone: zapis gry nie rusza szkicu.
        assertTrue(repo.setOptions(repo.load().options.copy(soundEnabled = true)))
        assertEquals(nowy, SzkiceZestawow(PlikiJvm(katalog.root)).wczytaj(null))
    }

    // ---- porownywanie tresci -------------------------------------------------

    @Test
    fun `tresc pomija puste wiersze, spacje na brzegach i identyfikatory`() {
        val wpisany = SzkicZestawu(
            idZestawu = "user-1",
            tytul = "  Moje słówka ",
            jezykHasel = "English",
            jezykTlumaczen = "Polski ",
            wiersze = listOf(
                WierszSzkicu(" dog", "pies, piesek ", "u0123456789ab"),
                WierszSzkicu("", "   "),
            ),
        )
        val otwarty = poprawiany.copy(wiersze = listOf(WierszSzkicu("dog", "pies, piesek")))

        assertEquals(otwarty.tresc(), wpisany.tresc())
    }

    @Test
    fun `wiersz wypelniony w polowie jest trescia`() {
        // To tez jest wpisana praca: edytor ma przy nim pytac przy wyjsciu i trzymac szkic.
        val zPolowka = poprawiany.copy(wiersze = poprawiany.wiersze + WierszSzkicu("cat", ""))

        assertNotEquals(poprawiany.tresc(), zPolowka.tresc())
    }
}
