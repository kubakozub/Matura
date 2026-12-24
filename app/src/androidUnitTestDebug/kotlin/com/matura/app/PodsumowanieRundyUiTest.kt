package com.matura.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.matura.app.learn.Attempt
import com.matura.app.learn.Outcome
import com.matura.app.model.Direction
import com.matura.app.model.Entry
import com.matura.app.model.Options
import com.matura.app.model.TaskKind
import com.matura.app.model.UiLanguage
import com.matura.app.model.WordSet
import com.matura.app.ui.BlokNaukiPoRundzie
import com.matura.app.ui.PlayScreen
import com.matura.app.ui.Str
import com.matura.app.ui.rememberSladRundy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Testuje podłączenie [BlokNaukiPoRundzie] / [PlayScreen] (GameOverOverlay):
 *  - widoczność przycisków JESZCZE RAZ i DO MENU w pionie (360x640) i poziomie (891x411),
 *  - działanie przycisku POMIŃ w bloku krótkiej poprawki bez zapisu fałszywej próby,
 *  - pełne cele dotyku >= 48 dp i etykiety dostępności wszystkich przycisków.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class PodsumowanieRundyUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val zestaw = WordSet(
        id = "test-runda",
        title = "Dom",
        entries = listOf(
            Entry(term = "table", definition = "stół", id = "w1"),
            Entry(term = "chair", definition = "krzesło", id = "w2"),
            Entry(term = "window", definition = "okno", id = "w3"),
        ),
    )

    @Test
    fun `pominiecie krotkiej poprawki chowa blok bez zapisu proby`() {
        val zapisane = mutableListOf<Attempt>()
        val poprawki = mutableListOf<List<Entry>>()
        val str = Str(UiLanguage.PL)

        rule.setContent {
            val slad = rememberSladRundy(
                kluczRundy = 0,
                progress = emptyMap(),
                today = 100,
                onAttempt = { zapisane += it },
            )
            if (slad.proby.isEmpty()) {
                slad.zanotuj(
                    Attempt(
                        entryId = "w1",
                        direction = Direction.TERM_TO_DEF,
                        task = TaskKind.PRZYPOMNIENIE,
                        outcome = Outcome.BLEDNA,
                        id = "w1#1",
                    )
                )
            }
            BlokNaukiPoRundzie(
                slad = slad,
                set = zestaw,
                options = Options(),
                today = 100,
                str = str,
                onPopraw = { poprawki += it },
            )
        }

        assertEquals("Jedna poczatkowa proba bledna", 1, zapisane.size)
        assertEquals(1, rule.onAllNodes(hasText("table", substring = true)).fetchSemanticsNodes().size)

        // Klikniecie POMIN chowa blok poprawki i NIE dopisuje zadnej nowej proby do repozytorium.
        rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(str.roundRetrySkip)))[0]
            .performClick()

        assertEquals("POMIN nie moze dopisywac zadnej proby nauki", 1, zapisane.size)
        assertEquals(0, poprawki.size)
        assertEquals(0, rule.onAllNodes(hasText("table", substring = true)).fetchSemanticsNodes().size)
    }

    /** Poprawka jest runda pisana: dla samych slow nie do wpisania jej przycisk nic nie robil. */
    @Test
    fun `slowo nie do wpisania zostaje na liscie, ale bez przycisku POPRAW`() {
        val str = Str(UiLanguage.PL)
        val druk = WordSet(id = "moj", title = "Moj", entries = listOf(Entry("3D printer", "drukarka 3D", "u1")))
        rule.setContent {
            val slad = rememberSladRundy(kluczRundy = 0, progress = emptyMap(), today = 100, onAttempt = {})
            if (slad.proby.isEmpty()) {
                slad.zanotuj(Attempt("u1", Direction.TERM_TO_DEF, TaskKind.ROZPOZNANIE, Outcome.BLEDNA, "u1#1"))
            }
            BlokNaukiPoRundzie(slad, druk, Options(), today = 100, str = str, onPopraw = {})
        }
        fun ile(opis: String) = rule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(opis)),
        ).fetchSemanticsNodes().size

        assertEquals(1, rule.onAllNodes(hasText("3D printer = drukarka 3D")).fetchSemanticsNodes().size)
        assertEquals("POPRAW ruszy runde bez ani jednego slowa", 0, ile(str.roundRetryStart))
        assertEquals(1, ile(str.toReview))
    }

    @Test
    fun `koniec rundy w pionie miesci przyciski w widoku i trzyma 48dp`() {
        sprawdzGameOverWOkienku()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w891dp-h411dp-xxhdpi")
    fun `koniec rundy w poziomie miesci przyciski w widoku i trzyma 48dp`() {
        sprawdzGameOverWOkienku()
    }

    private fun sprawdzGameOverWOkienku() {
        rule.mainClock.autoAdvance = false
        val str = Str(UiLanguage.PL)
        rule.setContent {
            PlayScreen(
                set = zestaw,
                options = Options(lives = 1, soundEnabled = false),
                str = str,
                playerName = "Ala",
                onExit = {},
                onFinished = {},
                onAttempt = {},
            )
        }
        // Przesuwamy zegar az pierwszy potworek dojdzie do dziala i wywola GameOver (lives = 1).
        var klatki = 0
        while (klatki < 1600 &&
            rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(str.playAgain)))
                .fetchSemanticsNodes().isEmpty()
        ) {
            rule.mainClock.advanceTimeBy(50L)
            klatki++
        }

        val korzen = rule.onRoot().getUnclippedBoundsInRoot()
        for (etykieta in listOf(str.playAgain, str.toMenu)) {
            val wezel = rule.onAllNodes(
                SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(etykieta))
            )[0]
            val granice = wezel.getUnclippedBoundsInRoot()
            assertTrue(
                "Przycisk $etykieta wystaje poza dol ekranu (${granice.bottom} > ${korzen.bottom})",
                granice.bottom.value <= korzen.bottom.value + 0.5f,
            )
            assertTrue(
                "Przycisk $etykieta ma za maly cel dotyku: ${granice.width} x ${granice.height}",
                granice.width.value >= 47.95f && granice.height.value >= 47.95f,
            )
        }

        // Zaden wezel klikalny nie moze byc bez nazwy.
        val klikalne = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        val bezNazwy = klikalne.filter { n ->
            val t = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
            val d = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
            t.isBlank() && d.isBlank()
        }
        assertTrue("Wezly klikalne bez nazwy na ekranie konca gry: $bezNazwy", bezNazwy.isEmpty())
    }
}
