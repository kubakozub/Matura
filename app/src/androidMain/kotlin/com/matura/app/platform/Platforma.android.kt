package com.matura.app.platform

import android.util.Log

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun przesuniecieStrefyMs(nowMs: Long): Int = java.util.TimeZone.getDefault().getOffset(nowMs)

actual fun nanoTime(): Long = System.nanoTime()

actual fun logW(tag: String, message: String) {
    Log.w(tag, message)
}

actual object BuildInfo {
    actual val DEBUG: Boolean get() = com.matura.app.BuildConfig.DEBUG
}

actual typealias Synchronizowane = kotlin.jvm.Synchronized

actual class Zamek {
    actual fun <T> podZamkiem(blok: () -> T): T = synchronized(this, blok)
}
