package com.matura.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Build Androida z `-Pvosk=true`: najpierw systemowy [VoiceInput], a gdy telefon nie ma zadnej
 * uslugi rozpoznawania mowy albo wszystkie uslugi milcza — plynne przejecie sesji przez
 * wbudowany model offline [VoskVoiceInput].
 */
@Composable
actual fun rememberGlos(): Glos {
    val appCtx = LocalContext.current.applicationContext
    val glos = remember(appCtx) {
        val systemowy = VoiceInput(appCtx)
        val offline = VoskVoiceInput(appCtx)
        GlosZapasowy(
            pierwszy = systemowy,
            zapasowy = offline,
            przygotujZapasowy = { jezyk -> offline.przygotujWTle(jezyk) },
        ).also { it.refresh() }
    }
    DisposableEffect(glos) { onDispose { glos.release() } }
    return glos
}
