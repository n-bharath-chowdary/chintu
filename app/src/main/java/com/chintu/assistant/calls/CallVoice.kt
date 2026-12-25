package com.chintu.assistant.calls

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.chintu.assistant.core.Pcm
import com.chintu.assistant.data.Settings
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Turns Chintu's words into sound that can be put into a call. Never call [sound] on the main thread. */
class CallVoice(private val context: Context) {
    private val started = CountDownLatch(1)

    @Volatile private var ok = false
    private val engine = TextToSpeech(context.applicationContext) { status ->
        ok = status == TextToSpeech.SUCCESS
        started.countDown()
    }

    /** 16 kHz mono sound, or null when the phone's speech engine fails. */
    fun sound(text: String): ByteArray? {
        if (!started.await(5, TimeUnit.SECONDS) || !ok) return null
        val settings = Settings(context)
        engine.language = Locale("en", "IN")
        runCatching { engine.voices }.getOrNull()?.firstOrNull { it.name == settings.voice }?.let { engine.voice = it }
        engine.setSpeechRate(settings.voiceSpeed)
        engine.setPitch(settings.voicePitch)
        val done = CountDownLatch(1)
        var failed = false
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) = done.countDown()

            @Deprecated("Required by the platform class.")
            override fun onError(utteranceId: String?) {
                failed = true
                done.countDown()
            }
        })
        val file = File(context.cacheDir, "call_voice.wav")
        if (engine.synthesizeToFile(text, null, file, "call") != TextToSpeech.SUCCESS) return null
        if (!done.await(15, TimeUnit.SECONDS) || failed) return null
        return Pcm.fromWav(file.readBytes()).also { file.delete() }
    }

    fun close() = engine.shutdown()
}
