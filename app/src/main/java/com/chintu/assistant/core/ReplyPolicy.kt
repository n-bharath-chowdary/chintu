package com.chintu.assistant.core

enum class Decision { AUTO_SEND, DRAFT, IGNORE }

object ReplyPolicy {
    const val MAX_AUTO_PER_HOUR = 5
    const val MIN_GAP_MS = 20_000L
    private const val HOUR_MS = 3_600_000L

    /**
     * Auto-send needs the master switch on AND the contact picked. The rate limit stops two
     * auto-responders from talking to each other for ever; over the limit you get a draft.
     */
    fun decide(
        sender: Contact,
        allowed: Collection<Contact>,
        autoEnabled: Boolean,
        draftEnabled: Boolean,
        recentAutoSends: List<Long>,
        now: Long,
    ): Decision {
        if (autoEnabled && AllowList.isAllowed(sender, allowed)) {
            val lastHour = recentAutoSends.filter { now - it < HOUR_MS }
            val tooSoon = lastHour.any { now - it < MIN_GAP_MS }
            if (lastHour.size < MAX_AUTO_PER_HOUR && !tooSoon) return Decision.AUTO_SEND
            return Decision.DRAFT
        }
        return if (draftEnabled) Decision.DRAFT else Decision.IGNORE
    }
}
