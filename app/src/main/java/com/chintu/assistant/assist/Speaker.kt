package com.chintu.assistant.assist

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.chintu.assistant.core.Language
import com.chintu.assistant.data.Settings
import java.util.Locale

/** Process-wide, so speech carries on when another app comes to the front. */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: Pair<String, String?>? = null
    private var after: (() -> Unit)? = null
    private val LANGUAGES = Language.entries.map { it.locale.language }.toSet()

    /** [native] is [text] in its language's own writing, used when the phone has a voice for it. */
    fun speak(context: Context, text: String, native: String? = null, done: (() -> Unit)? = null) {
        after = done
        val app = context.applicationContext
        val engine = tts
        if (engine != null && ready) {
            say(app, engine, text, native)
            return
        }
        waiting = text to native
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
            waiting?.let { (line, own) -> tts?.let { say(app, it, line, own) } }
            waiting = null
        }
    }

    /** Starts the speech engine ahead of the first thing to say. */
    fun warm(context: Context) {
        if (tts == null) speak(context, "")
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

    private fun has(engine: TextToSpeech, language: Language) =
        runCatching { engine.isLanguageAvailable(language.locale) >= TextToSpeech.LANG_AVAILABLE }.getOrDefault(false)

    private fun say(context: Context, engine: TextToSpeech, text: String, native: String?) {
        val settings = Settings(context)
        val own = native?.takeIf { Language.ofScript(it)?.let { language -> has(engine, language) } == true }
        val line = own ?: text
        // Words in another alphabet need that language's voice; an English one stays silent or spells them.
        val script = Language.ofScript(line)?.takeIf { has(engine, it) }
        // Set every time, so a change in Setup is heard at once.
        engine.language = script?.locale ?: Locale("en", "IN")
        if (script == null) usable(engine).firstOrNull { it.name == settings.voice }?.let { engine.voice = it }
        engine.setSpeechRate(settings.voiceSpeed)
        engine.setPitch(settings.voicePitch)
        engine.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        engine.speak(line, TextToSpeech.QUEUE_FLUSH, null, "chintu")
    }

    fun stop() {
        after = null
        waiting = null
        tts?.stop()
    }
}
