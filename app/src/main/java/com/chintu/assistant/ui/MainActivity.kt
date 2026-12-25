package com.chintu.assistant.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings as SystemSettings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.chintu.assistant.R
import com.chintu.assistant.assist.AssistActivity
import com.chintu.assistant.core.Channel
import com.chintu.assistant.core.Contact
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.calls.CallsActivity
import com.chintu.assistant.mail.MailActivity
import com.chintu.assistant.core.Provider
import com.chintu.assistant.data.SecretStore
import com.chintu.assistant.data.Settings
import com.chintu.assistant.llm.LlmClient
import com.chintu.assistant.reply.ReplyListenerService
import com.chintu.assistant.service.KeepAliveService
import java.util.concurrent.Executors

@SuppressLint("UseSwitchCompatOrMaterialCode")
class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val settings by lazy { Settings(this) }
    private val secrets by lazy { SecretStore(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        padForSystemBars(R.id.root)

        bind(R.id.talk) { startActivity(Intent(this, AssistActivity::class.java)) }
        bind(R.id.mail) { startActivity(Intent(this, MailActivity::class.java)) }
        bind(R.id.calls) { startActivity(Intent(this, CallsActivity::class.java)) }
        bind(R.id.allow_calendar) { askPermission(Manifest.permission.READ_CALENDAR) }
        bind(R.id.allow_notifications) { askPermission(Manifest.permission.POST_NOTIFICATIONS) }
        bind(R.id.allow_restricted) { openAppInfo() }
        bind(R.id.allow_listener) { openFirst(Intent(SystemSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        bind(R.id.allow_mic) { askPermission(Manifest.permission.RECORD_AUDIO) }
        bind(R.id.allow_battery) { requestBattery() }
        bind(R.id.allow_autostart) { openAppInfo() }
        bind(R.id.allow_assistant) {
            openFirst(Intent(SystemSettings.ACTION_VOICE_INPUT_SETTINGS), Intent(SystemSettings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        }
        setUpModel()
        setUpReplies()
    }

    override fun onResume() {
        super.onResume()
        KeepAliveService.sync(this)
        refresh()
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        // An empty or refused result: Android no longer shows the dialog, so open App info instead.
        if (results.firstOrNull() != PackageManager.PERMISSION_GRANTED) openAppInfo()
        else {
            KeepAliveService.sync(this)
            refresh()
        }
    }

    private fun bind(id: Int, action: () -> Unit) = findViewById<Button>(id).setOnClickListener { action() }

    private fun setUpModel() {
        val spinner = findViewById<Spinner>(R.id.provider)
        val model = findViewById<EditText>(R.id.model)
        val key = findViewById<EditText>(R.id.api_key)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, Provider.entries.map { it.label })
        spinner.setSelection(settings.provider.ordinal)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val provider = Provider.entries[position]
                settings.provider = provider
                model.setText(settings.model(provider))
                showKeyState()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        bind(R.id.save_key) {
            val provider = settings.provider
            settings.setModel(provider, model.text.toString())
            val typed = key.text.toString().trim()
            if (typed.isNotEmpty()) secrets.put(provider.name, typed)
            key.setText("")
            showKeyState()
            toast("Saved")
        }
        bind(R.id.test_key) {
            val result = findViewById<TextView>(R.id.test_result)
            result.text = "Testing…"
            worker.execute {
                val message = try {
                    "Works. The model said: " + LlmClient(this).complete("Reply with one short greeting.", "Hello", LlmProtocol.REPLY_TOKENS).take(100)
                } catch (e: LlmException) {
                    e.message!!
                }
                runOnUiThread { result.text = message }
            }
        }
    }

    private fun showKeyState() {
        findViewById<EditText>(R.id.api_key).hint =
            if (secrets.has(settings.provider.name)) "Key saved (type to replace)" else "Paste ${settings.provider.label} API key"
        findViewById<TextView>(R.id.privacy).text = when (settings.provider) {
            Provider.GROQ -> "Groq says it does not keep request data by default (up to 30 days for abuse or fault checks)."
            Provider.GEMINI -> "Warning: on Gemini's free tier Google may use what is sent, and people may review it."
        }
    }

    private fun setUpReplies() {
        findViewById<Switch>(R.id.draft_switch).apply {
            isChecked = settings.draftEnabled
            setOnCheckedChangeListener { _, on -> settings.draftEnabled = on }
        }
        findViewById<Switch>(R.id.auto_switch).apply {
            isChecked = settings.autoEnabled
            setOnCheckedChangeListener { _, on -> settings.autoEnabled = on }
        }
        findViewById<Switch>(R.id.run_switch).apply {
            isChecked = settings.keepRunning
            setOnCheckedChangeListener { _, on ->
                settings.keepRunning = on
                KeepAliveService.sync(this@MainActivity)
            }
        }
        val channel = findViewById<Spinner>(R.id.contact_channel)
        channel.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, Channel.entries.map { it.label })
        bind(R.id.add_contact) {
            val name = findViewById<EditText>(R.id.contact_name)
            val typed = name.text.toString().trim()
            if (typed.isNotEmpty()) {
                settings.allowed = settings.allowed + Contact(Channel.entries[channel.selectedItemPosition], typed)
                name.setText("")
                showContacts()
            }
        }
        bind(R.id.refresh) { refresh() }
    }

    private fun showContacts() {
        val list = findViewById<LinearLayout>(R.id.contacts)
        list.removeAllViews()
        val allowed = settings.allowed
        for (contact in (allowed.sortedBy { it.name.lowercase() } + settings.recentSenders).distinct()) {
            list.addView(
                CheckBox(this).apply {
                    text = "${contact.name}  ·  ${contact.channel.label}"
                    isChecked = contact in allowed
                    setOnCheckedChangeListener { _, on ->
                        settings.allowed = if (on) settings.allowed + contact else settings.allowed - contact
                    }
                },
            )
        }
    }

    private fun refresh() {
        val notifications = getSystemService(NotificationManager::class.java)
        step(R.id.step_notifications, "1. Show notifications", notifications.areNotificationsEnabled())
        step(
            R.id.step_listener, "3. Notification access (to read and reply)",
            notifications.isNotificationListenerAccessGranted(ComponentName(this, ReplyListenerService::class.java)),
        )
        step(R.id.step_mic, "4. Microphone", checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        step(R.id.step_battery, "5. Battery: unrestricted", getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName))
        step(R.id.step_assistant, "8. Default digital assistant (optional)", getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT))
        step(R.id.step_calendar, "9. Calendar (optional)", checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED)
        showKeyState()
        showContacts()
        findViewById<TextView>(R.id.log).text = settings.logText.ifEmpty { "Nothing yet." }
    }

    private fun step(id: Int, title: String, done: Boolean) {
        findViewById<TextView>(id).text = (if (done) "✓ " else "✗ ") + title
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
}
