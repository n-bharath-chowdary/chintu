package com.chintu.assistant.assist

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.chintu.assistant.data.Settings
import java.util.Locale

/** Process-wide, so speech carries on when another app comes to the front. */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null
    private var after: (() -> Unit)? = null
    private var usage = AudioAttributes.USAGE_ASSISTANT
    private val LANGUAGES = setOf("en", "hi", "te", "ta", "kn", "ml", "mr", "bn", "gu", "pa", "ur")

    /** [ringing] plays on the ringtone stream, so it can be heard while the phone rings. */
    fun speak(context: Context, text: String, ringing: Boolean = false, loud: Boolean = false, done: (() -> Unit)? = null) {
        after = done
        usage = when {
            ringing -> AudioAttributes.USAGE_NOTIFICATION_RINGTONE
            loud -> AudioAttributes.USAGE_MEDIA // Out of the loudspeaker during a call.
            else -> AudioAttributes.USAGE_ASSISTANT
        }
        val app = context.applicationContext
        val engine = tts
        if (engine != null && ready) {
            say(app, engine, text)
            return
        }
        waiting = text
        if (engine != null) return
        tts = TextToSpeech(app) { status ->
            if (status != TextToSpeech.SUCCESS) {
                Settings(app).log("Text-to-speech failed to start. Check Settings > Text-to-speech output.")
                tts = null
                return@TextToSpeech
            }
            ready = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    Handler(Looper.getMainLooper()).post {
                        val next = after
                        after = null
                        next?.invoke()
                    }
                }

                @Deprecated("Required by the platform class.")
                override fun onError(utteranceId: String?) {
                    after = null
                }
            })
            waiting?.let { line -> tts?.let { say(app, it, line) } }
            waiting = null
        }
    }

    /** The voices the phone's speech engine offers for Indian languages and English. Empty until it has started. */
    fun voices(context: Context, ready: (List<Voice>) -> Unit) {
        val engine = tts
        if (engine != null && this.ready) {
            ready(usable(engine))
            return
        }
        speak(context, "")
        Handler(Looper.getMainLooper()).postDelayed({ ready(tts?.let { if (this.ready) usable(it) else null }.orEmpty()) }, 1500)
    }

    private fun usable(engine: TextToSpeech): List<Voice> =
        runCatching { engine.voices }.getOrNull().orEmpty()
            .filter { it.locale.language in LANGUAGES && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
            .sortedWith(compareBy({ it.locale.displayName }, { it.name }))

    private fun say(context: Context, engine: TextToSpeech, text: String) {
        val settings = Settings(context)
        // Set every time, so a change in Setup is heard at once.
        engine.language = Locale("en", "IN")
        usable(engine).firstOrNull { it.name == settings.voice }?.let { engine.voice = it }
        engine.setSpeechRate(settings.voiceSpeed)
        engine.setPitch(settings.voicePitch)
        engine.setAudioAttributes(AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "chintu")
    }

    fun stop() {
        after = null
        waiting = null
        tts?.stop()
    }
}
