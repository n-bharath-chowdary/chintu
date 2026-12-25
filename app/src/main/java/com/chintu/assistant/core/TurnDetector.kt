package com.chintu.assistant.core

/** Finds where the caller starts and stops talking, so Chintu answers when they have finished. */
class TurnDetector(private val waitMs: Int = 8_000, private val quietMs: Int = 900, private val longestMs: Int = 15_000) {
    enum class State { WAITING, SPEAKING, DONE, NOTHING }

    private var floor = 80.0
    private var waited = 0
    private var loud = 0
    private var quiet = 0
    private var spoken = 0
    private var state = State.WAITING

    fun feed(chunk: ByteArray): State {
        val level = Pcm.loudness(chunk)
        val speech = level > maxOf(MIN_LEVEL, floor * 3)
        // The line's background noise, learnt from the quiet parts.
        if (!speech) floor = floor * 0.95 + level * 0.05
        when (state) {
            State.WAITING -> {
                waited += Pcm.CHUNK_MS
                loud = if (speech) loud + Pcm.CHUNK_MS else 0
                if (loud >= START_MS) state = State.SPEAKING
                else if (waited >= waitMs) state = State.NOTHING
            }
            State.SPEAKING -> {
                spoken += Pcm.CHUNK_MS
                quiet = if (speech) 0 else quiet + Pcm.CHUNK_MS
                if (quiet >= quietMs || spoken >= longestMs) state = State.DONE
            }
            else -> {}
        }
        return state
    }

    private companion object {
        const val MIN_LEVEL = 250.0
        const val START_MS = 160
    }
}
