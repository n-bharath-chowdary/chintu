package com.chintu.assistant.calls

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract.PhoneLookup
import android.telecom.Call
import android.telecom.CallScreeningService
import com.chintu.assistant.assist.Speaker
import com.chintu.assistant.core.CallAction
import com.chintu.assistant.core.CallPolicy
import com.chintu.assistant.data.Settings

/** Called by Android before an incoming call rings, when Chintu holds the screening role. */
class CallScreener : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) return
        val settings = Settings(this)
        val number = details.handle?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
        val contact = number?.let(::contactName)
        // Without contact access every caller would look unknown, so never silence on that basis.
        val silenceUnknown = settings.silenceUnknown && has(Manifest.permission.READ_CONTACTS)
        val action = CallPolicy.decide(number, contact != null, settings.blocked, silenceUnknown)

        val response = CallResponse.Builder()
        when (action) {
            CallAction.REJECT -> response.setDisallowCall(true).setRejectCall(true)
            CallAction.SILENCE -> response.setSilenceCall(true)
            CallAction.RING -> Unit
        }
        // Android gives only five seconds, so answer before doing anything slower.
        respondToCall(details, response.build())

        val who = contact ?: number ?: "a hidden number"
        when (action) {
            CallAction.REJECT -> {
                settings.log("Rejected a blocked call from $who.")
                val now = System.currentTimeMillis()
                if (number != null && CallPolicy.autoText(number, settings.textOnReject, settings.lastRejectText(number), now)) {
                    settings.recordRejectText(number, now)
                    CallActions.sendText(this, number, settings.rejectText)
                }
            }
            CallAction.SILENCE -> {
                settings.log("Silenced an unknown caller.")
                CallActions.showCall(this, number, "Silenced: $who")
            }
            CallAction.RING -> {
                CallActions.showCall(this, number, "Call from $who", ringing = true)
                RingButton.show(this)
                val ringerOn = getSystemService(AudioManager::class.java).ringerMode == AudioManager.RINGER_MODE_NORMAL
                if (settings.announceCalls && ringerOn) {
                    val app = applicationContext
                    val spoken = contact ?: "an unknown number"
                    Handler(Looper.getMainLooper()).postDelayed({ Speaker.speak(app, "Call from $spoken", ringing = true) }, 1200)
                }
            }
        }
    }

    private fun has(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun contactName(number: String): String? {
        if (!has(Manifest.permission.READ_CONTACTS)) return null
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }
}
