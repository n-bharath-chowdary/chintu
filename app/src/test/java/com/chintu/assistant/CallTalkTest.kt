package com.chintu.assistant

import com.chintu.assistant.core.CallTalk
import com.chintu.assistant.core.Pcm
import com.chintu.assistant.core.TurnDetector
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallTalkTest {
    private fun chunk(level: Int) = ByteArray(Pcm.CHUNK) { i -> (if (i % 2 == 0) level and 0xff else level shr 8).toByte() }

    private fun feed(detector: TurnDetector, level: Int, ms: Int): TurnDetector.State {
        var state = TurnDetector.State.WAITING
        repeat(ms / Pcm.CHUNK_MS) { state = detector.feed(chunk(level)) }
        return state
    }

    @Test fun waitsForTheCallerToFinish() {
        val detector = TurnDetector()
        assertEquals(TurnDetector.State.WAITING, feed(detector, 20, 1000))
        assertEquals(TurnDetector.State.SPEAKING, feed(detector, 3000, 500))
        assertEquals(TurnDetector.State.SPEAKING, feed(detector, 20, 500))
        assertEquals(TurnDetector.State.SPEAKING, feed(detector, 3000, 200))
        assertEquals(TurnDetector.State.DONE, feed(detector, 20, 900))
    }

    @Test fun givesUpOnSilenceAndIgnoresAClick() {
        val detector = TurnDetector()
        feed(detector, 3000, 60)
        assertEquals(TurnDetector.State.NOTHING, feed(detector, 0, 8000))
    }

    @Test fun readsSpeechEngineSound() {
        val pcm = chunk(1000)
        assertArrayEquals(pcm, Pcm.fromWav(Pcm.wav(pcm)))
        // 32 kHz in, half as many samples out.
        val fast = Pcm.wav(pcm)
        fast[24] = 0x00; fast[25] = 0x7d
        assertEquals(pcm.size / 2, Pcm.fromWav(fast)!!.size)
        assertNull(Pcm.fromWav("not a sound file at all".toByteArray()))
        assertEquals(1000, Pcm.loudness(pcm))
    }

    @Test fun readsTheModelsTurn() {
        fun response(text: String) = org.json.JSONObject().put(
            "candidates",
            org.json.JSONArray().put(
                org.json.JSONObject().put("finishReason", "STOP").put(
                    "content",
                    org.json.JSONObject().put("parts", org.json.JSONArray().put(org.json.JSONObject().put("text", text))),
                ),
            ),
        ).toString()
        assertEquals(
            CallTalk.Turn("it's Ravi", "Thanks Ravi.", true),
            CallTalk.turn(response("```json\n{\"heard\":\"it's Ravi\",\"reply\":\"Thanks Ravi.\",\"end\":true}\n```")),
        )
        assertNull(CallTalk.turn(response("sorry")))
        assertNull(CallTalk.turn(response("{\"heard\":\"x\"}")))
    }
}
