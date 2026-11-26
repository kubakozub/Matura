package com.matura.app

import com.matura.app.game.GameConfig
import com.matura.app.game.GameEngine
import com.matura.app.game.Matching
import com.matura.app.game.SubmitResult
import com.matura.app.learn.Podsumowanie
import com.matura.app.learn.WynikRundy
import com.matura.app.model.Direction
import com.matura.app.model.Entry
import com.matura.app.model.UiLanguage
import com.matura.app.model.WordSet
import com.matura.app.ui.PixelFont
import com.matura.app.ui.Str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Sprawdza spójność nowych tekstów podsumowania rundy w [Str], dopasowanie wielowyrazowych
 * haseł z apostrofem na klawiaturze gry oraz obsługę synonimów i limitu `targetKills` w [GameEngine].
 */
class PodsumowanieStringsTest {

    @Test
    fun `teksty podsumowania w obu jezykach spelniaja niezmienniki`() {
        val pusty = WynikRundy(
            przecwiczone = 0,
            doPonowienia = 0,
            nowoPoznane = 0,
            zaplanowane = 0,
            najblizszaZaDni = null,
            naNajblizszyDzien = 0,
            doPoprawki = emptyList(),
        )
        for (lang in UiLanguage.entries) {
            val str = Str(lang)
            val rundy = str.tekstyRundy()
            val dzialu = str.tekstyDzialu()

            // Pusta runda nie moze wypisywac "0 slow".
            val liniePuste = Podsumowanie.linie(pusty, rundy)
            assertTrue(liniePuste.isNotEmpty())
            for (linia in liniePuste) {
                assertFalse("Cyfra w opisie pustej rundy ($lang): $linia", linia.any { it.isDigit() })
            }

            // Etykiety plakietek dzialu musza byc krotkie i miescic sie w font_8x8.
            for (etykieta in listOf(dzialu.nowe, dzialu.wNauce, dzialu.doPowtorki, dzialu.utrwalone)) {
                assertTrue("Za dluga etykieta dzialu ($lang): $etykieta", etykieta.length <= 12)
                for (znak in etykieta) {
                    assertTrue(
                        "Nieobslugiwany znak '$znak' w '$etykieta'",
                        znak == ' ' || znak in PixelFont.SUPPORTED,
                    )
                }
            }

            // Naglowki i przyciski rysowane czcionka pikselowa musza zawierac tylko obslugiwane glify.
            val naglowkiPikselowe = listOf(
                str.roundSummaryHeader,
                str.roundRetryHeader,
                str.roundRetryStart,
                str.roundRetrySkip,
                str.sectionProgressHeader,
                str.roundComplete,
            )
            for (naglowek in naglowkiPikselowe) {
                for (znak in naglowek) {
                    assertTrue(
                        "Nieobslugiwany znak '$znak' w '$naglowek' ($lang)",
                        znak == ' ' || znak in PixelFont.SUPPORTED,
                    )
                }
            }
        }
    }

    @Test
    fun `wielowyrazowe hasla z apostrofem sa akceptowane bez apostrofu i ze spacja`() {
        assertTrue(Matching.isExactMatch("cant stand", Matching.acceptedAnswers("can't stand")))
        assertTrue(Matching.isExactMatch("can't stand", Matching.acceptedAnswers("can't stand")))
        assertTrue(Matching.isExactMatch("dry cleaners", Matching.acceptedAnswers("dry cleaner's")))
        assertTrue(Matching.isExactMatch("childrens room", Matching.acceptedAnswers("children’s room")))
        assertTrue(Matching.isPrefixOfAny("cant st", Matching.acceptedAnswers("can't stand")))
    }

    @Test
    fun `synonimy w obrebie jednego zestawu zaliczaja dowolny poprawny odpowiednik`() {
        val zestaw = WordSet(
            id = "syn-test",
            title = "Ciało",
            entries = listOf(
                Entry(term = "arm", definition = "ręka", id = "e1"),
                Entry(term = "hand", definition = "ręka", id = "e2"),
            ),
        )
        val silnik = GameEngine(
            set = zestaw,
            config = GameConfig(direction = Direction.DEF_TO_TERM),
            random = Random(42),
        )
        // Po 1 s na planszy stoi pierwszy potworek z pytaniem "ręka" — niezaleznie od tego,
        // z ktorego wiersza wyszedl, obie odpowiedzi ("arm" i "hand") musza trafic.
        silnik.tick(1.0f)
        assertEquals(1, silnik.snapshot().monsters.size)
        silnik.setTyped("hand")
        val wynik = silnik.submit()
        assertTrue("Oczekiwano trafienia dla synonimu 'hand', dostano: $wynik", wynik is SubmitResult.Fired)
    }

    @Test
    fun `targetKills konczy runde naukowo ze statusem roundCleared`() {
        val zestaw = WordSet(
            id = "cel-test",
            title = "Cel",
            entries = listOf(Entry(term = "dog", definition = "pies", id = "d1")),
        )
        val silnik = GameEngine(
            set = zestaw,
            config = GameConfig(direction = Direction.TERM_TO_DEF, targetKills = 2),
            random = Random(1),
        )
        repeat(2) {
            var safety = 0
            while (silnik.snapshot().monsters.isEmpty() && safety++ < 200) {
                silnik.tick(0.05f)
            }
            silnik.setTyped("pies")
            assertTrue(silnik.submit() is SubmitResult.Fired)
            var lot = 0
            while (silnik.snapshot().projectiles.isNotEmpty() && lot++ < 100) {
                silnik.tick(0.05f)
            }
        }
        assertTrue(silnik.gameOver)
        assertTrue(silnik.roundCleared)
        assertEquals(2, silnik.kills)
    }
}
