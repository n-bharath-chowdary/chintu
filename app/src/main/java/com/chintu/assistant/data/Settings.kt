package com.chintu.assistant.data

import android.content.Context
import com.chintu.assistant.core.Language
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

    /**
     * Also have the model write a reply to each message as it arrives. Sending one still takes your tap. Kept
     * apart for the on-phone model, where it is on by default because nothing leaves the phone, and the hosted
     * ones, where it stays off until you switch it on.
     */
    var suggestReplies: Boolean
        get() = if (provider == Provider.LOCAL) {
            // Someone who had set it before the two were kept apart keeps their choice.
            when {
                prefs.contains(SUGGEST_LOCAL) -> prefs.getBoolean(SUGGEST_LOCAL, false)
                prefs.contains(SUGGEST) -> prefs.getBoolean(SUGGEST, false)
                else -> true
            }
        } else {
            prefs.getBoolean(SUGGEST, false)
        }
        set(value) = prefs.edit().putBoolean(if (provider == Provider.LOCAL) SUGGEST_LOCAL else SUGGEST, value).apply()

    /** A hosted model is chosen and you haven't said yet whether it may be sent messages to write replies. */
    val hostedReplyUndecided: Boolean
        get() = provider != Provider.LOCAL && !prefs.contains(SUGGEST)

    /** Why the last reply could not be written; empty when it was. */
    var replyTrouble: String
        get() = prefs.getString("reply_trouble", "")!!
        set(value) = prefs.edit().putString("reply_trouble", value).apply()

    /** True while a reply is being written, so that being stopped half-way is noticed at the next start. */
    var writingReply: Boolean
        get() = prefs.getBoolean("writing_reply", false)
        // Written at once: the phone may stop the app at any moment.
        set(value) {
            prefs.edit().putBoolean("writing_reply", value).commit()
        }

    /** Package of the app that "play ..." opens; empty lets Android choose. */
    var musicApp: String
        get() = prefs.getString("music_app", "")!!
        set(value) = prefs.edit().putString("music_app", value).apply()

    var updateChecked: Long
        get() = prefs.getLong("update_checked", 0)
        set(value) = prefs.edit().putLong("update_checked", value).apply()

    /** The newest build seen on GitHub. */
    var newestBuild: Int
        get() = prefs.getInt("newest_build", 0)
        set(value) = prefs.edit().putInt("newest_build", value).apply()
    /** What Chintu calls you; empty until you say. */
    var userName: String
        get() = prefs.getString("user_name", "")!!
        set(value) = prefs.edit().putString("user_name", value).apply()

    /** The language Chintu answers you in; null matches what it is given. */
    var replyLanguage: Language?
        get() = Language.entries.firstOrNull { it.name == prefs.getString("reply_language", null) }
        set(value) = prefs.edit().putString("reply_language", value?.name).apply()

    /** The language Chintu talks with you in: the one you asked for, else the one you speak. Null is English. */
    val talkLanguage: Language?
        get() = replyLanguage ?: Language.entries.firstOrNull { it != Language.ENGLISH && it.tag == speechLanguage }

    /** Sets both what the microphone listens for and what Chintu answers in. */
    fun talkIn(language: Language) {
        if (language != Language.ENGLISH) speechLanguage = language.tag
        else if (!speechLanguage.startsWith("en")) speechLanguage = language.tag
        replyLanguage = language.takeUnless { it == Language.ENGLISH }
    }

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

    /** Keep a page on each person: your notes about them and their messages. */
    var rememberPeople: Boolean
        get() = prefs.getBoolean("remember_people", true)
        set(value) = prefs.edit().putBoolean("remember_people", value).apply()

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

    fun wasHandled(signature: String) = signature in lines("handled")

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
        val words = event.replace('\n', ' ')
        val before = lines("log")
        // The same thing again only counts up, so it doesn't push everything else off the list.
        val last = before.firstOrNull()?.drop(time.length + 2)
        val times = last?.let { repeated.matchEntire(it) }
        val same = (times?.groupValues?.get(1) ?: last) == words
        val count = if (same) (times?.groupValues?.get(2)?.toInt() ?: 1) + 1 else 1
        val line = if (count > 1) "$time  $words (x$count)" else "$time  $words"
        setLines("log", (listOf(line) + (if (same) before.drop(1) else before)).take(80))
    }

    val logText: String get() = lines("log").joinToString("\n")

    private fun lines(key: String) = prefs.getString(key, "")!!.split('\n').filter { it.isNotEmpty() }

    private fun setLines(key: String, value: List<String>) =
        prefs.edit().putString(key, value.joinToString("\n") { it.replace('\n', ' ') }).apply()

    private val repeated = Regex("(.*) \\(x(\\d+)\\)")

    private companion object {
        const val SUGGEST = "suggest"
        const val SUGGEST_LOCAL = "suggest_local"
    }
}
