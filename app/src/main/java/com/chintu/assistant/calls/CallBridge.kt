package com.chintu.assistant.calls

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import com.chintu.assistant.core.Pcm
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Started by Shizuku in its own process, with the access a computer on a USB cable would have. That access
 * is what lets it play sound to the person on a phone call and hear them; no ordinary app may. It uses
 * Android's own call-audio features, which are hidden from apps, so they are reached by reflection.
 */
@Keep
@SuppressLint("PrivateApi", "DiscouragedPrivateApi", "BlockedPrivateApi", "SoonBlockedPrivateApi", "MissingPermission")
class CallBridge @Keep constructor(base: Context) : ICallBridge.Stub() {
    private val shell: Context = ShellContext(base)

    /** Goes up on every start and stop, so the threads of an older call know to finish. */
    @Volatile private var session = 0
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null

    override fun destroy() {
        close()
        exitProcess(0)
    }

    override fun check(): String? = attempt {
        when {
            Build.VERSION.SDK_INT < 34 -> "Talking on calls needs Android 14 or newer."
            !interceptable() -> "This phone doesn't let call audio be reached, so Chintu can't speak on its calls."
            else -> null
        }
    }

    override fun open(caller: ParcelFileDescriptor, voice: ParcelFileDescriptor): String? {
        close()
        return try {
            check() ?: attempt {
                if (Build.VERSION.SDK_INT >= 34) start(caller, voice) else "Talking on calls needs Android 14 or newer."
            }
        } finally {
            // start() works on its own copies; a second open end would keep the app from seeing the sound stop.
            runCatching { caller.close() }
            runCatching { voice.close() }
        }
    }

    @Synchronized
    override fun close() {
        session++
        // Stopping unblocks a read or write in progress; each thread then releases what it used.
        runCatching { record?.stop() }
        runCatching { track?.pause(); track?.flush() }
        record = null
        track = null
    }

    @RequiresApi(34)
    private fun start(caller: ParcelFileDescriptor, voice: ParcelFileDescriptor): String? {
        val audio = shell.getSystemService(AudioManager::class.java)
        // The call's audio can only be opened once the phone has switched to call mode.
        var waited = 0
        while (audio.mode != AudioManager.MODE_IN_CALL && waited < 3000) {
            Thread.sleep(100)
            waited += 100
        }
        if (audio.mode != AudioManager.MODE_IN_CALL) return "The call never started its audio."

        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(Pcm.RATE)
        val incoming = format.setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
        val outgoing = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(Pcm.RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()

        // The caller's side only (VOICE_DOWNLINK = 3).
        val hearing = AudioAttributes.Builder().also { call(it, "setInternalCapturePreset", Int::class.java, 3) }.build()
        val recording = AudioRecord.Builder().setAudioFormat(incoming).setBufferSizeInBytes(BUFFER).setContext(shell)
        call(recording, "setAudioAttributes", AudioAttributes::class.java, hearing)
        call(recording, "setCallRedirectionMode", Int::class.java, PSTN)
        val ear = recording.build()

        // Sound put into the call itself (USAGE_CALL_ASSISTANT = 17), not out of the speaker.
        val speaking = AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .also { call(it, "setSystemUsage", Int::class.java, 17) }.build()
        val playing = AudioTrack.Builder().setAudioAttributes(speaking).setAudioFormat(outgoing)
            .setBufferSizeInBytes(BUFFER).setTransferMode(AudioTrack.MODE_STREAM).setContext(shell)
        call(playing, "setCallRedirectionMode", Int::class.java, PSTN)
        val mouth = playing.build()

        ear.startRecording()
        mouth.play()
        record = ear
        track = mouth
        val to = caller.dup()
        val from = voice.dup()
        val mine = ++session

        thread(name = "caller") {
            val buffer = ByteArray(Pcm.CHUNK)
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(to).use { out ->
                    while (session == mine) {
                        val count = ear.read(buffer, 0, buffer.size)
                        if (count <= 0) break
                        out.write(buffer, 0, count)
                    }
                }
            } catch (e: IOException) {
                // The app closed its end: the conversation is over.
            } finally {
                ear.release()
            }
        }
        thread(name = "voice") {
            val buffer = ByteArray(Pcm.CHUNK)
            try {
                ParcelFileDescriptor.AutoCloseInputStream(from).use { input ->
                    while (session == mine) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        mouth.write(buffer, 0, count)
                    }
                }
            } catch (e: IOException) {
                // The same: nothing more to say.
            } finally {
                mouth.release()
            }
        }
        return null
    }

    private fun interceptable(): Boolean {
        val audio = shell.getSystemService(AudioManager::class.java)
        return AudioManager::class.java.getMethod("isPstnCallAudioInterceptable").invoke(audio) as Boolean
    }

    private fun call(target: Any, name: String, type: Class<*>, value: Any) {
        target.javaClass.getMethod(name, type).invoke(target, value)
    }

    /** Turns anything Android throws here into a sentence; none of it may cross to the app as a crash. */
    private fun attempt(work: () -> String?): String? = try {
        work()
    } catch (e: InvocationTargetException) {
        "Android refused call audio: ${e.cause?.message ?: e.cause?.javaClass?.simpleName}"
    } catch (e: ReflectiveOperationException) {
        "This phone's Android lacks the call-audio feature (${e.message})."
    } catch (e: RuntimeException) {
        "Android refused call audio: ${e.message ?: e.javaClass.simpleName}"
    } catch (e: IOException) {
        "The sound pipe failed: ${e.message}"
    }

    /** Android checks that the caller's name matches its access, so this process gives the shell's name. */
    private class ShellContext(base: Context) : ContextWrapper(base) {
        override fun getPackageName() = SHELL

        override fun getOpPackageName() = SHELL

        @RequiresApi(31)
        override fun getAttributionSource(): AttributionSource =
            AttributionSource.Builder(Process.myUid()).setPackageName(SHELL).build()
    }

    private companion object {
        const val SHELL = "com.android.shell"
        const val PSTN = 1 // AudioManager.CALL_REDIRECT_PSTN
        const val BUFFER = 8 * Pcm.CHUNK
    }
}
