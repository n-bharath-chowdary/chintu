package com.chintu.assistant.core

import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Asks models in order. One that fails hands over to the next at once; one that is only slow gets [patienceMs]
 * before the next is asked as well, and then whichever answers first is used. So a silent one costs seconds, not
 * its whole network timeout.
 */
class Relay(private val patienceMs: Long, private val giveUpMs: Long) {
    /** [why] says, for each earlier one in the order, why its answer wasn't used. */
    data class Answer(val text: String, val index: Int, val tookMs: Long, val why: List<String>)

    private class Done(val index: Int, val result: Result<String>)

    /**
     * [ask] runs on a thread of its own. [unlimited] marks one that may take as long as it needs, as the phone's own
     * model does. [wanted] turns false when the answer is no longer needed, and nobody further is asked.
     */
    fun run(
        names: List<String>, unlimited: (Int) -> Boolean, wanted: () -> Boolean = { true }, ask: (Int) -> String,
    ): Answer {
        val done = LinkedBlockingQueue<Done>()
        val started = LongArray(names.size)
        val failed = arrayOfNulls<Throwable>(names.size)
        var asked = 0
        fun next() {
            if (!wanted()) throw LlmException(REPLACED)
            val index = asked++
            started[index] = now()
            thread(isDaemon = true, name = "ask-${names[index]}") { done.put(Done(index, runCatching { ask(index) })) }
        }
        next()
        while (true) {
            val more = asked < names.size
            val limit = when {
                more -> patienceMs
                (0 until asked).any { unlimited(it) && failed[it] == null } -> Long.MAX_VALUE / 2
                else -> giveUpMs
            }
            val left = started[asked - 1] + limit - now()
            val finished = if (left > 0) done.poll(left, TimeUnit.MILLISECONDS) else done.poll()
            if (finished == null) {
                if (more) next() else throw failed.firstNotNullOfOrNull { it }
                    ?: LlmException("${names[0]} didn't answer within ${giveUpMs / 1000} s. Check the internet connection.")
                continue
            }
            val index = finished.index
            val text = finished.result.getOrElse {
                failed[index] = it
                null
            }
            if (text != null) {
                val why = (0 until index).map { failed[it]?.message ?: "${names[it]} was slow (${(now() - started[it]) / 1000} s)." }
                return Answer(text, index, now() - started[index], why)
            }
            // The first failure is the one to report: it is about the model you chose.
            if (failed.none { it == null }) throw failed[0]!!
            // One asked earlier, failing after all, needs no further step: the next is already at work.
            if (index == asked - 1) next()
        }
    }

    private fun now() = System.nanoTime() / 1_000_000

    companion object {
        const val REPLACED = "A newer message replaced this one."
    }
}
