package com.matura.app.platform

import android.util.Log

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun nanoTime(): Long = System.nanoTime()

actual fun logW(tag: String, message: String) {
    Log.w(tag, message)
}

actual object BuildInfo {
    actual val DEBUG: Boolean get() = com.matura.app.BuildConfig.DEBUG
}

actual typealias Synchronizowane = kotlin.jvm.Synchronized
