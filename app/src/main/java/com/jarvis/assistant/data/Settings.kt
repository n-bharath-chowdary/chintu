package com.jarvis.assistant.data

import android.content.Context
import com.jarvis.assistant.core.Contact
import com.jarvis.assistant.core.Provider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var provider: Provider
        get() = Provider.entries.firstOrNull { it.name == prefs.getString("provider", null) } ?: Provider.GROQ
        set(value) = prefs.edit().putString("provider", value.name).apply()

    fun model(provider: Provider): String = prefs.getString("model_${provider.name}", null) ?: provider.defaultModel

    fun setModel(provider: Provider, model: String) =
        prefs.edit().putString("model_${provider.name}", model.trim().ifEmpty { provider.defaultModel }).apply()

    var draftEnabled: Boolean
        get() = prefs.getBoolean("draft", true)
        set(value) = prefs.edit().putBoolean("draft", value).apply()

    var autoEnabled: Boolean
        get() = prefs.getBoolean("auto", false)
        set(value) = prefs.edit().putBoolean("auto", value).apply()

    var keepRunning: Boolean
        get() = prefs.getBoolean("keep_running", true)
        set(value) = prefs.edit().putBoolean("keep_running", value).apply()

    var allowed: Set<Contact>
        get() = prefs.getStringSet("allowed", emptySet())!!.mapNotNull(Contact::decode).toSet()
        set(value) = prefs.edit().putStringSet("allowed", value.map { it.encode() }.toSet()).apply()

    /** Newest first. Offered in the app so contacts can be picked without reading the address book. */
    val recentSenders: List<Contact>
        get() = lines("recent").mapNotNull(Contact::decode)

    fun rememberSender(contact: Contact) =
        setLines("recent", (listOf(contact.encode()) + lines("recent")).distinct().take(30))

    fun autoSends(contact: Contact): List<Long> =
        prefs.getString("sent_" + contact.encode(), "")!!.split(',').mapNotNull(String::toLongOrNull)

    fun recordAutoSend(contact: Contact, at: Long) =
        prefs.edit().putString("sent_" + contact.encode(), (autoSends(contact) + at).takeLast(10).joinToString(",")).apply()

    /** True the first time only, so re-posted notifications are not answered twice. */
    @Synchronized
    fun markHandled(signature: String): Boolean {
        val seen = lines("handled")
        if (signature in seen) return false
        setLines("handled", (seen + signature).takeLast(200))
        return true
    }

    /** A short diagnostic log shown in the app. Never put message text or keys in it. */
    @Synchronized
    fun log(event: String) {
        val time = SimpleDateFormat("dd MMM HH:mm:ss", Locale.US).format(Date())
        setLines("log", (listOf("$time  ${event.replace('\n', ' ')}") + lines("log")).take(40))
    }

    val logText: String get() = lines("log").joinToString("\n")

    private fun lines(key: String) = prefs.getString(key, "")!!.split('\n').filter { it.isNotEmpty() }

    private fun setLines(key: String, value: List<String>) =
        prefs.edit().putString(key, value.joinToString("\n") { it.replace('\n', ' ') }).apply()
}
