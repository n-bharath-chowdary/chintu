package com.chintu.assistant.assist

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import com.chintu.assistant.data.Settings
import java.util.Locale

/** Process-wide, so speech carries on when another app comes to the front. */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null
    private var usage = AudioAttributes.USAGE_ASSISTANT

    /** [ringing] plays on the ringtone stream, so it can be heard while the phone rings. */
    fun speak(context: Context, text: String, ringing: Boolean = false) {
        usage = if (ringing) AudioAttributes.USAGE_NOTIFICATION_RINGTONE else AudioAttributes.USAGE_ASSISTANT
        val engine = tts
        if (engine != null && ready) {
            say(engine, text)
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
            waiting?.let { line -> tts?.let { say(it, line) } }
            waiting = null
        }
    }

    private fun say(engine: TextToSpeech, text: String) {
        engine.setAudioAttributes(AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "chintu")
    }

    fun stop() {
        waiting = null
        tts?.stop()
    }
}
