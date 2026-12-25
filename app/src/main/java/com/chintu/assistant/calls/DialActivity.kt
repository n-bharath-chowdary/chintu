package com.chintu.assistant.calls

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telecom.TelecomManager
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.chintu.assistant.R
import com.chintu.assistant.ui.padForSystemBars

/** The number pad Android requires of a phone app. */
class DialActivity : AppCompatActivity() {
    private lateinit var number: EditText

    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@registerForActivityResult
        contentResolver.query(uri, arrayOf(Phone.NUMBER), null, null, null)?.use {
            if (it.moveToFirst()) number.setText(it.getString(0))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_dial)
        padForSystemBars(R.id.root)
        number = findViewById(R.id.number)
        intent.data?.takeIf { it.scheme == "tel" }?.let { number.setText(it.schemeSpecificPart) }
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        findViewById<View>(R.id.contacts).setOnClickListener {
            try {
                picker.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
            } catch (e: ActivityNotFoundException) {
                note("No contacts app to pick from.")
            }
        }
        findViewById<View>(R.id.call).setOnClickListener { call() }
    }

    private fun call() {
        val typed = number.text.toString().trim()
        if (typed.isEmpty()) return
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), 1)
            return
        }
        getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", typed, null), Bundle())
    }

    private fun note(text: String) {
        findViewById<TextView>(R.id.note).text = text
    }
}
