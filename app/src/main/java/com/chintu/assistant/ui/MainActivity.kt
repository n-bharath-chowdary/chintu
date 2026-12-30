package com.chintu.assistant.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings as SystemSettings
import android.view.LayoutInflater
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.chintu.assistant.phone.Need
import com.chintu.assistant.reply.Notifier
import com.chintu.assistant.R
import com.chintu.assistant.assist.AssistActivity
import com.chintu.assistant.assist.ScreenReading
import com.chintu.assistant.wake.WakeService
import kotlin.math.roundToInt
import com.google.android.material.slider.Slider
import com.chintu.assistant.assist.Speaker
import com.chintu.assistant.core.Language
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.LocalModelSpec
import com.chintu.assistant.core.Provider
import com.chintu.assistant.data.SecretStore
import com.chintu.assistant.data.Settings
import com.chintu.assistant.llm.LlmClient
import com.chintu.assistant.llm.ModelState
import com.chintu.assistant.llm.ModelStore
import com.chintu.assistant.mail.MailActivity
import com.chintu.assistant.reply.ReplyListenerService
import com.chintu.assistant.service.KeepAliveService
import com.chintu.assistant.update.Updater
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.util.concurrent.Executors

/** Home (Chintu and its model), Replies and Setup, behind the bottom bar. */
class MainActivity : AppCompatActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val settings by lazy { Settings(this) }
    private val secrets by lazy { SecretStore(this) }
    private val model by lazy { ModelStore(this) }
    private val ticker = Handler(Looper.getMainLooper())
    private val tick = Runnable { showModel() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)
        padForSystemBars(R.id.root)

        click(R.id.orb) { startActivity(Intent(this, AssistActivity::class.java)) }
        click(R.id.mail) { startActivity(Intent(this, MailActivity::class.java)) }
        click(R.id.abilities) { startActivity(Intent(this, AbilitiesActivity::class.java)) }
        click(R.id.people) { startActivity(Intent(this, PeopleActivity::class.java)) }
        click(R.id.lock_screen) {
            Notifier.createChannels(this)
            startActivity(
                Intent(SystemSettings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(SystemSettings.EXTRA_APP_PACKAGE, packageName)
                    .putExtra(SystemSettings.EXTRA_CHANNEL_ID, Notifier.CHANNEL_MESSAGES),
            )
        }
        setUpNavigation(savedInstanceState?.getInt(TAB) ?: R.id.nav_home)
        setUpModel()
        setUpReplies()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(TAB, find<BottomNavigationView>(R.id.nav).selectedItemId)
    }

    override fun onResume() {
        super.onResume()
        KeepAliveService.sync(this)
        connectWaited = false
        if (!ReplyListenerService.connected) {
            ReplyListenerService.reconnect(this)
            ticker.postDelayed(connectCheck, 5_000)
        }
        refresh()
        Updater.check(this)
    }

    override fun onPause() {
        ticker.removeCallbacks(tick)
        ticker.removeCallbacks(connectCheck)
        super.onPause()
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // An empty or refused result: Android no longer shows the dialog, so open App info instead.
        if (grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) openAppInfo()
        else {
            KeepAliveService.sync(this)
            refresh()
        }
    }

    private fun <T : View> find(id: Int): T = findViewById(id)

    private fun text(id: Int, value: String) {
        find<TextView>(id).text = value
    }

    private fun click(id: Int, action: () -> Unit) = find<View>(id).setOnClickListener { action() }

    private fun setUpNavigation(selected: Int) {
        val pages = mapOf(R.id.nav_home to R.id.page_home, R.id.nav_replies to R.id.page_replies, R.id.nav_setup to R.id.page_setup)
        fun show(tab: Int, animate: Boolean) {
            for ((item, page) in pages) find<View>(page).visibility = if (item == tab) View.VISIBLE else View.GONE
            if (animate) find<View>(pages.getValue(tab)).startAnimation(AnimationUtils.loadAnimation(this, R.anim.rise_in))
        }
        val nav = find<BottomNavigationView>(R.id.nav)
        nav.selectedItemId = selected
        show(selected, false)
        nav.setOnItemSelectedListener {
            show(it.itemId, true)
            true
        }
    }

    private fun setUpModel() {
        val group = find<MaterialButtonToggleGroup>(R.id.provider)
        val buttons = mapOf(
            Provider.LOCAL to R.id.provider_local, Provider.GROQ to R.id.provider_groq, Provider.GEMINI to R.id.provider_gemini,
        )
        group.check(buttons.getValue(settings.provider))
        group.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            settings.provider = buttons.entries.first { it.value == id }.key
            // Each kind of model has its own answer to this.
            find<MaterialSwitch>(R.id.draft_switch).isChecked = settings.suggestReplies
            showSteps()
            showReplyHealth()
            text(R.id.test_result, "")
            showProvider()
            showModel()
        }
        click(R.id.save_key) {
            val provider = settings.provider
            settings.setModel(provider, find<EditText>(R.id.model).text.toString())
            val key = find<EditText>(R.id.api_key)
            val typed = key.text.toString().trim()
            if (typed.isNotEmpty()) secrets.put(provider.name, typed)
            key.setText("")
            showProvider()
            showModel()
            toast("Saved")
        }
        click(R.id.test_key) {
            text(R.id.test_result, "Testing…")
            worker.execute {
                val message = try {
                    "Works. The model said: " + LlmClient(this).ask(settings.provider, "Reply with one short greeting.", "Hello", LlmProtocol.REPLY_TOKENS).take(100)
                } catch (e: LlmException) {
                    e.message!!
                }
                runOnUiThread { text(R.id.test_result, message) }
            }
        }
        click(R.id.delete_model) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Delete the model?")
                .setMessage("This frees 2.5 GB. Chintu can't write replies on the phone until you download it again.")
                .setPositiveButton("Delete") { _, _ ->
                    model.delete()
                    refresh()
                }
                .setNegativeButton("Keep", null)
                .show()
        }
    }

    private fun showProvider() {
        val provider = settings.provider
        val cloud = provider != Provider.LOCAL
        find<View>(R.id.cloud_fields).visibility = if (cloud) View.VISIBLE else View.GONE
        find<View>(R.id.delete_model).visibility = if (!cloud && model.isReady) View.VISIBLE else View.GONE
        if (cloud) {
            find<EditText>(R.id.model).setText(settings.model(provider))
            find<EditText>(R.id.api_key).hint = if (secrets.has(provider.name)) "Saved. Type to replace" else ""
        }
        text(
            R.id.sent_note,
            "Chintu never sends a message by itself. Say \u201cread it\u201d or \u201creply\u201d, or tap the notification; " +
                "it reads your words back and waits for \u201csend\u201d. With this on, a reply is written as soon as a " +
                "message arrives, with Chintu closed. " +
                (if (cloud) "${provider.label} (or a backup model) is sent" else "The on-phone model reads") +
                " the messages you haven't answered and the last few of that chat.",
        )
        // What happens when the chosen one can't answer, so it is said where the choice is made.
        val backups = LlmProtocol.fallbackOrder(provider, { secrets.has(it.name) }, model.isReady).drop(1)
        val backup = if (backups.isEmpty()) "" else " If it can't answer or is slow, Chintu also asks " +
            backups.joinToString(", then ") {
                when (it) {
                    Provider.LOCAL -> "the model on this phone"
                    Provider.GEMINI -> "Gemini (Google may use free-tier text)"
                    Provider.GROQ -> "Groq"
                }
            } + "."
        text(
            R.id.privacy,
            when (provider) {
                Provider.LOCAL -> "${LocalModelSpec.NAME} runs on this phone. Your messages and mail text are not sent anywhere to be answered."
                Provider.GROQ -> "Text is sent to Groq, which says it does not keep it by default (up to 30 days for abuse or fault checks)."
                Provider.GEMINI -> "Text is sent to Google. On Gemini's free tier Google may use it, and people may review it."
            } + backup,
        )
    }

    /** The home screen's card, orb and headline all follow the same state. */
    private fun showModel() {
        ticker.removeCallbacks(tick)
        val card = find<View>(R.id.model_card)
        val bar = find<LinearProgressIndicator>(R.id.model_progress)
        val action = find<MaterialButton>(R.id.model_action)
        val orb = find<ChintuView>(R.id.orb)
        val provider = settings.provider

        fun headline(mood: ChintuView.Mood, title: String, sub: String) {
            orb.mood = mood
            text(R.id.headline, title)
            text(R.id.subline, sub)
        }

        fun card(title: String, detail: String, button: String?, onClick: () -> Unit = {}) {
            card.visibility = View.VISIBLE
            bar.visibility = View.GONE
            text(R.id.model_title, title)
            text(R.id.model_detail, detail)
            action.visibility = if (button == null) View.GONE else View.VISIBLE
            action.text = button
            action.setOnClickListener { onClick() }
        }

        if (provider != Provider.LOCAL) {
            card.visibility = View.GONE
            if (secrets.has(provider.name)) headline(ChintuView.Mood.READY, "Tap me and speak", "Answers come from ${provider.label}.")
            else headline(ChintuView.Mood.NEEDS_YOU, "I need an API key", "Add your ${provider.label} key in Setup.")
            return
        }

        val lowMemory = if (model.lowMemoryPhone) " This phone has little memory, so it may not run well." else ""
        when (val state = model.state()) {
            ModelState.Ready -> {
                card.visibility = View.GONE
                headline(ChintuView.Mood.READY, "Tap me and speak", "I think on this phone. Nothing is sent to a model online.")
                if (find<View>(R.id.delete_model).visibility != View.VISIBLE) showProvider()
            }
            ModelState.Missing -> {
                headline(ChintuView.Mood.NEEDS_YOU, "I need my brain first", "Simple commands already work.")
                card("Download the model", "${LocalModelSpec.NAME}, 2.5 GB, once. After that your text stays on the phone.$lowMemory", "Download") {
                    askNetwork()
                }
            }
            is ModelState.Downloading -> {
                headline(ChintuView.Mood.THINKING, "Downloading", "You can close the app. It carries on.")
                val done = state.done / 1_000_000
                card(state.waiting ?: "Downloading the model", "$done of ${LocalModelSpec.BYTES / 1_000_000} MB", "Cancel") {
                    model.cancel()
                    showModel()
                }
                bar.visibility = View.VISIBLE
                bar.setProgressCompat((state.done * 1000 / LocalModelSpec.BYTES).toInt(), true)
                ticker.postDelayed(tick, 1000)
            }
            ModelState.Checking -> {
                headline(ChintuView.Mood.THINKING, "Almost there", "Checking the download is complete.")
                card("Checking the file", "This takes under a minute.", null)
                ticker.postDelayed(tick, 1000)
            }
            is ModelState.Failed -> {
                headline(ChintuView.Mood.TROUBLE, "The model didn't arrive", state.reason)
                card("Try the download again", state.reason, "Download") { askNetwork() }
            }
        }
    }

    /** Why replies may not be waiting on your message alerts, and the one tap that fixes it. */
    private fun showReplyHealth() {
        val notifications = getSystemService(NotificationManager::class.java)
        val card = find<View>(R.id.reply_card)
        fun card(title: String, detail: String, button: String, dismiss: Pair<String, () -> Unit>? = null, fix: () -> Unit) {
            card.visibility = View.VISIBLE
            text(R.id.reply_title, title)
            text(R.id.reply_detail, detail)
            find<MaterialButton>(R.id.reply_action).apply {
                text = button
                setOnClickListener { fix() }
            }
            find<MaterialButton>(R.id.reply_dismiss).apply {
                visibility = if (dismiss == null) View.GONE else View.VISIBLE
                text = dismiss?.first
                setOnClickListener { dismiss?.second?.invoke() }
            }
        }
        val access = notifications.isNotificationListenerAccessGranted(ComponentName(this, ReplyListenerService::class.java))
        val channelOff = notifications.getNotificationChannel(Notifier.CHANNEL_MESSAGES)?.importance == NotificationManager.IMPORTANCE_NONE
        val unrestricted = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        val trouble = settings.replyTrouble
        when {
            // Not set up yet: Setup walks through that.
            !access -> card.visibility = View.GONE
            !notifications.areNotificationsEnabled() || channelOff -> card(
                "Message alerts are off", "Chintu can't show messages or replies until its notifications are allowed.", "Allow notifications",
            ) {
                openFirst(Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SystemSettings.EXTRA_APP_PACKAGE, packageName))
            }
            !ReplyListenerService.connected && connectWaited -> card(
                "Chintu isn't getting your messages",
                "Notification access is on, but the phone has not connected it. Switch Chintu off and on again there. " +
                    "To stop this coming back, allow unrestricted battery and autostart in Setup.",
                "Open notification access",
            ) { openFirst(Intent(SystemSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            settings.hostedReplyUndecided -> card(
                "Want replies waiting on your alerts?",
                "When a message arrives, the ones you haven't answered and the last few of that chat are sent to " +
                    "${LlmClient(this).hostedNames()}, which writes a reply. It goes out only when you tap or say send.",
                "Write replies with ${settings.provider.label}",
                "No thanks" to { chooseReplies(false) },
            ) { chooseReplies(true) }
            settings.suggestReplies && trouble.isNotEmpty() -> card(
                "The last reply couldn't be written", trouble.replaceFirstChar { it.uppercase() },
                if (unrestricted) "Open Setup" else "Allow unrestricted battery",
                "Dismiss" to {
                    settings.replyTrouble = ""
                    showReplyHealth()
                },
            ) { if (unrestricted) find<BottomNavigationView>(R.id.nav).selectedItemId = R.id.nav_setup else requestBattery() }
            else -> card.visibility = View.GONE
        }
    }

    private fun chooseReplies(on: Boolean) {
        settings.suggestReplies = on
        find<MaterialSwitch>(R.id.draft_switch).isChecked = on
        showSteps()
        showReplyHealth()
    }

    /** Android connects the listener a moment after the app starts, so it is given time before saying it isn't. */
    private val connectCheck = Runnable {
        connectWaited = true
        showReplyHealth()
    }
    private var connectWaited = false

    private fun askNetwork() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Download 2.5 GB")
            .setMessage("Wi-Fi is the safe choice. Mobile data may use up your daily plan.")
            .setPositiveButton("Wi-Fi only") { _, _ -> startDownload(false) }
            .setNeutralButton("Use mobile data too") { _, _ -> startDownload(true) }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun startDownload(mobileData: Boolean) {
        model.download(mobileData)
        showModel()
    }

    private fun setUpReplies() {
        fun switch(id: Int, on: Boolean, changed: (Boolean) -> Unit) = find<MaterialSwitch>(id).apply {
            isChecked = on
            setOnCheckedChangeListener { _, value -> changed(value) }
        }
        // Only your own tap counts: it also changes by itself when you choose another kind of model.
        find<MaterialSwitch>(R.id.draft_switch).apply {
            isChecked = settings.suggestReplies
            setOnClickListener { chooseReplies(isChecked) }
        }
        click(R.id.music_app) { chooseMusicApp() }
        setUpVoice()
        find<MaterialSwitch>(R.id.wake_switch).apply {
            isChecked = settings.wakeWord
            setOnCheckedChangeListener { _, on ->
                settings.wakeWord = on
                if (on && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    askPermission(Manifest.permission.RECORD_AUDIO)
                }
                WakeService.sync(this@MainActivity)
                showSteps()
            }
        }
        switch(R.id.run_switch, settings.keepRunning) {
            settings.keepRunning = it
            KeepAliveService.sync(this)
        }
    }

    private fun setUpVoice() {
        val languages = listOf(
            "en-IN" to "English (India)", "en-US" to "English (US)", "en-GB" to "English (UK)",
        ) + Language.entries.filter { it != Language.ENGLISH }.map { it.tag to it.label }
        fun showLanguage() = text(
            R.id.speech_language,
            "I speak: " + (languages.firstOrNull { it.first == settings.speechLanguage }?.second ?: settings.speechLanguage),
        )
        showLanguage()
        val replies = listOf<Language?>(null) + Language.entries
        fun named(language: Language?) = language?.label ?: "the message's language"
        fun showReplies() = text(R.id.reply_language, "Chintu replies in: " + named(settings.replyLanguage))
        showReplies()
        click(R.id.reply_language) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Reply in which language?")
                .setSingleChoiceItems(
                    replies.map { it?.label ?: "Match the message" }.toTypedArray(),
                    replies.indexOf(settings.replyLanguage),
                ) { dialog, which ->
                    settings.replyLanguage = replies[which]
                    showReplies()
                    dialog.dismiss()
                }
                .show()
        }
        click(R.id.speech_language) {
            MaterialAlertDialogBuilder(this)
                .setTitle("What do you speak?")
                .setSingleChoiceItems(
                    languages.map { it.second }.toTypedArray(),
                    languages.indexOfFirst { it.first == settings.speechLanguage },
                ) { dialog, which ->
                    val tag = languages[which].first
                    Language.entries.firstOrNull { it.tag == tag && it != Language.ENGLISH }?.let(settings::talkIn)
                        ?: run { settings.talkIn(Language.ENGLISH); settings.speechLanguage = tag }
                    showLanguage()
                    showReplies()
                    dialog.dismiss()
                }
                .show()
        }
        click(R.id.voice_pick) {
            Speaker.voices(this) { voices ->
                if (isFinishing || isDestroyed) return@voices
                if (voices.isEmpty()) {
                    toast("No voices yet. Check Settings > Text-to-speech output.")
                    return@voices
                }
                val seen = mutableMapOf<String, Int>()
                val names = listOf("Phone default") + voices.map {
                    val language = it.locale.displayName
                    val number = (seen[language] ?: 0) + 1
                    seen[language] = number
                    "$language, voice $number" + if (it.isNetworkConnectionRequired) " (online)" else ""
                }
                MaterialAlertDialogBuilder(this)
                    .setTitle("Chintu's voice")
                    .setSingleChoiceItems(
                        names.toTypedArray(),
                        voices.indexOfFirst { it.name == settings.voice } + 1,
                    ) { _, which ->
                        settings.voice = if (which == 0) "" else voices[which - 1].name
                        sample()
                    }
                    .setPositiveButton("Done", null)
                    .show()
            }
        }
        find<Slider>(R.id.voice_speed).apply {
            value = (settings.voiceSpeed * 10).roundToInt() / 10f
            addOnChangeListener { _, v, _ -> settings.voiceSpeed = v }
        }
        find<Slider>(R.id.voice_pitch).apply {
            value = (settings.voicePitch * 10).roundToInt() / 10f
            addOnChangeListener { _, v, _ -> settings.voicePitch = v }
        }
        click(R.id.voice_test) { sample() }
        click(R.id.feedback) { feedback() }
    }

    private fun sample() = Speaker.speak(this, "Hi, I'm Chintu. Shall I play your music?")

    /** Opens a new issue in your browser; nothing is sent until you press submit there. */
    private fun feedback() {
        val about = "\n\n---\nChintu ${packageManager.getPackageInfo(packageName, 0).versionName}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}"
        val page = Uri.parse("https://github.com/n-bharath-chowdary/chintu/issues/new")
            .buildUpon().appendQueryParameter("title", "Feedback: ").appendQueryParameter("body", about).build()
        try {
            startActivity(Intent(Intent.ACTION_VIEW, page))
        } catch (e: ActivityNotFoundException) {
            toast("No browser to open the feedback page.")
        }
    }

    private fun chooseMusicApp() {
        val apps = packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(packageManager).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
        val names = listOf("Let Android choose") + apps.map { it.first }
        val packages = listOf("") + apps.map { it.second }
        MaterialAlertDialogBuilder(this)
            .setTitle("Music app")
            .setSingleChoiceItems(names.toTypedArray(), packages.indexOf(settings.musicApp).coerceAtLeast(0)) { dialog, which ->
                settings.musicApp = packages[which]
                showMusicApp()
                dialog.dismiss()
            }
            .show()
    }

    private fun showMusicApp() {
        val chosen = settings.musicApp
        val label = chosen.takeIf { it.isNotEmpty() }?.let {
            runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(it, 0)).toString() }.getOrNull()
        }
        text(R.id.music_app, label?.let { "Music app: $it" } ?: "Choose music app")
    }

    private fun refresh() {
        showReplyHealth()
        showProvider()
        showModel()
        showSteps()
        showMusicApp()
        // Here, on screen, Android allows the microphone to start.
        WakeService.sync(this)
        text(R.id.log, settings.logText.ifEmpty { "Nothing yet." })
    }

    /** [done] is null for a step Android gives no way to check. */
    private class Step(val title: String, val hint: String, val done: Boolean?, val button: String, val action: () -> Unit)

    private fun steps(): List<Step> {
        val notifications = getSystemService(NotificationManager::class.java)
        fun has(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        return listOf(
            Step("Show notifications", "So messages can show on screen.", notifications.areNotificationsEnabled(), "Allow notifications") {
                askPermission(Manifest.permission.POST_NOTIFICATIONS)
            },
            Step(
                "Read and reply to messages",
                "Android blocks this for downloaded apps at first. If it is greyed out: open App info, tap ⋮, then " +
                    "\"Allow restricted settings\", and come back.",
                notifications.isNotificationListenerAccessGranted(ComponentName(this, ReplyListenerService::class.java)),
                "Open notification access",
            ) { openFirst(Intent(SystemSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            Step(
                "Replies ready before you open Chintu",
                "A reply is written when a message arrives and waits on the alert for your tap. " +
                    if (settings.provider == Provider.LOCAL) "It is written on this phone."
                    else "For this, ${settings.provider.label} (or a backup model) is sent the messages you haven't " +
                        "answered and the last few of that chat.",
                settings.suggestReplies, "Turn on",
            ) { chooseReplies(true) },
            Step("Microphone", "Listens only after you tap.", has(Manifest.permission.RECORD_AUDIO), "Allow microphone") {
                askPermission(Manifest.permission.RECORD_AUDIO)
            },
            Step(
                "Unrestricted battery", "So the phone does not stop Chintu.",
                getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName), "Allow",
            ) { requestBattery() },
            Step(
                "Autostart on Infinix",
                "Android can't check this. In Phone Master → Toolbox → Auto-start management switch Chintu on, and " +
                    "lock Chintu's card in Recents. Names differ between XOS versions.",
                null, "Open App info",
            ) { openAppInfo() },
            assistantStep(),
            Step("Dialing (optional)", "So \"call mom\" dials by itself.", has(Manifest.permission.CALL_PHONE), "Allow calls") {
                askPermission(Manifest.permission.CALL_PHONE)
            },
            Step("Contacts (optional)", "To call or open a chat by name.", has(Manifest.permission.READ_CONTACTS), "Allow contacts") {
                askPermission(Manifest.permission.READ_CONTACTS)
            },
            Step(
                "Open on \"Hey Chintu\"", "Lets Chintu show itself over other apps when it hears you.",
                SystemSettings.canDrawOverlays(this), "Allow display over apps",
            ) {
                openFirst(Intent(SystemSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), Intent(SystemSettings.ACTION_MANAGE_OVERLAY_PERMISSION))
            },
            Step(
                "Calendar (optional)", "To read your day aloud, and to add an event when you ask.",
                Need.calendar(this) == null, "Allow calendar",
            ) { requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR), 1) },
            Step(
                "Brightness and rotation (optional)",
                "Lets \"it's too bright\" and \"turn off auto rotate\" work. Android calls it modifying system settings; those two are all Chintu changes.",
                Need.modify(this) == null, "Allow",
            ) { openFirst(Intent(SystemSettings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")), Intent(SystemSettings.ACTION_MANAGE_WRITE_SETTINGS)) },
            Step(
                "Nearby devices (optional)", "So \"Bluetooth off\" brings up one question to tap. Chintu never scans or connects.",
                Need.bluetooth(this) == null, "Allow",
            ) { requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1) },
            Step(
                "Silent and Do not disturb (optional)", "Lets you switch them by voice. Android may already allow it with notification access.",
                Need.quiet(this) == null, "Allow",
            ) { openFirst(Intent(SystemSettings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
        )
    }

    private fun assistantStep(): Step {
        val held = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)
        // Android switches screen reading on when the assistant is chosen, not when Chintu is updated.
        val stale = held && ScreenReading.supported && !ScreenReading.isOn(this)
        val screen = when {
            !ScreenReading.supported -> " Reading your screen needs Android 12 or newer."
            stale -> " Screen reading is not on yet: choose another app there, then Chintu again."
            else -> " Then call me up over any app and say \"read the screen\" or \"summarise this\". Keep " +
                "\"Use text from screen\" on. It also lets me switch airplane mode and battery saver by voice."
        }
        return Step(
            "Assistant gesture (optional)", "Pick Chintu under \"Digital assistant app\". It replaces Folax or Google.$screen",
            held && !stale, "Choose assistant app",
        ) { openFirst(Intent(SystemSettings.ACTION_VOICE_INPUT_SETTINGS), Intent(SystemSettings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
    }

    private fun showSteps() {
        val list = find<LinearLayout>(R.id.steps)
        list.removeAllViews()
        val steps = steps()
        val left = steps.count { it.done == false }
        text(R.id.setup_progress, if (left == 0) "Everything Android can check is on." else "$left still off.")
        text(R.id.version, "Version ${packageManager.getPackageInfo(packageName, 0).versionName}")
        // What still needs doing comes first.
        for (step in steps.sortedBy { if (it.done == false) 0 else if (it.done == null) 1 else 2 }) {
            val card = LayoutInflater.from(this).inflate(R.layout.item_step, list, false)
            card.findViewById<TextView>(R.id.step_title).text = step.title
            card.findViewById<TextView>(R.id.step_hint).text = step.hint
            card.findViewById<ImageView>(R.id.step_dot).setImageResource(
                when (step.done) {
                    true -> R.drawable.dot_done
                    false -> R.drawable.dot_todo
                    null -> R.drawable.dot_manual
                },
            )
            card.findViewById<MaterialButton>(R.id.step_action).apply {
                text = step.button
                visibility = if (step.done == true) View.GONE else View.VISIBLE
                setOnClickListener { step.action() }
            }
            list.addView(card)
        }
    }

    private fun askPermission(permission: String) {
        // POST_NOTIFICATIONS only exists from Android 13; below that it is switched in App info.
        if (permission == Manifest.permission.POST_NOTIFICATIONS && Build.VERSION.SDK_INT < 33) openAppInfo()
        else requestPermissions(arrayOf(permission), 1)
    }

    private fun openAppInfo() =
        openFirst(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

    @SuppressLint("BatteryLife") // A personal sideloaded assistant that must stay alive.
    private fun requestBattery() = openFirst(
        Intent(SystemSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", packageName, null)),
        Intent(SystemSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )

    /** Phone makers remove some settings screens, so try each and say so if none opens. */
    private fun openFirst(vararg intents: Intent) {
        for (intent in intents) {
            try {
                startActivity(intent)
                return
            } catch (e: ActivityNotFoundException) {
                settings.log("This phone has no screen for ${intent.action}.")
            }
        }
        toast("Couldn't open that screen. Find it by searching in Android Settings.")
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private companion object {
        const val TAB = "tab"
    }
}
