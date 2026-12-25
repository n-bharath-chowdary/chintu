package com.chintu.assistant.core

enum class CallAction { RING, SILENCE, REJECT }

object CallPolicy {
    private const val TEXT_GAP_MS = 3_600_000L

    fun same(a: String, b: String): Boolean {
        val key = AllowList.key(a)
        return key.startsWith("#") && key.length > 1 && key == AllowList.key(b)
    }

    fun decide(number: String?, isContact: Boolean, blocked: Set<String>, silenceUnknown: Boolean): CallAction = when {
        number != null && blocked.any { same(it, number) } -> CallAction.REJECT
        silenceUnknown && !isContact -> CallAction.SILENCE
        else -> CallAction.RING
    }

    /** Automatic texts go only to numbers opted in, at most once an hour, never to short codes. */
    fun autoText(number: String, optedIn: Set<String>, lastSent: Long, now: Long): Boolean =
        number.count(Char::isDigit) >= 10 && optedIn.any { same(it, number) } && now - lastSent >= TEXT_GAP_MS
}
