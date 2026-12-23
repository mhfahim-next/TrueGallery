package com.truegallery.app

import android.os.SystemClock
import kotlinx.coroutines.delay

/** Lets background work step aside while the user is touching the screen. */
object Interaction {
    @Volatile private var last = 0L

    fun touched() {
        last = SystemClock.uptimeMillis()
    }

    /** Waits until nothing was touched for a moment, long enough for a fling to settle. */
    suspend fun awaitQuiet() {
        while (SystemClock.uptimeMillis() - last < 1500) delay(150)
    }
}
