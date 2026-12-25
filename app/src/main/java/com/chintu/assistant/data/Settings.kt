package com.chintu.assistant.data

import android.content.Context
import com.chintu.assistant.core.Contact
import com.chintu.assistant.core.Provider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var provider: Provider
        get() = Provider.entries.firstOrNull { it.name == prefs.getString("provider", null) } ?: Provider.LOCAL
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

    /** Auto-reply to any one-to-one chat, not only ticked contacts. */
    var autoEveryone: Boolean
        get() = prefs.getBoolean("auto_everyone", false)
        set(value) = prefs.edit().putBoolean("auto_everyone", value).apply()

    /** With [autoEveryone], answer group chats too. */
    var autoGroups: Boolean
        get() = prefs.getBoolean("auto_groups", false)
        set(value) = prefs.edit().putBoolean("auto_groups", value).apply()

    /** Package of the app that "play ..." opens; empty lets Android choose. */
    var musicApp: String
        get() = prefs.getString("music_app", "")!!
        set(value) = prefs.edit().putString("music_app", value).apply()

    /** What you speak to the microphone, as a language tag. */
    var speechLanguage: String
        get() = prefs.getString("speech_language", "en-IN")!!
        set(value) = prefs.edit().putString("speech_language", value).apply()

    /** The text-to-speech voice's name; empty keeps the phone's default. */
    var voice: String
        get() = prefs.getString("voice", "")!!
        set(value) = prefs.edit().putString("voice", value).apply()

    var voiceSpeed: Float
        get() = prefs.getFloat("voice_speed", 1f)
        set(value) = prefs.edit().putFloat("voice_speed", value).apply()

    var voicePitch: Float
        get() = prefs.getFloat("voice_pitch", 1f)
        set(value) = prefs.edit().putFloat("voice_pitch", value).apply()

    /** Send finished call recordings to Gemini to be written down. Off unless you turn it on. */
    var transcribeCalls: Boolean
        get() = prefs.getBoolean("transcribe_calls", false)
        set(value) = prefs.edit().putBoolean("transcribe_calls", value).apply()

    var greetCaller: Boolean
        get() = prefs.getBoolean("greet_caller", true)
        set(value) = prefs.edit().putBoolean("greet_caller", value).apply()

    /** Played on the speaker after Answer with Chintu. */
    var greeting: String
        get() = prefs.getString("greeting", "")!!.ifEmpty { "Hello, this is Chintu, the assistant. How can I help you?" }
        set(value) = prefs.edit().putString("greeting", value.trim()).apply()

    /** Things you asked Chintu to remember, newest last. */
    var notes: List<String>
        get() = lines("notes")
        set(value) = setLines("notes", value.takeLast(50))

    /** "mom" to "Lakshmi". */
    var aliases: Map<String, String>
        get() = lines("aliases").mapNotNull { it.split('\t', limit = 2).takeIf { p -> p.size == 2 } }.associate { it[0] to it[1] }
        set(value) = setLines("aliases", value.map { "${it.key}\t${it.value}" })

    /** The number picked for "mom" and the like, so a renamed or emoji-named contact still works. */
    var numbers: Map<String, String>
        get() = lines("numbers").mapNotNull { it.split('\t', limit = 2).takeIf { p -> p.size == 2 } }.associate { it[0] to it[1] }
        set(value) = setLines("numbers", value.map { "${it.key}\t${it.value}" })

    /** Listen for "Hey Chintu". */
    var wakeWord: Boolean
        get() = prefs.getBoolean("wake_word", false)
        set(value) = prefs.edit().putBoolean("wake_word", value).apply()

    var keepRunning: Boolean
        get() = prefs.getBoolean("keep_running", true)
        set(value) = prefs.edit().putBoolean("keep_running", value).apply()

    var gmailAddress: String
        get() = prefs.getString("gmail", "")!!
        set(value) = prefs.edit().putString("gmail", value.trim()).apply()

    var announceCalls: Boolean
        get() = prefs.getBoolean("announce", false)
        set(value) = prefs.edit().putBoolean("announce", value).apply()

    var silenceUnknown: Boolean
        get() = prefs.getBoolean("silence_unknown", false)
        set(value) = prefs.edit().putBoolean("silence_unknown", value).apply()

    var rejectText: String
        get() = prefs.getString("reject_text", null) ?: "Can't talk now, will call you back."
        set(value) = prefs.edit().putString("reject_text", value.trim()).apply()

    /** Numbers whose calls are rejected. */
    var blocked: Set<String>
        get() = prefs.getStringSet("blocked", emptySet())!!.toSet()
        set(value) = prefs.edit().putStringSet("blocked", value).apply()

    /** Blocked numbers that also get the text automatically: opt-in, per number. */
    var textOnReject: Set<String>
        get() = prefs.getStringSet("text_on_reject", emptySet())!!.toSet()
        set(value) = prefs.edit().putStringSet("text_on_reject", value).apply()

    fun lastRejectText(number: String): Long = prefs.getLong("texted_$number", 0)

    fun recordRejectText(number: String, at: Long) = prefs.edit().putLong("texted_$number", at).apply()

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
