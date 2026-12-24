package com.matura.app.platform

import platform.Foundation.NSDate
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import platform.Foundation.timeIntervalSince1970

actual fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual fun przesuniecieStrefyMs(nowMs: Long): Int =
    (NSTimeZone.localTimeZone.secondsFromGMTForDate(NSDate.dateWithTimeIntervalSince1970(nowMs / 1000.0)) * 1000).toInt()

actual fun nanoTime(): Long = (NSProcessInfo.processInfo.systemUptime * 1_000_000_000.0).toLong()

actual fun logW(tag: String, message: String) {
    // println trafia do konsoli Xcode; NSLog traktowalby "%" w komunikacie jak format.
    println("W/$tag: $message")
}

@OptIn(kotlin.experimental.ExperimentalNativeApi::class)
actual object BuildInfo {
    /** Framework z konfiguracji Debug w Xcode (embedAndSignAppleFrameworkForXcode). */
    actual val DEBUG: Boolean = kotlin.native.Platform.isDebugBinary
}

actual class Zamek {
    private val lock = platform.Foundation.NSRecursiveLock()

    actual fun <T> podZamkiem(blok: () -> T): T {
        lock.lock()
        return try {
            blok()
        } finally {
            lock.unlock()
        }
    }
}
