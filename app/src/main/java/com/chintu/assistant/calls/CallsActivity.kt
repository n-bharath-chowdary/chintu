package com.chintu.assistant.calls

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.RemoteException
import android.provider.Settings as SystemSettings
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.chintu.assistant.R
import com.chintu.assistant.data.Settings
import com.chintu.assistant.ui.padForSystemBars
import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import rikka.shizuku.Shizuku

class CallsActivity : AppCompatActivity() {
    private companion object {
        const val SHIZUKU = "https://shizuku.rikka.app/download/"
        const val SHIZUKU_APP = "moe.shizuku.privileged.api"
    }

    private val settings by lazy { Settings(this) }
    private val permissions = arrayOf(
        Manifest.permission.READ_CONTACTS, Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.SEND_SMS,
        Manifest.permission.READ_PHONE_STATE, Manifest.permission.RECORD_AUDIO,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_calls)
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        padForSystemBars(R.id.root)
        findViewById<MaterialButton>(R.id.allow_role).setOnClickListener {
            val roles = getSystemService(RoleManager::class.java)
            if (roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), 1)
            } else {
                findViewById<TextView>(R.id.step_role).text = "This phone doesn't offer call screening to apps."
            }
        }
        findViewById<MaterialButton>(R.id.allow_call_permissions).setOnClickListener { requestPermissions(permissions, 2) }
        findViewById<MaterialButton>(R.id.allow_overlay).setOnClickListener {
            try {
                startActivity(Intent(SystemSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", packageName, null)))
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            }
        }
        findViewById<MaterialButton>(R.id.phone_app).setOnClickListener {
            val roles = getSystemService(RoleManager::class.java)
            if (roles.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_DIALER), 3)
            } else {
                findViewById<TextView>(R.id.phone_state).text = "This phone doesn't let apps be the phone app."
            }
        }
        findViewById<MaterialButton>(R.id.dial).setOnClickListener { startActivity(Intent(this, DialActivity::class.java)) }
        findViewById<MaterialButton>(R.id.allow_recording).setOnClickListener {
            startActivity(Intent(SystemSettings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<MaterialButton>(R.id.talk_allow).setOnClickListener {
            if (CallLink.problem() != null && !CallLink.ask()) {
                // Installed but not started: open it. Not installed: the download page.
                packageManager.getLaunchIntentForPackage(SHIZUKU_APP)?.let(::startActivity) ?: open(SHIZUKU)
            } else {
                refresh()
            }
        }
        findViewById<MaterialButton>(R.id.talk_get).setOnClickListener { open(SHIZUKU) }
        findViewById<MaterialSwitch>(R.id.talk_reply).apply {
            isChecked = settings.callTalk
            setOnCheckedChangeListener { _, on -> settings.callTalk = on }
        }
        findViewById<EditText>(R.id.greeting).setText(settings.greeting)
        findViewById<MaterialSwitch>(R.id.transcribe).apply {
            isChecked = settings.transcribeCalls
            setOnCheckedChangeListener { _, on -> settings.transcribeCalls = on }
        }
        findViewById<MaterialSwitch>(R.id.announce).apply {
            isChecked = settings.announceCalls
            setOnCheckedChangeListener { _, on -> settings.announceCalls = on }
        }
        findViewById<MaterialSwitch>(R.id.silence_unknown).apply {
            isChecked = settings.silenceUnknown
            setOnCheckedChangeListener { _, on -> settings.silenceUnknown = on }
        }
        findViewById<EditText>(R.id.reject_text).setText(settings.rejectText)
        findViewById<MaterialButton>(R.id.add_number).setOnClickListener {
            val input = findViewById<EditText>(R.id.number)
            val number = input.text.toString().trim()
            if (number.count(Char::isDigit) >= 7) {
                settings.blocked = settings.blocked + number
                input.setText("")
                showBlocked()
            }
        }
    }

    private val allowed = Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread { refresh() } }

    override fun onStart() {
        super.onStart()
        Shizuku.addRequestPermissionResultListener(allowed)
    }

    override fun onStop() {
        Shizuku.removeRequestPermissionResultListener(allowed)
        super.onStop()
    }

    private fun open(address: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
        } catch (e: ActivityNotFoundException) {
            findViewById<TextView>(R.id.talk_state).text = "Open $address in a browser."
        }
    }

    /** Asks the helper itself whether this phone allows it, so you know before a real call. */
    private fun checkTalking() {
        val state = findViewById<TextView>(R.id.talk_state)
        findViewById<View>(R.id.talk_get).visibility =
            if (packageManager.getLaunchIntentForPackage(SHIZUKU_APP) == null) View.VISIBLE else View.GONE
        val problem = CallLink.problem()
        state.text = problem ?: "Checking this phone…"
        findViewById<View>(R.id.talk_allow).visibility = View.VISIBLE
        if (problem != null) return
        CallLink.connect(this) { bridge ->
            val answer = try {
                if (bridge == null) "The Shizuku helper didn't start." else bridge.check()
            } catch (e: RemoteException) {
                "The Shizuku helper stopped."
            }
            state.text = answer ?: "Ready: this phone lets Chintu speak on calls."
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onPause() {
        settings.rejectText = findViewById<EditText>(R.id.reject_text).text.toString()
        settings.greeting = findViewById<EditText>(R.id.greeting).text.toString()
        super.onPause()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        refresh()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // A refusal that Android no longer asks about can only be changed in App info.
        if (grantResults.any { it != PackageManager.PERMISSION_GRANTED }) {
            startActivity(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        refresh()
    }

    private fun refresh() {
        val held = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
        findViewById<TextView>(R.id.step_role).text = if (held) "Chintu is screening calls" else "Call screening is off"
        findViewById<View>(R.id.allow_role).visibility = if (held) View.GONE else View.VISIBLE
        val granted = permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        findViewById<TextView>(R.id.step_permissions).text =
            if (granted) "Contacts, phone calls and SMS allowed" else "Needs contacts, phone calls and SMS"
        findViewById<View>(R.id.allow_call_permissions).visibility = if (granted) View.GONE else View.VISIBLE
        val phoneApp = Calls.isPhoneApp(this)
        findViewById<TextView>(R.id.phone_state).text = if (phoneApp) "Chintu is your phone app" else "Chintu's call screen is off"
        findViewById<View>(R.id.phone_app).visibility = if (phoneApp) View.GONE else View.VISIBLE
        findViewById<View>(R.id.allow_overlay).visibility =
            if (phoneApp || SystemSettings.canDrawOverlays(this)) View.GONE else View.VISIBLE
        val recording = CallRecorder.enabled(this)
        findViewById<TextView>(R.id.recording_state).text = if (recording) "Call recording is on" else "Call recording is off"
        findViewById<View>(R.id.allow_recording).visibility = if (recording) View.GONE else View.VISIBLE
        checkTalking()
        showBlocked()
    }

    private fun showBlocked() {
        val list = findViewById<LinearLayout>(R.id.blocked)
        list.removeAllViews()
        for (number in settings.blocked.sorted()) {
            val card = LayoutInflater.from(this).inflate(R.layout.item_blocked, list, false)
            card.findViewById<TextView>(R.id.number_label).text = number
            card.findViewById<MaterialSwitch>(R.id.auto_text).apply {
                // Every card reuses these ids, so the view system must not restore one card's state into another.
                isSaveEnabled = false
                isChecked = number in settings.textOnReject
                setOnCheckedChangeListener { _, on ->
                    settings.textOnReject = if (on) settings.textOnReject + number else settings.textOnReject - number
                }
            }
            card.findViewById<View>(R.id.unblock).setOnClickListener {
                settings.blocked = settings.blocked - number
                settings.textOnReject = settings.textOnReject - number
                showBlocked()
            }
            list.addView(card)
        }
    }
}
