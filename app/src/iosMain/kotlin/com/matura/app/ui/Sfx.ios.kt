package com.matura.app.ui

import com.matura.app.game.FlashKind
import platform.AudioToolbox.AudioServicesPlaySystemSound

/**
 * Krotkie dzwieki gry na iOS: systemowe dzwieki interfejsu (te same, ktorych uzywa klawiatura
 * i kody PIN). Jak ToneGenerator na Androidzie — bez plikow w paczce i bez licencji.
 */
actual class Sfx actual constructor() {

    actual fun play(kind: FlashKind, enabled: Boolean) {
        if (!enabled) return
        val dzwiek: UInt = when (kind) {
            FlashKind.HIT -> 1057u        // "Tink"
            FlashKind.ARMOR -> 1103u      // "Tock"
            FlashKind.MISS -> 1053u
            FlashKind.CRATE -> 1054u
            FlashKind.LIFE_LOST -> 1073u
        }
        runCatching { AudioServicesPlaySystemSound(dzwiek) }
    }

    actual fun key(enabled: Boolean) {
        if (!enabled) return
        runCatching { AudioServicesPlaySystemSound(1104u) } // klik klawiatury
    }

    actual fun release() = Unit
}
