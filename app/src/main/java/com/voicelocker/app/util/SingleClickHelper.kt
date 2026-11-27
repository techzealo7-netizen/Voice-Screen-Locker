package com.voicelocker.app.util

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier

/**
 * Global single-click debouncer that prevents multi-touch / simultaneous
 * taps on multiple buttons (e.g., tapping Pin Lock and Fingerprint Lock at the same time).
 */
object SingleClickHelper {
    @Volatile
    private var lastClickTime = 0L

    /**
     * Checks if a click is allowed. Returns true and records timestamp if at least
     * [intervalMs] has elapsed since the last global click. Returns false otherwise.
     */
    @Synchronized
    fun canClick(intervalMs: Long = 600L): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - lastClickTime < intervalMs) {
            return false
        }
        lastClickTime = now
        return true
    }

    /**
     * Executes [action] only if no other debounced action has occurred within [intervalMs].
     */
    inline fun runOnce(intervalMs: Long = 600L, crossinline action: () -> Unit) {
        if (canClick(intervalMs)) {
            action()
        }
    }

    /**
     * Overload for trailing lambda syntax with default 600ms interval.
     */
    inline fun runOnce(crossinline action: () -> Unit) {
        runOnce(600L, action)
    }
}

/**
 * Modifier extension for clickable that prevents simultaneous / rapid double clicks across
 * any elements in the app using the global [SingleClickHelper].
 */
fun Modifier.singleClickable(
    enabled: Boolean = true,
    intervalMs: Long = 600L,
    onClick: () -> Unit
): Modifier = this.clickable(enabled = enabled) {
    SingleClickHelper.runOnce(intervalMs, onClick)
}
