package com.chintu.assistant.calls

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Base64
import com.chintu.assistant.assist.PeopleBook
import com.chintu.assistant.core.Provider
import com.chintu.assistant.core.Transcription
import com.chintu.assistant.data.SecretStore
import com.chintu.assistant.data.Settings
import com.chintu.assistant.reply.Notifier
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Sends a finished call recording to Gemini and keeps the words as a text file. Only when switched on. */
object CallTranscriber {
    private const val FOLDER = "Documents/Chintu calls"
    private const val MAX_BYTES = 14 * 1024 * 1024 // Gemini's limit for audio sent inside the request is 20 MB.

    fun start(context: Context, recording: Uri, name: String, person: String, type: String = "audio/aac") {
        val app = context.applicationContext
        if (!Settings(app).transcribeCalls) return
        thread {
            val problem = try {
                write(app, recording, name, person, type)
            } catch (e: IOException) {
                "Couldn't reach Gemini. The recording is saved."
            } catch (e: IllegalStateException) {
                e.message
            }
            if (problem != null) {
                Settings(app).log("No transcript: $problem")
                Notifier.info(app, "transcript", "No transcript for $name", problem)
            }
        }
    }

    /** Null when the text file was written, otherwise why not. */
    private fun write(context: Context, recording: Uri, name: String, person: String, type: String): String? {
        val settings = Settings(context)
        val key = SecretStore(context).get(Provider.GEMINI.name) ?: return "Add a Gemini API key in Chintu's Setup."
        val audio = context.contentResolver.openInputStream(recording)?.use { it.readBytes() }
            ?: return "The recording can't be opened."
        if (audio.size > MAX_BYTES) return "The call is too long to write down (about 25 minutes is the limit)."

        val model = settings.model(Provider.GEMINI)
        val connection = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .openConnection() as HttpURLConnection
        val words = try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 180_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("x-goog-api-key", key)
            val body = Transcription.requestBody(Base64.encodeToString(audio, Base64.NO_WRAP), type)
            connection.outputStream.use { it.write(body.toByteArray()) }
            val status = connection.responseCode
            if (status != 200) return "Gemini returned error $status. The recording is saved."
            Transcription.text(connection.inputStream.bufferedReader().use { it.readText() })
                ?: return "Gemini gave no complete text. The recording is saved."
        } finally {
            connection.disconnect()
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.txt")
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
        }
        val file = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values)
            ?: return "The phone wouldn't create the text file."
        context.contentResolver.openOutputStream(file)?.use { it.write(words.toByteArray()) }
            ?: return "The phone wouldn't write the text file."
        val book = PeopleBook(context)
        if (person != "Hidden number") words.lines().filter { it.isNotBlank() }.forEach { book.said(person, "call", it) }
        Notifier.transcript(context, name, words)
        return null
    }
}
