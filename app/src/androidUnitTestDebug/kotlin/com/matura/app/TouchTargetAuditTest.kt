package com.matura.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.matura.app.data.BuiltInSets
import com.matura.app.model.Options
import com.matura.app.model.Profile
import com.matura.app.model.UiLanguage
import com.matura.app.ui.GameKeyboard
import com.matura.app.ui.MenuScreen
import com.matura.app.ui.OptionsScreen
import com.matura.app.ui.PrivacyScreen
import com.matura.app.ui.SetEditorScreen
import com.matura.app.ui.SetsScreen
import com.matura.app.ui.Str
import com.matura.app.ui.TimeAttackScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * BRAMKA: jak duzy jest prostokat, w ktory uczen ma trafic palcem (minimum 48 x 48 dp, WCAG 2.5.5).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class TouchTargetAuditTest {

    private companion object {
        const val PROG = 48f
        const val TOLERANCJA = 0.05f
        const val KLAWISZ_MIN_SZEROKOSC = 37f
        const val KLAWISZ_MIN_WYSOKOSC = 44f
    }

    @get:Rule
    val rule = createComposeRule()

    private data class Cel(val nr: Int, val szerokosc: Float, val wysokosc: Float, val opis: String) {
        override fun toString() = "[$nr] ${"%.1f".format(szerokosc)} x ${"%.1f".format(wysokosc)} dp $opis"
    }

    private fun zaMaly(wymiar: Float, prog: Float = PROG) = wymiar < prog - TOLERANCJA

    private fun zmierz(tag: String): List<Cel> {
        val liczba = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().size
        val cele = (0 until liczba).map { i ->
            val n: SemanticsNodeInteraction = rule.onAllNodes(hasClickAction())[i]
            val b = n.getUnclippedBoundsInRoot()
            val opis = try {
                n.fetchSemanticsNode().config.toString().take(90).replace("\n", " ")
            } catch (_: Throwable) {
                "?"
            }
            Cel(i, b.width.value, b.height.value, opis)
        }
        println("##### $tag: klikalnych wezlow = ${cele.size}")
        cele.forEach { println("  $it") }
        return cele
    }

    internal fun wymagajProgu(tag: String, limitJednaOs: Int = 0) {
        val cele = zmierz(tag)
        val obieOsie = cele.filter { zaMaly(it.szerokosc) && zaMaly(it.wysokosc) }
        val jednaOs = cele.filter { zaMaly(it.szerokosc) != zaMaly(it.wysokosc) }

        assertEquals(
            "$tag: cele mniejsze niz $PROG dp w OBU osiach: $obieOsie",
            emptyList<Cel>(),
            obieOsie,
        )
        assertTrue(
            "$tag: celow ponizej $PROG dp w jednej osi jest ${jednaOs.size}, a limit to $limitJednaOs: $jednaOs",
            jednaOs.size <= limitJednaOs,
        )
    }

    @Test
    fun menu_ma_pelne_cele() {
        rule.setContent {
            MenuScreen(
                str = Str(UiLanguage.PL),
                profile = Profile(name = "Ala"),
                stan = StanyGrywalizacji.menu(StanyGrywalizacji.wToku),
                onDaily = {}, onHardWords = {}, onPlay = {}, onSets = {}, onOptions = {},
                onAchievements = {}, onScores = {}, onExit = {},
            )
        }
        wymagajProgu("MENU", limitJednaOs = 0)
    }

    @Test
    fun opcje_maja_pelne_cele() {
        rule.setContent {
            OptionsScreen(
                str = Str(UiLanguage.PL),
                options = Options(),
                onBack = {}, onChange = {},
            )
        }
        wymagajProgu("OPCJE", limitJednaOs = 0)
    }

    @Test
    fun trudne_slowa_maja_pelne_cele() {
        rule.setContent { A11yEkrany.TrudneSlowa() }
        wymagajProgu("TRUDNE SLOWA", limitJednaOs = 0)
    }

    @Test
    fun dzisiejsza_sesja_ma_pelne_cele() {
        rule.setContent { A11yEkrany.DzisiejszaSesja() }
        wymagajProgu("DZISIEJSZA SESJA", limitJednaOs = 0)
    }

    @Test
    fun osiagniecia_maja_pelne_cele() {
        rule.setContent { StanyGrywalizacji.Osiagniecia() }
        wymagajProgu("OSIAGNIECIA", limitJednaOs = 0)
    }

    @Test
    fun prywatnosc_ma_pelne_cele() {
        rule.setContent { PrivacyScreen(str = Str(UiLanguage.PL), onBack = {}) }
        wymagajProgu("PRYWATNOSC", limitJednaOs = 0)
    }

    @Test
    fun lista_zestawow_ma_pelne_cele() {
        val wlasny = BuiltInSets.all().first().copy(id = "user-1", title = "Słówka z lekcji 12", builtIn = false)
        rule.setContent {
            SetsScreen(
                str = Str(UiLanguage.PL), sets = BuiltInSets.all() + wlasny,
                onBack = {}, onCreate = {}, onEdit = {}, onDelete = {}, szkice = setOf("user-1"),
            )
        }
        wymagajProgu("LISTA ZESTAWOW", limitJednaOs = 0)
    }

    @Test
    fun edytor_zestawu_ma_pelne_cele() {
        rule.setContent {
            SetEditorScreen(str = Str(UiLanguage.PL), existing = null, onBack = {}, onSave = { true })
        }
        wymagajProgu("EDYTOR ZESTAWU", limitJednaOs = 0)
    }

    @Test
    fun na_czas_ma_pelne_cele_przyciskow() {
        rule.mainClock.autoAdvance = false
        val zestaw = BuiltInSets.all().first { it.entries.size >= 5 }
        rule.setContent {
            TimeAttackScreen(
                set = zestaw,
                options = Options(systemKeyboard = true, soundEnabled = false),
                str = Str(UiLanguage.PL),
                playerName = "Ala",
                onExit = {},
                onFinished = {},
                onAttempt = {},
            )
        }
        rule.mainClock.advanceTimeByFrame()
        wymagajProgu("NA CZAS", limitJednaOs = 0)
    }

    @Test
    fun klawiatura_nie_moze_zmalec() {
        rule.setContent {
            GameKeyboard(
                onChar = {}, onBackspace = {}, onEnter = {},
                onSpace = {}, onLeft = {}, onRight = {},
            )
        }
        val cele = zmierz("KLAWIATURA")
        assertEquals("klawiatura ma miec 31 celow (26 liter + 5 funkcyjnych)", 31, cele.size)
        val zaMale = cele.filter {
            zaMaly(it.szerokosc, KLAWISZ_MIN_SZEROKOSC) || zaMaly(it.wysokosc, KLAWISZ_MIN_WYSOKOSC)
        }
        assertEquals(
            "KLAWIATURA: klawisze ponizej dostrojonego minimum " +
                "$KLAWISZ_MIN_SZEROKOSC x $KLAWISZ_MIN_WYSOKOSC dp: $zaMale",
            emptyList<Cel>(),
            zaMale,
        )
    }
}
