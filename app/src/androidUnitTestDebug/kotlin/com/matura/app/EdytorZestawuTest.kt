package com.matura.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.matura.app.data.PlikiJvm
import com.matura.app.data.SzkiceZestawow
import com.matura.app.model.Entry
import com.matura.app.model.Options
import com.matura.app.model.UiLanguage
import com.matura.app.model.WordSet
import com.matura.app.ui.GryStr
import com.matura.app.ui.OptionsScreen
import com.matura.app.ui.SetEditorScreen
import com.matura.app.ui.Str
import com.matura.app.ui.TAG_EDYTOR_ZAPISZ
import com.matura.app.ui.playable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Edytor zestawu i przelaczniki w OPCJACH, tak jak uzywa ich uczen: przez dotkniecia, a nie przez
 * stan wewnetrzny. Kazdy test odpowiada bledowi, ktory przegladajacy znalazl przed wydaniem 0.10.0.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class EdytorZestawuTest {

    @get:Rule val rule = createComposeRule()
    @get:Rule val katalog = TemporaryFolder()

    private val str = Str(UiLanguage.PL)
    private val zapisane = ArrayList<WordSet>()
    private var wyjscia = 0

    private class SterowanyWlasciciel : LifecycleOwner {
        val rejestr: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = rejestr
    }

    private val wlasciciel = SterowanyWlasciciel()

    private fun szkice() = SzkiceZestawow(PlikiJvm(katalog.root))

    private fun zestaw(vararg wpisy: Pair<String, String>) = WordSet(
        id = "user-1", title = "Moj zestaw",
        entries = wpisy.mapIndexed { i, (a, b) -> Entry(a, b, "u" + i) },
    )

    private fun otworz(zestaw: WordSet, szkice: SzkiceZestawow? = null) {
        wlasciciel.rejestr.currentState = Lifecycle.State.RESUMED
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides wlasciciel) {
                SetEditorScreen(
                    str = str, existing = zestaw, onBack = { wyjscia++ },
                    onSave = { zapisane += it; true }, szkice = szkice,
                )
            }
        }
    }

    private fun naDolIZapisz() {
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(TAG_EDYTOR_ZAPISZ))
        rule.onNodeWithTag(TAG_EDYTOR_ZAPISZ).performClick()
        rule.waitForIdle()
    }

    private fun wpiszHaslo(numer: Int, tekst: String) {
        rule.onNodeWithContentDescription(str.termLabel(numer)).performTextReplacement(tekst)
        rule.waitForIdle()
    }

    /** Zapisany zestaw ma byc w GRAJ. Z samych takich wierszy go tam nie bylo i nic nie mowilo czemu. */
    @Test
    fun zestawBezAniJednegoWierszaZeSlowami_mowiDlaczegoSieNieZapisze() {
        otworz(zestaw("€" to "euro"))
        naDolIZapisz()
        assertTrue("zestaw, ktorego nie bedzie w GRAJ, zapisal sie bez slowa", zapisane.isEmpty())
        rule.onNodeWithText(str.needWordRow).assertExists()

        wpiszHaslo(1, "euro sign")
        naDolIZapisz()
        assertEquals(listOf("euro sign"), zapisane.single().entries.map { it.term })
        assertEquals(1, zapisane.playable().size)
    }

    /** Taki wiersz gra umie zagrac w jedna strone, wiec zapis zestawu go nie wyrzuca. */
    @Test
    fun wierszZeZnakiemObokZwyklych_zapisujeSieBezPytan() {
        otworz(zestaw("€" to "euro", "dog" to "pies"))
        naDolIZapisz()
        assertEquals(listOf("€", "dog"), zapisane.single().entries.map { it.term })
    }

    @Test
    fun wierszZSamychZnakow_jestNiepelnyIMowiCzegoBrakuje() {
        otworz(zestaw("dog" to "pies", "?" to "!"))
        naDolIZapisz()
        assertTrue(zapisane.isEmpty())
        rule.onNodeWithText(str.incompleteRows(listOf(2))).assertExists()
        rule.onNodeWithText(str.onlySymbols).assertExists()
    }

    @Test
    fun drugaProbaZapisuBezZmian_znowuPokazujeKarte() {
        val wpisy = (1..40).map { "word$it" to if (it == 20) "" else "slowo$it" }
        otworz(zestaw(*wpisy.toTypedArray()))
        repeat(2) { proba ->
            naDolIZapisz()
            assertEquals(
                "proba ${proba + 1}: lista zostala na dole, wiec ZAPISZ wyglada na martwy", 1,
                rule.onAllNodesWithText(str.incompleteRows(listOf(20))).fetchSemanticsNodes().size,
            )
        }
    }

    @Test
    fun zapisTuzPoWpisaniu_nieZostawiaSzkicu() {
        otworz(zestaw("dog" to "pies", "cat" to "kot"), szkice())
        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription(str.termLabel(1)).performTextReplacement("puppy")
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithTag(TAG_EDYTOR_ZAPISZ).performClick()
        assertEquals("puppy", zapisane.single().entries.first().term)

        // Zapis szkicu czeka sekunde od ostatniej litery, a zestaw jest juz na dysku.
        rule.mainClock.advanceTimeBy(3_000)
        assertNull("szkic wrocil po zapisaniu zestawu", szkice().wczytaj("user-1"))
        rule.runOnUiThread { wlasciciel.rejestr.currentState = Lifecycle.State.CREATED }
        assertNull("szkic wrocil przy zejsciu w tlo", szkice().wczytaj("user-1"))
    }

    @Test
    fun zmianaCofnietaPrzezUcznia_nieWracaJakoSzkic() {
        otworz(zestaw("dog" to "pies", "cat" to "kot"), szkice())
        wpiszHaslo(1, "puppy")
        rule.mainClock.advanceTimeBy(2_000)
        assertNotNull("test ma sens tylko, gdy szkic naprawde powstal", szkice().wczytaj("user-1"))

        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription(str.termLabel(1)).performTextReplacement("dog")
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithContentDescription(str.back).performClick()
        assertEquals("wyjscie bez zmian nie powinno o nic pytac", 1, wyjscia)
        assertNull("nastepne otwarcie zaproponuje zmiane, ktora uczen sam cofnal", szkice().wczytaj("user-1"))
    }

    @Test
    fun przelacznikiWOpcjach_mowiaCoWlaczaja() {
        var opcje = Options(soundEnabled = true)
        rule.setContent { OptionsScreen(str = str, options = opcje, onBack = {}, onChange = { opcje = it }) }
        val lista = rule.onAllNodes(hasScrollToNodeAction())[0]
        for (nazwa in listOf(GryStr(UiLanguage.PL).odliczanie, str.sound, str.systemKeyboard)) {
            lista.performScrollToNode(hasContentDescription(nazwa))
            val wezly = rule.onAllNodesWithContentDescription(nazwa).fetchSemanticsNodes()
                .filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Switch }
            assertEquals("$nazwa: czytnik ekranu nie wie, ze to przelacznik", 1, wezly.size)
        }
        lista.performScrollToNode(hasContentDescription(str.sound))
        val dzwiek = rule.onAllNodesWithContentDescription(str.sound).fetchSemanticsNodes()
            .single { it.config.getOrNull(SemanticsProperties.Role) == Role.Switch }
        assertEquals(ToggleableState.On, dzwiek.config.getOrNull(SemanticsProperties.ToggleableState))
        assertEquals("samo ON nic nie mowi", 0, rule.onAllNodesWithContentDescription("ON").fetchSemanticsNodes().size)
    }

    @Test
    fun nowaOdznakaIRozwinieteZasady_saSlyszalne() {
        rule.setContent { StanyGrywalizacji.Osiagniecia() }
        val lista = rule.onAllNodes(hasScrollToNodeAction())[0]
        lista.performScrollToNode(hasContentDescription("Nowa: ", substring = true))
        assertEquals(
            1, rule.onAllNodesWithContentDescription("Nowa: ", substring = true).fetchSemanticsNodes().size,
        )

        val g = GryStr(UiLanguage.PL)
        lista.performScrollToNode(hasContentDescription(g.zasady))
        fun stan() = rule.onNodeWithContentDescription(g.zasady).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.StateDescription)
        assertEquals("zwinięte", stan())
        rule.onNodeWithContentDescription(g.zasady).performClick()
        rule.waitForIdle()
        assertEquals("rozwinięte", stan())
    }

    @Test
    fun drugieDotkniecieZapisz_nieZapisujeDrugiegoZestawu() {
        otworz(zestaw("dog" to "pies", "cat" to "kot"))
        wpiszHaslo(1, "puppy")
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(TAG_EDYTOR_ZAPISZ))
        // Oba dotkniecia trafiaja w ten sam, jeszcze nieprzerysowany przycisk.
        val dotkniecie = rule.onNodeWithTag(TAG_EDYTOR_ZAPISZ).fetchSemanticsNode()
            .config[SemanticsActions.OnClick].action!!
        rule.runOnUiThread { repeat(2) { dotkniecie() } }
        rule.waitForIdle()
        assertEquals(1, zapisane.size)
    }
}
