package com.matura.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** Domyslny build Androida (bez -Pvosk=true): glos idzie przez systemowa drabinke [VoiceInput]. */
@Composable
actual fun rememberGlos(): Glos = rememberVoiceInput(LocalContext.current)
