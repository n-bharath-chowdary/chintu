package com.chintu.assistant.calls

import android.Manifest
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.Settings.Secure
import android.widget.Toast
import com.chintu.assistant.data.Settings
import com.chintu.assistant.reply.Notifier
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Records the microphone during a call, with the speaker on so the other side is heard. Android gives a
 * microphone during calls only to apps with accessibility access, and some phones give silence anyway.
 */
object CallRecorder {
    private const val FOLDER = "Music/Chintu calls"
    private var recorder: MediaRecorder? = null
    private var file: ParcelFileDescriptor? = null
    private var saved: Uri? = null
    private var title = ""
    private var person = ""

    val recording get() = recorder != null

    fun enabled(context: Context): Boolean {
        val wanted = ComponentName(context, CaptureService::class.java)
        return Secure.getString(context.contentResolver, Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it) == wanted }
    }

    /** Null when recording started, otherwise why it didn't. */
    fun start(context: Context, who: String): String? {
        if (recording) return null
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return "Not recording: allow the microphone in Chintu's Setup."
        }
        if (!enabled(context)) return "Not recording: turn on call recording on Chintu's Calls screen."
        val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss"))
        val name = who.filter { it.isLetterOrDigit() || it == ' ' || it == '+' }.trim().ifEmpty { "call" }
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "$name $time.aac")
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/aac")
            put(MediaStore.Audio.Media.RELATIVE_PATH, FOLDER)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: return "Not recording: the phone wouldn't create the file."
        @Suppress("DEPRECATION")
        val next = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        try {
            val descriptor = context.contentResolver.openFileDescriptor(uri, "w") ?: throw IOException("no file")
            file = descriptor
            next.setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            next.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setAudioSamplingRate(16000)
            next.setAudioEncodingBitRate(64000) // About 8 kB a second.
            next.setOutputFile(descriptor.fileDescriptor)
            next.prepare()
            next.start()
            next.maxAmplitude // Starts the loudness reading that stop() checks.
        } catch (e: IOException) {
            return failed(context, next, uri, e)
        } catch (e: RuntimeException) {
            return failed(context, next, uri, e)
        }
        recorder = next
        saved = uri
        title = "$name $time"
        person = who
        return null
    }

    fun stop(context: Context) {
        val active = recorder ?: return
        val uri = saved
        recorder = null
        saved = null
        var heard = false
        var complete = true
        try {
            heard = active.maxAmplitude > 0
            active.stop()
        } catch (e: RuntimeException) {
            complete = false
        }
        active.release()
        file?.close()
        file = null
        if (uri == null) return
        val result = if (complete && heard) {
            context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            CallTranscriber.start(context, uri, title, person)
            if (Settings(context).transcribeCalls) "Recording saved in $FOLDER."
            else "Recording saved in $FOLDER. To get it in words, turn on Write the call down on the Calls screen."
        } else {
            context.contentResolver.delete(uri, null, null)
            "Nothing was recorded: this phone gave Chintu silence during the call."
        }
        Settings(context).log(result)
        Notifier.createChannels(context)
        Notifier.info(context, "recording", "Call recording", result)
        Toast.makeText(context, result, Toast.LENGTH_LONG).show()
    }

    private fun failed(context: Context, broken: MediaRecorder, uri: Uri, e: Exception): String {
        broken.release()
        file?.close()
        file = null
        context.contentResolver.delete(uri, null, null)
        Settings(context).log("Call recording failed to start: ${e.message}")
        return "This phone wouldn't start recording the call."
    }
}
