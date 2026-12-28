package com.chintu.assistant.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * When a message went through each hand: [sent] by them, [alerted] by the messaging app, [seen] by Chintu. The
 * Activity list shows it, so a delay can be traced to whoever caused it.
 */
data class Timing(val sent: Long, val alerted: Long, val seen: Long) {
    fun told(app: String): String {
        val clock = SimpleDateFormat("HH:mm:ss", Locale.US)
        fun at(time: Long) = clock.format(Date(time))
        return "sent ${at(sent)}, $app alert ${at(alerted)}, Chintu saw it ${at(seen)}"
    }

    /** Where it was held up before Chintu could do anything, with what helps; null when it wasn't. */
    fun late(app: String): String? = when {
        seen - alerted > LATE_MS -> "The phone gave Chintu this message ${(seen - alerted) / 1000} s late. " +
            "Allow autostart and unrestricted battery for Chintu."
        alerted - sent > LATE_MS -> "$app itself showed it ${(alerted - sent) / 1000} s after it was sent."
        else -> null
    }

    private companion object {
        const val LATE_MS = 10_000L
    }
}
