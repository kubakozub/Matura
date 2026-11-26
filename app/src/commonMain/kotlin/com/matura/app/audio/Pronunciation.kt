package com.matura.app.audio

import androidx.compose.runtime.Composable

/**
 * Wymowa hasel. Najpierw nagranie z paczki aplikacji (assets/audio na Androidzie, katalog
 * `audio` w paczce iOS — te same nazwy, inny kodek), a dla slow spoza paczki systemowa synteza
 * mowy (TextToSpeech / AVSpeechSynthesizer). Bez sieci i bez uprawnienia INTERNET.
 */
expect class Pronunciation {
    /** True, gdy jest nagranie z paczki — UI moze ukryc ikone glosnika zamiast klamac. */
    fun hasClip(word: String): Boolean
    fun play(word: String, enabled: Boolean)
    fun stop()
    fun release()
}

/** Instancja na czas zycia kompozycji (wolajacy zwalnia ja przez [Pronunciation.release]). */
@Composable
expect fun rememberPronunciation(): Pronunciation
