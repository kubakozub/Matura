package com.matura.app

import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import com.matura.app.data.PlikiIos
import com.matura.app.data.Repository
import com.matura.app.data.katalogDanych
import com.matura.app.ui.MaturaApp
import platform.UIKit.UIViewController

/**
 * Punkt wejscia dla iOS — odpowiednik MainActivity. Swift (iosApp/iosApp/MaturaApp.swift,
 * struktura ComposeView) wola `MainViewControllerKt.MainViewController()` i osadza wynik w SwiftUI.
 *
 * `OnFocusBehavior.DoNothing` zapobiega podwojnemu podnoszeniu ekranu nad klawiatura systemowa:
 * odstep od klawiatury (IME) i wyciac ekranu naklada juz `safeDrawingPadding()` w [MaturaApp].
 */
fun MainViewController(): UIViewController = ComposeUIViewController(
    configure = {
        onFocusBehavior = OnFocusBehavior.DoNothing
    },
) {
    val repo = remember { Repository(PlikiIos(katalogDanych())) }
    // Bez przycisku WYJDZ: aplikacje na iOS nie zamykaja sie same (wytyczne Apple).
    MaturaApp(repo = repo, onExitApp = null)
}
