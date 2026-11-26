package com.matura.app.ui

import android.media.AudioManager
import android.media.ToneGenerator
import com.matura.app.game.FlashKind

/**
 * OPTIONS offers enable/disable sound. Game feedback is a handful of short system
 * tones — cheap, and no licensing question to answer.
 *
 * Spoken vocabulary is a separate concern and lives in [com.matura.app.audio.Pronunciation],
 * which plays pre-generated clips from assets. Those are bundled rather than fetched,
 * so the app still ships without the INTERNET permission.
 */
actual class Sfx actual constructor() {
    private var gen: ToneGenerator? = null

    private fun generator(): ToneGenerator? {
        if (gen == null) {
            gen = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull()
        }
        return gen
    }

    actual fun play(kind: FlashKind, enabled: Boolean) {
        if (!enabled) return
        val g = generator() ?: return
        val tone = when (kind) {
            FlashKind.HIT -> ToneGenerator.TONE_PROP_BEEP
            FlashKind.ARMOR -> ToneGenerator.TONE_PROP_ACK
            FlashKind.MISS -> ToneGenerator.TONE_PROP_NACK
            FlashKind.CRATE -> ToneGenerator.TONE_PROP_BEEP2
            FlashKind.LIFE_LOST -> ToneGenerator.TONE_SUP_ERROR
        }
        runCatching { g.startTone(tone, 90) }
    }

    actual fun key(enabled: Boolean) {
        if (!enabled) return
        runCatching { generator()?.startTone(ToneGenerator.TONE_DTMF_S, 20) }
    }

    actual fun release() {
        runCatching { gen?.release() }
        gen = null
    }
}
