package com.chintu.assistant.assist

import android.Manifest
import android.app.assist.AssistStructure
import android.content.Intent
import android.text.method.ScrollingMovementMethod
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
import android.widget.LinearLayout
import android.widget.TextView
import com.chintu.assistant.R
import com.chintu.assistant.core.ChatLine
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.Language
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.Phrases
import com.chintu.assistant.core.ScreenAsk
import com.chintu.assistant.core.ScreenText
import com.chintu.assistant.data.Settings
import com.chintu.assistant.llm.LlmClient
import com.chintu.assistant.llm.LocalModel
import com.chintu.assistant.reply.PendingReplies
import com.chintu.assistant.core.Provider
import com.chintu.assistant.ui.ChintuView
import com.chintu.assistant.wake.WakeService
import com.chintu.assistant.ui.padForSystemBars
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import java.time.LocalDateTime
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/** The panel shown by the assistant gesture, the notification's Talk button and the app. */
class AssistActivity : AppCompatActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var recognizer: SpeechRecognizer? = null
    private lateinit var status: TextView
    private lateinit var input: EditText
    private lateinit var orb: ChintuView
    private lateinit var language: MaterialButton
    private var visible = false
    private var spoke = false
    private var retried = false
    private var offered: String? = null
    /** What was on screen when the assistant gesture opened this panel; dropped when the panel is left. */
    private var screen: AssistStructure? = null
    private var switchedOff = false
    private var fromAssistant = false
    private var readingScreen = false
    /** Counts requests, so a slow answer about the screen does not talk over a newer one. */
    private var turn = 0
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
        status.movementMethod = ScrollingMovementMethod()
        Settings(this).userName.let { show(if (it.isNotEmpty()) "Hi $it" else "What can I do?") }
        language = findViewById(R.id.language)
        language.setOnClickListener { chooseLanguage() }
        showLanguage()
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
        // So the first answer is not held up while the phone's speech engine starts.
        Speaker.warm(this)
        if (savedInstanceState == null) handle(intent)
    }

    /** The language on the button, written the way its speakers write it. */
    private fun showLanguage() {
        val spoken = Language.entries.firstOrNull { it.tag == Settings(this).speechLanguage } ?: Language.ENGLISH
        language.text = spoken.ownName
    }

    private fun chooseLanguage() {
        recognizer?.cancel()
        Speaker.stop()
        val choices = Language.entries
        val tag = Settings(this).speechLanguage
        MaterialAlertDialogBuilder(this)
            .setTitle("Which language are you speaking?")
            .setSingleChoiceItems(
                choices.map { it.ownName }.toTypedArray(),
                choices.indexOfFirst { it.tag == tag }.coerceAtLeast(0),
            ) { dialog, which ->
                Settings(this).talkIn(choices[which])
                showLanguage()
                dialog.dismiss()
                listen()
            }
            .show()
    }

    /** Puts one of Chintu's lines on screen, in your language when it has it. */
    private fun show(text: String) {
        status.text = Phrases.of(text, Settings(this).talkLanguage)?.shown ?: text
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        takeScreen(intent)
        when {
            intent.action == ACTION_SCREEN -> {
                visible = true
                intent.getStringExtra(ChintuVoiceService.QUESTION)?.let {
                    input.setText(it)
                    run(it)
                }
            }
            startsListening(intent) -> listen()
            else -> aboutMessage(intent)
        }
    }

    private fun takeScreen(intent: Intent) {
        fromAssistant = intent.getBooleanExtra(EXTRA_FROM_ASSISTANT, false)
        if (!fromAssistant) return
        switchedOff = intent.getBooleanExtra(EXTRA_SWITCHED_OFF, false)
        val given = ScreenReading.take()
        // Called up again over this very panel: keep the app's screen, not our own.
        if (given?.activityComponent?.packageName != packageName || screen == null) screen = given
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
        screen = null
        fromAssistant = false
        // Closing the panel also stops it reading your screen aloud.
        if (readingScreen && isFinishing) Speaker.stop()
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
        turn++
        retried = false
        startRecognizer()
        show("Listening…")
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
        turn++
        hideSuggestions()
        Messages(this).answer(text)?.let {
            say(it)
            return
        }
        Messages(this).addressed(text)?.let {
            say(it)
            return
        }
        var parsed = CommandParser.parse(text)
        // "tell me about black holes" is a question for the model, not about a person.
        val asked = parsed
        if (asked is Command.About && PeopleBook(this).find(asked.who) == null) parsed = Command.Unknown(text)
        // While a question is waiting, plain words are the answer to it.
        if (parsed is Command.Unknown) {
            CommandExecutor(this).nameAnswer(parsed.text)?.let {
                say(it)
                return
            }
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
        val language = Settings(this).talkLanguage ?: Language.detect(parsed.text)
        worker.execute {
            try {
                val command = LlmProtocol.parseCommand(
                    LlmClient(this).complete(
                        LlmProtocol.commandPrompt(LocalDateTime.now(), language),
                        parsed.text,
                        LlmProtocol.commandTokens(language),
                    ),
                )
                runOnUiThread { if (!isFinishing && !isDestroyed) finishCommand(command) }
            } catch (e: LlmException) {
                runOnUiThread { say(e.message!!, ChintuView.Mood.TROUBLE) }
            }
        }
    }

    private fun finishCommand(command: Command) {
        if (command is Command.Screen) return aboutScreen(command)
        val executor = CommandExecutor(this)
        val resolved = when (command) {
            Command.Greet -> executor.greet()
            is Command.SmallTalk -> executor.chat(command)
            else -> command
        }
        say(executor.execute(resolved), spoken = (resolved as? Command.Say)?.spoken)
        // "Talk to me in Kannada" changes what the microphone listens for.
        showLanguage()
    }

    private fun aboutScreen(command: Command.Screen) {
        val seen = screen ?: run {
            // The gesture hands the screen over. Any other way in, close this panel and ask Android for it.
            val problem = when {
                fromAssistant -> if (switchedOff) ScreenReading.SWITCHED_OFF else ScreenReading.NOTHING
                else -> ScreenReading.whyNot(this)
            }
            if (problem != null) say(problem, ChintuView.Mood.TROUBLE)
            else {
                finish()
                ScreenReading.lookAgain(command.said)
            }
            return
        }
        if (seen.activityComponent?.packageName == packageName) return say(ScreenReading.OWN_SCREEN, ChintuView.Mood.TROUBLE)
        val page = ScreenText.read(ScreenReading.nodes(seen))
        if (page.text.isEmpty()) {
            return say("${ScreenReading.NOTHING} ${page.notes()}".trim(), ChintuView.Mood.TROUBLE)
        }
        val readOut = "${page.text}\n${page.notes()}".trim()
        if (command.ask == ScreenAsk.READ) return showScreen(readOut)
        think()
        val provider = Settings(this).provider
        if (provider != Provider.LOCAL) status.text = "Sending the screen's text to ${provider.label}…"
        val asked = turn
        val prompt = ScreenText.prompt(Settings(this).talkLanguage)
        worker.execute {
            var mood = ChintuView.Mood.READY
            val answer = try {
                ScreenText.cleanAnswer(
                    LlmClient(this).complete(
                        prompt, ScreenText.request(command.ask, command.said, page), ScreenText.TOKENS,
                    ),
                )
            } catch (e: LlmException) {
                mood = ChintuView.Mood.TROUBLE
                // "What's on my screen" can still be answered without a model: by reading it.
                if (command.ask == ScreenAsk.DESCRIBE) "${e.message} Here it is.\n$readOut".take(ScreenText.MAX_CHARS)
                else "${e.message} Say \"read the screen\" to hear it."
            }
            runOnUiThread { if (turn == asked && visible && !isDestroyed) showScreen(answer, mood) }
        }
    }

    /**
     * Words taken from the screen. Unlike [say], they never switch the microphone on, whatever they end with.
     */
    private fun showScreen(text: String, mood: ChintuView.Mood = ChintuView.Mood.READY) {
        readingScreen = true
        findViewById<View>(R.id.pick).visibility = View.GONE
        orb.mood = mood
        sizeOrb(ORB_SMALL)
        status.text = text
        status.scrollTo(0, 0)
        Speaker.speak(this, text)
    }

    private fun think() {
        show("Thinking…")
        orb.mood = ChintuView.Mood.THINKING
    }

    private fun trouble(text: String) {
        orb.mood = ChintuView.Mood.TROUBLE
        show(text)
    }

    private fun say(text: String, mood: ChintuView.Mood = ChintuView.Mood.READY, spoken: String? = null) {
        readingScreen = false
        orb.mood = mood
        // A line that already has its own writing is in your language; otherwise look it up.
        val line = if (spoken == null) Phrases.of(text, Settings(this).talkLanguage) else null
        status.text = line?.shown ?: text
        status.scrollTo(0, 0)
        val asking = Contacts.pending() != null
        findViewById<View>(R.id.pick).visibility = if (asking) View.VISIBLE else View.GONE
        Messages.takeShown()?.let(::suggest)
        // Spoken to, and Chintu asked something back: listen for the answer once the question has been said.
        val replying = Messages.takeListen()
        val question = asking || replying || text.trimEnd().endsWith("?")
        val next = if (question && spoke) ({ if (visible) listen() }) else null
        if (text.isNotEmpty()) Speaker.speak(this, line?.shown ?: text, native = line?.spoken ?: spoken, done = next)
    }

    /** Replies under the read-out message. Tapping one sends it. */
    private fun suggest(conversation: String) {
        val message = PendingReplies.get(conversation) ?: return
        val ready = (listOfNotNull(message.draft) + listOf("Okay", "I'll call you back")).distinct().take(2)
        offered = conversation
        findViewById<LinearLayout>(R.id.suggestions).removeAllViews()
        addButtons(conversation, ready)
        val settings = Settings(this)
        // A hosted model means the message leaves the phone, so that needs the switch.
        if (settings.provider != Provider.LOCAL && !settings.suggestReplies) return
        val language = PeopleBook(this).replyLanguage(message.contact.name, message.text)
        // Its own thread: a slow model must not hold up your next command.
        thread {
            val ideas = try {
                LlmProtocol.suggestions(
                    LlmClient(this).complete(
                        LlmProtocol.suggestPrompt(language),
                        LlmProtocol.transcript(message.lines.map { ChatLine(false, it.text) }),
                        LlmProtocol.REPLY_TOKENS,
                    ),
                )
            } catch (e: LlmException) {
                settings.log("No replies suggested: ${e.message}")
                return@thread
            }
            runOnUiThread {
                val still = PendingReplies.get(conversation)?.signature == message.signature
                if (still && offered == conversation && !isDestroyed) addButtons(conversation, ideas - ready.toSet())
            }
        }
    }

    /**
     * New buttons go above the ones already there. The sheet grows upwards, so nothing you are about to tap
     * moves or changes.
     */
    private fun addButtons(conversation: String, replies: List<String>) {
        val list = findViewById<LinearLayout>(R.id.suggestions)
        list.visibility = View.VISIBLE
        // Make room for the buttons.
        sizeOrb(ORB_SMALL)
        replies.forEachIndexed { index, reply ->
            val button = layoutInflater.inflate(R.layout.item_suggestion, list, false) as MaterialButton
            button.text = reply
            button.setOnClickListener {
                recognizer?.cancel()
                Speaker.stop()
                hideSuggestions()
                spoke = false
                say(Messages(this).send(conversation, reply))
            }
            list.addView(button, index)
        }
    }

    private fun hideSuggestions() {
        offered = null
        findViewById<View>(R.id.suggestions).visibility = View.GONE
        sizeOrb(ORB_FULL)
    }

    private fun sizeOrb(dp: Int) {
        orb.layoutParams = orb.layoutParams.apply { height = (dp * resources.displayMetrics.density).toInt() }
    }

    companion object {
        private const val ORB_SMALL = 110
        private const val ORB_FULL = 220
        const val ACTION_LISTEN = "com.chintu.assistant.LISTEN"
        const val ACTION_READ = "com.chintu.assistant.READ_MESSAGE"
        const val ACTION_REPLY = "com.chintu.assistant.REPLY_MESSAGE"
        const val ACTION_SCREEN = "com.chintu.assistant.ABOUT_SCREEN"
        const val EXTRA_FROM_ASSISTANT = "from_assistant"
        const val EXTRA_SWITCHED_OFF = "screen_switched_off"
        private const val RETRY_MS = 600L

        // ERROR_CLIENT, ERROR_RECOGNIZER_BUSY and ERROR_SERVER_DISCONNECTED.
        private val DROPPED = listOf(5, 8, 11)
    }
}
