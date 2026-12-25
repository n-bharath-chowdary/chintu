package com.chintu.assistant.assist

import android.Manifest
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import com.chintu.assistant.R
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.data.Settings
import com.chintu.assistant.llm.LlmClient
import com.chintu.assistant.llm.LocalModel
import com.chintu.assistant.core.Provider
import com.chintu.assistant.ui.ChintuView
import com.chintu.assistant.wake.WakeService
import com.chintu.assistant.ui.padForSystemBars
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import java.time.LocalDateTime
import java.util.concurrent.Executors

/** The panel shown by the assistant gesture, the notification's Talk button and the app. */
class AssistActivity : AppCompatActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var recognizer: SpeechRecognizer? = null
    private lateinit var status: TextView
    private lateinit var input: EditText
    private lateinit var orb: ChintuView
    private var visible = false
    private var spoke = false
    private var retried = false
    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@registerForActivityResult
        contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use {
            if (!it.moveToFirst()) return@use
            val number = it.getString(1) ?: return@use
            say(Contacts(this).chosen(Person(it.getString(0) ?: number, number)))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_assist)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        padForSystemBars(R.id.scrim)
        // A tap above the sheet closes it.
        findViewById<View>(R.id.scrim).setOnClickListener { finish() }
        orb = findViewById(R.id.orb)
        orb.setOnClickListener { listen() }
        findViewById<View>(R.id.root).startAnimation(android.view.animation.AnimationUtils.loadAnimation(this, R.anim.rise_in))
        status = findViewById(R.id.status)
        input = findViewById(R.id.input)
        findViewById<View>(R.id.mic).setOnClickListener { listen() }
        findViewById<View>(R.id.pick).setOnClickListener {
            try {
                picker.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
            } catch (e: ActivityNotFoundException) {
                trouble("No contacts app to pick from. Say the number instead.")
            }
        }
        findViewById<View>(R.id.go).setOnClickListener { typed() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) typed()
            actionId == EditorInfo.IME_ACTION_GO
        }
        if (Settings(this).provider == Provider.LOCAL) LocalModel.warm(this)
        if (savedInstanceState == null) {
            if (startsListening(intent)) listen() else aboutMessage(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (startsListening(intent)) listen() else aboutMessage(intent)
    }

    /** The Read it and Reply buttons on a message notification. */
    private fun aboutMessage(intent: Intent) {
        val conversation = intent.data?.schemeSpecificPart ?: return
        val words = when (intent.action) {
            ACTION_READ -> Messages(this).read(conversation = conversation)
            ACTION_REPLY -> Messages(this).reply(conversation = conversation)
            else -> return
        }
        spoke = true
        visible = true
        say(words)
    }

    private fun startsListening(intent: Intent) =
        intent.action == Intent.ACTION_ASSIST || intent.action == Intent.ACTION_VOICE_COMMAND ||
            intent.action == ACTION_LISTEN

    override fun onStart() {
        super.onStart()
        visible = true
        WakeService.pause(this)
    }

    override fun onStop() {
        visible = false
        recognizer?.cancel()
        WakeService.sync(this)
        super.onStop()
    }

    override fun onDestroy() {
        recognizer?.destroy()
        worker.shutdown()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) listen()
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
        retried = false
        startRecognizer()
        status.text = "Listening…"
        orb.mood = ChintuView.Mood.LISTENING
    }

    // One connection to the phone's speech service is kept. Tearing it down and building a new one for every
    // question is what makes some phones answer "server disconnected" (error 11).
    private fun startRecognizer() {
        val active = recognizer?.also { it.cancel() }
            ?: SpeechRecognizer.createSpeechRecognizer(this).also {
                it.setRecognitionListener(listener)
                recognizer = it
            }
        active.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Settings(this).speechLanguage)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true),
        )
    }

    /** The speech service dropped or wasn't free: connect afresh and try once more. */
    private fun recover(error: Int): Boolean {
        if (retried || error !in DROPPED) return false
        retried = true
        recognizer?.destroy()
        recognizer = null
        status.postDelayed({ if (visible && !isDestroyed) startRecognizer() }, RETRY_MS)
        return true
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle) {
            val heard = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (heard.isNullOrBlank()) trouble("I didn't catch that.")
            else {
                input.setText(heard)
                spoke = true
                run(heard)
            }
        }

        override fun onError(error: Int) {
            if (recover(error)) return
            orb.mood = ChintuView.Mood.TROUBLE
            status.text = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't catch that. Tap the mic to retry."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition needs internet."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Give the Google app microphone permission."
                in DROPPED -> "The phone's speech service keeps dropping (error $error). Update the Google app, or type."
                else -> "Speech recognition error $error. Tap the mic to retry."
            }
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) = orb.hear(rmsdB)
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() = think()
        override fun onPartialResults(partialResults: Bundle?) {
            // Show the words as they are heard, so a mishearing is visible at once.
            val heard = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!heard.isNullOrBlank()) input.setText(heard)
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun typed() {
        spoke = false
        run(input.text.toString())
    }

    private fun run(text: String) {
        if (text.isBlank()) return
        Messages(this).answer(text)?.let {
            say(it)
            return
        }
        var parsed = CommandParser.parse(text)
        // "tell me about black holes" is a question for the model, not about a person.
        val asked = parsed
        if (asked is Command.About && PeopleBook(this).find(asked.who) == null) parsed = Command.Unknown(text)
        // While a question is waiting, plain words are the answer to it.
        if (parsed is Command.Unknown) {
            Contacts(this).answer(parsed.text)?.let {
                say(it)
                return
            }
        }
        if (parsed !is Command.Unknown) {
            finishCommand(parsed)
            return
        }
        think()
        worker.execute {
            try {
                val command = LlmProtocol.parseCommand(
                    LlmClient(this)
                    .complete(LlmProtocol.commandPrompt(LocalDateTime.now()), parsed.text, LlmProtocol.COMMAND_TOKENS),
                )
                runOnUiThread { if (!isFinishing && !isDestroyed) finishCommand(command) }
            } catch (e: LlmException) {
                runOnUiThread { say(e.message!!, ChintuView.Mood.TROUBLE) }
            }
        }
    }

    private fun finishCommand(command: Command) = say(CommandExecutor(this).execute(command))

    private fun think() {
        status.text = "Thinking…"
        orb.mood = ChintuView.Mood.THINKING
    }

    private fun trouble(text: String) {
        orb.mood = ChintuView.Mood.TROUBLE
        status.text = text
    }

    private fun say(text: String, mood: ChintuView.Mood = ChintuView.Mood.READY) {
        orb.mood = mood
        status.text = text
        val asking = Contacts.pending() != null
        findViewById<View>(R.id.pick).visibility = if (asking) View.VISIBLE else View.GONE
        // Asked out loud, so listen for the answer once the question has been spoken.
        val replying = Messages.takeListen()
        val next = if ((asking || replying) && spoke) ({ if (visible) listen() }) else null
        if (text.isNotEmpty()) Speaker.speak(this, text, done = next)
    }

    companion object {
        const val ACTION_LISTEN = "com.chintu.assistant.LISTEN"
        const val ACTION_READ = "com.chintu.assistant.READ_MESSAGE"
        const val ACTION_REPLY = "com.chintu.assistant.REPLY_MESSAGE"
        private const val RETRY_MS = 600L

        // ERROR_CLIENT, ERROR_RECOGNIZER_BUSY and ERROR_SERVER_DISCONNECTED.
        private val DROPPED = listOf(5, 8, 11)
    }
}
