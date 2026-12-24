package com.matura.app.platform

import com.matura.app.platform.currentTimeMillis

/**
 * Najmniejszy wspolny mianownik systemu, z ktorego korzysta kod wspolny (Android + iOS).
 *
 * Wszystko, co tu jest, mialo wczesniej postac wywolan JVM (System.currentTimeMillis,
 * System.nanoTime, android.util.Log, BuildConfig) rozsianych po ekranach i warstwie danych.
 * Na Androidzie implementacje sa dokladnie tymi samymi wywolaniami — zachowanie sie nie zmienia.
 */

/** Czas scienny w milisekundach od epoki (odpowiednik currentTimeMillis()). */
expect fun currentTimeMillis(): Long

/** Przesuniecie strefy telefonu wzgledem UTC w chwili [nowMs], z czasem letnim, w milisekundach. */
expect fun przesuniecieStrefyMs(nowMs: Long): Int

/** Monotoniczny licznik w nanosekundach — tylko do ziaren losowania i pomiaru odstepow. */
expect fun nanoTime(): Long

/** Ostrzezenie w logu systemowym (logcat / konsola Xcode). */
expect fun logW(tag: String, message: String)

/** Odpowiednik BuildConfig: czy to build deweloperski (bramkuje ekrany diagnostyczne). */
expect object BuildInfo {
    val DEBUG: Boolean
}

/**
 * Synchronizacja metod Repository. Na Androidzie to dokladnie @kotlin.jvm.Synchronized (zapis
 * bywa wolany z watku UI i z korutyn). Na iOS wspiera ja [Zamek] oparty na NSRecursiveLock,
 * zeby rownolegly zapis z korutyny w tle i odczyt z watku UI byly bezpieczne na obu platformach.
 */
@OptIn(ExperimentalMultiplatform::class)
@OptionalExpectation
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)
expect annotation class Synchronizowane()

/** Reentrantny zamek wspolny dla JVM i Kotlin/Native (iOS). */
expect class Zamek() {
    fun <T> podZamkiem(blok: () -> T): T
}
