package com.chintu.assistant.assist

import android.content.Context
import android.speech.tts.TextToSpeech
import com.chintu.assistant.data.Settings
import java.util.Locale

/** Process-wide, so speech carries on when another app comes to the front. */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null

    fun speak(context: Context, text: String) {
        val engine = tts
        if (engine != null && ready) {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "chintu")
            return
        }
        waiting = text
        if (engine != null) return
        val app = context.applicationContext
        tts = TextToSpeech(app) { status ->
            if (status != TextToSpeech.SUCCESS) {
                Settings(app).log("Text-to-speech failed to start. Check Settings > Text-to-speech output.")
                tts = null
                return@TextToSpeech
            }
            tts?.language = Locale("en", "IN")
            ready = true
            waiting?.let { tts?.speak(it, TextToSpeech.QUEUE_FLUSH, null, "chintu") }
            waiting = null
        }
    }

    fun stop() {
        waiting = null
        tts?.stop()
    }
}
