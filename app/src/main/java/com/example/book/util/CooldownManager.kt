package com.example.book.util

import android.content.Context
import android.os.CountDownTimer

/**
 * Persistent anti-spam cooldown helper for email verification & password reset actions.
 */
class CooldownManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun startCooldown(key: String, durationSeconds: Int = DEFAULT_COOLDOWN_SEC) {
        val expiresAt = System.currentTimeMillis() + durationSeconds * 1000L
        prefs.edit().putLong(key, expiresAt).apply()
    }

    fun getRemainingSeconds(key: String): Int {
        val expiresAt = prefs.getLong(key, 0L)
        val remainingMs = expiresAt - System.currentTimeMillis()
        return if (remainingMs > 0L) ((remainingMs + 999L) / 1000L).toInt() else 0
    }

    fun startTimer(
        key: String,
        onTick: (secondsLeft: Int) -> Unit,
        onFinish: () -> Unit
    ): CountDownTimer? {
        val remaining = getRemainingSeconds(key)
        if (remaining <= 0) {
            onFinish()
            return null
        }
        return object : CountDownTimer(remaining * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val sec = ((millisUntilFinished + 999L) / 1000L).toInt()
                onTick(sec)
            }

            override fun onFinish() {
                onFinish()
            }
        }.start()
    }

    companion object {
        private const val PREFS_NAME = "bookapp_cooldowns"
        const val KEY_RESET_PASSWORD = "cooldown_reset_password"
        const val KEY_VERIFY_EMAIL = "cooldown_verify_email"
        const val DEFAULT_COOLDOWN_SEC = 60
    }
}
