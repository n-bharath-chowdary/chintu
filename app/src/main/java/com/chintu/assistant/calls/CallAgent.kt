package com.chintu.assistant.calls

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.provider.MediaStore
import android.util.Base64
import com.chintu.assistant.assist.PeopleBook
import com.chintu.assistant.core.CallTalk
import com.chintu.assistant.core.Pcm
import com.chintu.assistant.core.Provider
import com.chintu.assistant.core.TurnDetector
import com.chintu.assistant.data.SecretStore
import com.chintu.assistant.data.Settings
import com.chintu.assistant.reply.Notifier
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Holds the conversation with the caller. Only Chintu's voice is put into the call; the phone's own
 * microphone is muted by [ChintuCallService]. [show] and [ended] arrive on the main thread.
 */
class CallAgent(
    context: Context,
    private val bridge: ICallBridge,
    private val voice: CallVoice,
    private val who: String,
    private val show: (String) -> Unit,
    /** Null when Chintu finished the conversation, otherwise why it couldn't. */
    private val ended: (String?) -> Unit,
) {
    private val context = context.applicationContext
    private val settings = Settings(this.context)
    private val main = Handler(Looper.getMainLooper())
    private val heard = LinkedBlockingQueue<ByteArray>()
    private val recording = ByteArrayOutputStream()
    private val lines = mutableListOf<String>()

    @Volatile private var stopped = false

    /** The call ended or you took it over. */
    fun stop() {
        stopped = true
        // Cuts the sound at once, not after what is already queued.
        try {
            bridge.close()
        } catch (e: RemoteException) {
            settings.log("The Shizuku helper had already stopped.")
        }
    }

    fun start() {
        thread(name = "call-agent") {
            val problem = try {
                run()
            } catch (e: IOException) {
                "The call audio stopped: ${e.message}"
            } catch (e: RemoteException) {
                "The Shizuku helper stopped."
            } catch (e: IllegalStateException) {
                e.message
            } finally {
                runCatching { bridge.close() }
                voice.close()
                save()
            }
            if (!stopped) main.post { if (!stopped) ended(problem) }
        }
    }

    private fun run(): String? {
        val down = ParcelFileDescriptor.createPipe()
        val up = ParcelFileDescriptor.createPipe()
        val problem = try {
            bridge.open(down[1], up[0])
        } finally {
            down[1].close()
            up[0].close()
        }
        val caller = DataInputStream(ParcelFileDescriptor.AutoCloseInputStream(down[0]))
        val mouth = ParcelFileDescriptor.AutoCloseOutputStream(up[1])
        try {
            if (problem != null) return problem
            thread(name = "call-ear") {
                try {
                    while (true) heard.put(ByteArray(Pcm.CHUNK).also(caller::readFully))
                } catch (e: IOException) {
                    // Closed: the conversation is over.
                }
            }
            converse(mouth)
            return null
        } finally {
            mouth.close()
            caller.close()
        }
    }

    private fun converse(mouth: java.io.OutputStream) {
        fun say(text: String) {
            if (stopped) return
            val sound = voice.sound(text) ?: throw IllegalStateException("The phone's speech engine couldn't speak.")
            line("Chintu: $text")
            recording.write(sound)
            val began = System.currentTimeMillis()
            var at = 0
            while (at < sound.size && !stopped) {
                val size = minOf(Pcm.CHUNK, sound.size - at)
                mouth.write(sound, at, size)
                at += size
            }
            // Wait until it has been heard, then forget what came in meanwhile: that is Chintu's own echo.
            while (!stopped && System.currentTimeMillis() - began < Pcm.millis(sound.size) + TAIL_MS) Thread.sleep(50)
            heard.clear()
        }

        val key = if (settings.callTalk) SecretStore(context).get(Provider.GEMINI.name) else null
        say(settings.greeting)
        var silences = 0
        var turns = 0
        while (!stopped && turns < MAX_TURNS) {
            val turn = listen()
            if (turn == null) {
                if (++silences == 2) break
                say("Are you still there?")
                continue
            }
            silences = 0
            turns++
            recording.write(turn)
            if (key == null) {
                // No conversation without Gemini: take the message until they stop, then close.
                while (!stopped && recording.size() < MAX_MESSAGE) recording.write(listen(quietWait = 4000) ?: break)
                say("Thank you. I'll pass that on. Goodbye.")
                return
            }
            val answer = reply(key, turn)
            if (answer == null) {
                say("Sorry, I can't reply just now. I'll pass your message on. Goodbye.")
                return
            }
            if (answer.heard.isNotEmpty()) line("Caller: ${answer.heard}")
            say(answer.reply)
            if (answer.end) return
        }
        if (turns > 0) say("Thank you. I'll pass that on. Goodbye.") else say("I couldn't hear you. Please call again. Goodbye.")
    }

    /** What the caller said in one go, or null if they said nothing. */
    private fun listen(quietWait: Int = 8000): ByteArray? {
        val detector = TurnDetector(waitMs = quietWait)
        val before = ArrayDeque<ByteArray>()
        val said = ByteArrayOutputStream()
        var dry = 0
        while (!stopped) {
            val chunk = heard.poll(1, TimeUnit.SECONDS)
            if (chunk == null) {
                if (++dry == 5) throw IOException("no sound is arriving from the caller")
                continue
            }
            dry = 0
            when (detector.feed(chunk)) {
                // Keep the last moment, so the first syllable isn't cut off.
                TurnDetector.State.WAITING -> {
                    before.addLast(chunk)
                    if (before.size > 20) before.removeFirst()
                }
                TurnDetector.State.SPEAKING -> {
                    while (before.isNotEmpty()) said.write(before.removeFirst())
                    said.write(chunk)
                }
                TurnDetector.State.DONE -> return said.toByteArray()
                TurnDetector.State.NOTHING -> return null
            }
        }
        // The call ended while they were talking: keep what they said.
        return said.toByteArray().takeIf { it.isNotEmpty() }
    }

    private fun reply(key: String, turn: ByteArray): CallTalk.Turn? {
        val model = settings.model(Provider.GEMINI)
        return try {
            val connection = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 8_000
                connection.readTimeout = 20_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("x-goog-api-key", key)
                val body = CallTalk.requestBody(lines, Base64.encodeToString(Pcm.wav(turn), Base64.NO_WRAP))
                connection.outputStream.use { it.write(body.toByteArray()) }
                val status = connection.responseCode
                if (status != 200) {
                    settings.log("Gemini returned error $status during a call.")
                    null
                } else {
                    CallTalk.turn(connection.inputStream.bufferedReader().use { it.readText() })
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            settings.log("Couldn't reach Gemini during a call.")
            null
        }
    }

    private fun line(text: String) {
        lines += text
        main.post { if (!stopped) show(text) }
    }

    /** Both voices as a sound file, and the words where there are words. */
    private fun save() {
        if (recording.size() == 0) return
        val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss"))
        val name = who.filter { it.isLetterOrDigit() || it == ' ' || it == '+' }.trim().ifEmpty { "call" }
        val title = "$name $time"
        val sound = store(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "$title.wav", "audio/x-wav", "Music/Chintu calls", Pcm.wav(recording.toByteArray()))
        val saved = if (sound != null) "Saved in Music/Chintu calls." else "The phone wouldn't save the recording."
        val book = PeopleBook(context)
        // The caller's words are only here when Gemini heard them.
        if (lines.any { it.startsWith("Caller: ") }) {
            val words = lines.joinToString("\n")
            store(MediaStore.Files.getContentUri("external"), "$title.txt", "text/plain", "Documents/Chintu calls", words.toByteArray())
            if (who != "Hidden number") lines.filter { it.startsWith("Caller: ") }.forEach { book.said(who, "them", it.removePrefix("Caller: ")) }
            Notifier.transcript(context, title, words)
        } else if (sound != null) {
            CallTranscriber.start(context, sound, title, who, "audio/wav")
        }
        settings.log("Chintu took a call from $who. $saved")
        Notifier.createChannels(context)
        Notifier.info(context, "recording", "Chintu took a call from $who", saved)
    }

    private fun store(collection: Uri, file: String, type: String, folder: String, bytes: ByteArray): Uri? = try {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file)
            put(MediaStore.MediaColumns.MIME_TYPE, type)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
        }
        context.contentResolver.insert(collection, values)?.also { uri ->
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        }
    } catch (e: IOException) {
        settings.log("Couldn't save $file: ${e.message}")
        null
    } catch (e: IllegalArgumentException) {
        settings.log("Couldn't save $file: ${e.message}")
        null
    }

    private companion object {
        const val MAX_TURNS = 8
        const val TAIL_MS = 400L
        const val MAX_MESSAGE = 16000 * 2 * 120 // Two minutes.
    }
}
