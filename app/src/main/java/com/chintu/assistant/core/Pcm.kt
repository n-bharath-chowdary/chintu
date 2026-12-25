package com.chintu.assistant.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** 16-bit mono sound, as it goes into and comes out of a call. */
object Pcm {
    const val RATE = 16000
    const val CHUNK_MS = 20
    const val CHUNK = RATE / 1000 * CHUNK_MS * 2

    fun millis(bytes: Int): Long = bytes * 1000L / (RATE * 2)

    /** How loud a piece is. */
    fun loudness(pcm: ByteArray): Int {
        val samples = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val count = samples.remaining()
        if (count == 0) return 0
        var sum = 0.0
        while (samples.hasRemaining()) samples.get().toDouble().let { sum += it * it }
        return sqrt(sum / count).toInt()
    }

    /** A playable WAV file holding [pcm]. */
    fun wav(pcm: ByteArray): ByteArray {
        val out = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray())
        out.putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        out.put("data".toByteArray()).putInt(pcm.size).put(pcm)
        return out.array()
    }

    /** The sound in a 16-bit WAV file of any rate, as 16 kHz mono. Null if it isn't one. */
    fun fromWav(wav: ByteArray): ByteArray? {
        if (wav.size < 12 || String(wav, 0, 4) != "RIFF" || String(wav, 8, 4) != "WAVE") return null
        val data = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        var at = 12
        var channels = 0
        var rate = 0
        while (at + 8 <= wav.size) {
            val name = String(wav, at, 4)
            val size = data.getInt(at + 4)
            val start = at + 8
            if (name == "fmt " && start + 16 <= wav.size) {
                if (data.getShort(start).toInt() != 1 || data.getShort(start + 14).toInt() != 16) return null
                channels = data.getShort(start + 2).toInt()
                rate = data.getInt(start + 4)
            }
            if (name == "data") {
                if (channels < 1 || rate < 1) return null
                // Some engines write 0 or too much here when streaming.
                val length = if (size <= 0 || size > wav.size - start) wav.size - start else size
                return resample(data, start, length / (2 * channels), channels, rate)
            }
            if (size < 0) return null
            at = start + size + (size and 1)
        }
        return null
    }

    private fun resample(data: ByteBuffer, start: Int, frames: Int, channels: Int, rate: Int): ByteArray {
        fun sample(frame: Int): Int {
            var sum = 0
            for (channel in 0 until channels) sum += data.getShort(start + (frame * channels + channel) * 2)
            return sum / channels
        }
        val length = (frames.toLong() * RATE / rate).toInt()
        val out = ByteBuffer.allocate(length * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until length) {
            val exact = i.toDouble() * rate / RATE
            val frame = exact.toInt()
            val next = minOf(frame + 1, frames - 1)
            val mix = exact - frame
            out.putShort((sample(frame) * (1 - mix) + sample(next) * mix).toInt().toShort())
        }
        return out.array()
    }
}
