package com.chintu.assistant.assist

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import com.chintu.assistant.R
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.llm.LlmClient
import java.time.LocalDateTime
import java.util.concurrent.Executors

/** The panel shown by the assistant gesture, the notification's Talk button and the app. */
class AssistActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var recognizer: SpeechRecognizer? = null
    private lateinit var status: TextView
    private lateinit var input: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_assist)
        window.setLayout(-1, -2)
        status = findViewById(R.id.status)
        input = findViewById(R.id.input)
        findViewById<Button>(R.id.mic).setOnClickListener { listen() }
        findViewById<Button>(R.id.go).setOnClickListener { run(input.text.toString()) }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) run(input.text.toString())
            actionId == EditorInfo.IME_ACTION_GO
        }
        if (savedInstanceState == null && startsListening(intent)) listen()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (startsListening(intent)) listen()
    }

    private fun startsListening(intent: Intent) =
        intent.action == Intent.ACTION_ASSIST || intent.action == Intent.ACTION_VOICE_COMMAND ||
            intent.action == ACTION_LISTEN

    override fun onStop() {
        recognizer?.cancel()
        super.onStop()
    }

    override fun onDestroy() {
        recognizer?.destroy()
        worker.shutdown()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) listen()
        else status.text = "Microphone permission is off. You can still type."
    }

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "No speech recognition on this phone. Install or enable the Google app, or type."
            return
        }
        Speaker.stop()
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).also {
            it.setRecognitionListener(listener)
            it.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN"),
            )
        }
        status.text = "Listening…"
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle) {
            val heard = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (heard.isNullOrBlank()) status.text = "I didn't catch that."
            else {
                input.setText(heard)
                run(heard)
            }
        }

        override fun onError(error: Int) {
            status.text = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't catch that. Tap the mic to retry."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition needs internet."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Give the Google app microphone permission."
                else -> "Speech recognition error $error. Tap the mic to retry."
            }
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { status.text = "Thinking…" }
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun run(text: String) {
        if (text.isBlank()) return
        val parsed = CommandParser.parse(text)
        if (parsed !is Command.Unknown) {
            finishCommand(parsed)
            return
        }
        status.text = "Thinking…"
        worker.execute {
            try {
                val command = LlmProtocol.parseCommand(
                    LlmClient(this)
                    .complete(LlmProtocol.commandPrompt(LocalDateTime.now()), parsed.text, LlmProtocol.COMMAND_TOKENS),
                )
                runOnUiThread { if (!isFinishing && !isDestroyed) finishCommand(command) }
            } catch (e: LlmException) {
                runOnUiThread { say(e.message!!) }
            }
        }
    }

    private fun finishCommand(command: Command) = say(CommandExecutor(this).execute(command))

    private fun say(text: String) {
        status.text = text
        Speaker.speak(this, text)
    }

    companion object {
        const val ACTION_LISTEN = "com.chintu.assistant.LISTEN"
    }
}
