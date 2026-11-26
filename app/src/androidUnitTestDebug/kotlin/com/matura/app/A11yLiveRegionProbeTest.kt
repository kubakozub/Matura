package com.matura.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import com.matura.app.model.UiLanguage
import com.matura.app.ui.SetEditorScreen
import com.matura.app.ui.Str
import com.matura.app.ui.VoiceBar
import com.matura.app.ui.VoiceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Edytor zestawu i pasek glosu — wszystkie wezly klikalne edytora (pola tekstowe, zamiana stron,
 * kasowanie wierszy, przyciski akcji) musza miec etykiete dla czytnika ekranu (TalkBack / VoiceOver).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class A11yLiveRegionProbeTest {

    private companion object {
        const val LIMIT_BEZ_NAZWY_W_EDYTORZE = 0
    }

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun edytor_zestawu_ma_nazwane_wszystkie_wezly_klikalne() {
        rule.setContent {
            SetEditorScreen(str = Str(UiLanguage.PL), existing = null, onBack = {}, onSave = {})
        }

        val klikalne = rule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)
        ).fetchSemanticsNodes()

        val nazwy = klikalne.map { n ->
            val tekst = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
            val opis = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
            (tekst + " " + opis).trim()
        }
        val bezNazwy = nazwy.count { it.isBlank() }
        if (bezNazwy > LIMIT_BEZ_NAZWY_W_EDYTORZE) println(rule.onRoot().printToString(maxDepth = 100))

        val str = Str(UiLanguage.PL)
        listOf(str.back, str.swapLanguages).forEach { oczekiwana ->
            assertTrue(
                "edytor zestawu: przycisk \"$oczekiwana\" nie ma nazwy dla czytnika ekranu; " +
                    "znalezione nazwy: $nazwy",
                nazwy.any { it.contains(oczekiwana, ignoreCase = true) },
            )
        }
        assertEquals(
            "edytor zestawu: kazdy wezel klikalny (w tym puste pola i kosze wierszy) musi miec nazwe: $nazwy",
            LIMIT_BEZ_NAZWY_W_EDYTORZE,
            bezNazwy,
        )
    }

    @Test
    fun pasek_glosu_pokazuje_komunikat_bledu_w_semantyce() {
        val komunikat = "Bez zgody na mikrofon tryb glosowy nie zadziala."
        rule.setContent {
            VoiceBar(
                listening = false,
                mode = VoiceMode.ONLINE,
                message = komunikat,
                str = Str(UiLanguage.PL),
                onToggle = {},
            )
        }

        val znalezione = rule.onAllNodes(hasText(komunikat, substring = true)).fetchSemanticsNodes()
        assertEquals(
            "pasek glosu: komunikat \"$komunikat\" nie istnieje w semantyce, wiec czytnik " +
                "ekranu nie odczyta go nawet po najechaniu",
            1,
            znalezione.size,
        )
    }
}
