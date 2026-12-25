package com.chintu.assistant.calls

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as SystemSettings
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import com.chintu.assistant.R
import com.chintu.assistant.data.Settings
import com.chintu.assistant.ui.padForSystemBars

@android.annotation.SuppressLint("UseSwitchCompatOrMaterialCode")
class CallsActivity : Activity() {
    private val settings by lazy { Settings(this) }
    private val permissions = arrayOf(
        Manifest.permission.READ_CONTACTS, Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.SEND_SMS,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_calls)
        padForSystemBars(R.id.root)
        findViewById<Button>(R.id.allow_role).setOnClickListener {
            val roles = getSystemService(RoleManager::class.java)
            if (roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), 1)
            } else {
                findViewById<TextView>(R.id.step_role).text = "This phone doesn't offer call screening to apps."
            }
        }
        findViewById<Button>(R.id.allow_call_permissions).setOnClickListener { requestPermissions(permissions, 2) }
        findViewById<Switch>(R.id.announce).apply {
            isChecked = settings.announceCalls
            setOnCheckedChangeListener { _, on -> settings.announceCalls = on }
        }
        findViewById<Switch>(R.id.silence_unknown).apply {
            isChecked = settings.silenceUnknown
            setOnCheckedChangeListener { _, on -> settings.silenceUnknown = on }
        }
        findViewById<EditText>(R.id.reject_text).setText(settings.rejectText)
        findViewById<Button>(R.id.add_number).setOnClickListener {
            val input = findViewById<EditText>(R.id.number)
            val number = input.text.toString().trim()
            if (number.count(Char::isDigit) >= 7) {
                settings.blocked = settings.blocked + number
                input.setText("")
                showBlocked()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onPause() {
        settings.rejectText = findViewById<EditText>(R.id.reject_text).text.toString()
        super.onPause()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) = refresh()

    override fun onRequestPermissionsResult(code: Int, asked: Array<out String>, results: IntArray) {
        // A refusal that Android no longer asks about can only be changed in App info.
        if (results.any { it != PackageManager.PERMISSION_GRANTED }) {
            startActivity(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        refresh()
    }

    private fun refresh() {
        val held = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
        findViewById<TextView>(R.id.step_role).text = (if (held) "✓ " else "✗ ") + "Chintu screens calls"
        val granted = permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        findViewById<TextView>(R.id.step_permissions).text = (if (granted) "✓ " else "✗ ") + "Contacts, end call, send SMS"
        showBlocked()
    }

    private fun showBlocked() {
        val list = findViewById<LinearLayout>(R.id.blocked)
        list.removeAllViews()
        for (number in settings.blocked.sorted()) {
            list.addView(TextView(this).apply { text = number })
            list.addView(
                CheckBox(this).apply {
                    text = "Also text them automatically"
                    isChecked = number in settings.textOnReject
                    setOnCheckedChangeListener { _, on ->
                        settings.textOnReject = if (on) settings.textOnReject + number else settings.textOnReject - number
                    }
                },
            )
            list.addView(
                Button(this).apply {
                    text = "Unblock"
                    setOnClickListener {
                        settings.blocked = settings.blocked - number
                        settings.textOnReject = settings.textOnReject - number
                        showBlocked()
                    }
                },
            )
        }
    }
}
