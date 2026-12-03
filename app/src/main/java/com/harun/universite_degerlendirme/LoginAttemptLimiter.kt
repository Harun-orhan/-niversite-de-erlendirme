package com.harun.universite_degerlendirme

import android.content.Context

class LoginAttemptLimiter(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun remainingLockSeconds(now: Long = System.currentTimeMillis()): Long =
        ((preferences.getLong(KEY_LOCKED_UNTIL, 0L) - now).coerceAtLeast(0L) + 999L) / 1000L

    fun recordFailure(now: Long = System.currentTimeMillis()) {
        val windowStart = preferences.getLong(KEY_WINDOW_START, 0L)
        val withinWindow = windowStart > 0L && now - windowStart <= WINDOW_MILLIS
        val failures = if (withinWindow) preferences.getInt(KEY_FAILURES, 0) + 1 else 1
        val editor = preferences.edit()
            .putLong(KEY_WINDOW_START, if (withinWindow) windowStart else now)
            .putInt(KEY_FAILURES, failures)
        if (failures >= MAX_FAILURES) {
            editor.putLong(KEY_LOCKED_UNTIL, now + LOCK_MILLIS)
                .putInt(KEY_FAILURES, 0)
                .putLong(KEY_WINDOW_START, 0L)
        }
        editor.apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }

    companion object {
        private const val PREFERENCES = "login_attempt_security"
        private const val KEY_WINDOW_START = "window_start"
        private const val KEY_FAILURES = "failures"
        private const val KEY_LOCKED_UNTIL = "locked_until"
        private const val MAX_FAILURES = 5
        private const val WINDOW_MILLIS = 10L * 60L * 1000L
        private const val LOCK_MILLIS = 60L * 1000L
    }
}
