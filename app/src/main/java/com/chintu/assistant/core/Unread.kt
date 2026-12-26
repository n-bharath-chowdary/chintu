package com.chintu.assistant.core

/** The messages one person has sent that you haven't answered. They are read and answered together. */
object Unread {
    const val MAX = 10
    /** Some apps keep old chat in the alert, so nothing much older than the newest message counts. */
    private const val SPAN_MS = 6 * 60 * 60_000L

    data class Part(val at: Long, val text: String)

    /**
     * [held] from earlier alerts and [fresh] from this one, oldest first. What was held from before [myLast],
     * your own last message in the chat, has been answered. [fresh] is already only what came after it.
     */
    fun merge(held: List<Part>, fresh: List<Part>, myLast: Long): List<Part> {
        val all = (held.filter { it.at > myLast } + fresh).distinct().sortedBy { it.at }
        val newest = all.lastOrNull()?.at ?: return emptyList()
        return all.filter { newest - it.at <= SPAN_MS }.takeLast(MAX)
    }

    /** As one passage, with a stop after each message so it is read with a pause. */
    fun together(texts: List<String>): String = texts.joinToString(" ") {
        val text = it.trim()
        if (text.lastOrNull() in listOf('.', '?', '!', '…', '।')) text else "$text."
    }
}
