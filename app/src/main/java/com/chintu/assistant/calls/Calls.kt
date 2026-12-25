package com.chintu.assistant.calls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import android.telecom.Call
import android.telecom.TelecomManager

/** The calls Android has handed to Chintu, when Chintu is the phone app. */
object Calls {
    val all = mutableListOf<Call>()
    var service: ChintuCallService? = null

    /** This call was picked up with Answer with Chintu, so its screen starts bare. */
    var withChintu = false

    /** The line under the name on the call screen: what Chintu is doing or saying. */
    var note = ""

    /** The call screen, while it is showing. */
    var watcher: (() -> Unit)? = null

    fun changed() {
        service?.refresh()
        watcher?.invoke()
    }

    fun current(): Call? = mostUrgent(all.map { it.state })?.let { all[it] }

    // What needs you first: a ringing call, then one being set up, then the one you are on.
    private val urgency = listOf(
        Call.STATE_RINGING, Call.STATE_SELECT_PHONE_ACCOUNT, Call.STATE_DIALING, Call.STATE_CONNECTING,
        Call.STATE_ACTIVE, Call.STATE_HOLDING,
    )

    fun mostUrgent(states: List<Int>): Int? =
        states.indices.minByOrNull { urgency.indexOf(states[it]).let { rank -> if (rank < 0) urgency.size else rank } }

    fun isPhoneApp(context: Context) =
        context.getSystemService(TelecomManager::class.java).defaultDialerPackage == context.packageName

    fun number(call: Call): String? = call.details.handle?.takeIf { it.scheme == "tel" }?.schemeSpecificPart

    fun contactName(context: Context, number: String): String? {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return context.contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }

    fun who(context: Context, call: Call): String {
        val number = number(call) ?: return "Hidden number"
        return contactName(context, number) ?: number
    }
}
