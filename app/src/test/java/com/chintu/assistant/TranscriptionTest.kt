package com.chintu.assistant

import com.chintu.assistant.core.Transcription
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranscriptionTest {
    @Test fun theAudioGoesWithThePrompt() {
        val parts = JSONObject(Transcription.requestBody("QUJD", "audio/aac"))
            .getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals(Transcription.PROMPT, parts.getJSONObject(0).getString("text"))
        assertEquals("QUJD", parts.getJSONObject(1).getJSONObject("inline_data").getString("data"))
    }

    @Test fun readsTheTextAndRefusesACutOffAnswer() {
        fun answer(reason: String) =
            """{"candidates":[{"content":{"parts":[{"text":"Speaker 1: hello"}]},"finishReason":"$reason"}]}"""
        assertEquals("Speaker 1: hello", Transcription.text(answer("STOP")))
        assertNull(Transcription.text(answer("MAX_TOKENS")))
        assertNull(Transcription.text("""{"promptFeedback":{}}"""))
    }
}
