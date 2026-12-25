package com.chintu.assistant.assist

import android.Manifest
import android.annotation.SuppressLint
import android.telecom.TelecomManager
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.MediaStore
import android.view.KeyEvent
import com.chintu.assistant.calendar.CalendarReader
import com.chintu.assistant.core.AppMatch
import com.chintu.assistant.core.AppMatcher
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.Fact
import com.chintu.assistant.core.InstalledApp
import com.chintu.assistant.core.MediaControl
import com.chintu.assistant.data.Settings
import com.chintu.assistant.mail.MailActivity
import java.time.ZoneId

/** Carries out a command from the foreground and returns what to say. */
class CommandExecutor(private val context: Context) {
    fun execute(command: Command): String = when (command) {
        is Command.OpenApp -> open(command.name)
        is Command.PlayMusic -> play(command.query, command.app)
        is Command.Control -> control(command.control)
        is Command.Say -> command.text
        is Command.Agenda -> CalendarReader(context).describe(command.day)
        is Command.AddEvent -> addEvent(command)
        Command.CheckMail -> start(Intent(context, MailActivity::class.java), "Opening your mail", "Couldn't open mail.")
        is Command.OpenChat -> openChat(command)
        is Command.Remember -> remember(command.fact)
        is Command.Forget -> forget(command.what)
        Command.Recall -> Settings(context).notes.let { if (it.isEmpty()) "Nothing yet." else it.joinToString(". ") }
        is Command.TakeNote -> takeNote(command.text)
        Command.AnswerCall -> answerCall()
        is Command.Unsupported -> command.reason
        is Command.Unknown -> error("Unknown commands are resolved before execution")
    }

    private fun addEvent(event: Command.AddEvent): String {
        val begin = event.start.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, event.title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + event.minutes * 60_000)
        return start(intent, "Check it and tap save.", "No calendar app can add events.")
    }

    /** Keeps the note here and offers it to the phone's notes app. */
    private fun takeNote(text: String): String {
        val settings = Settings(context)
        settings.notes = settings.notes + text
        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        return start(Intent.createChooser(share, "Save the note in"), "Noted. Pick your notes app.", "Noted. I kept it here.")
    }

    @SuppressLint("MissingPermission") // Checked just above the call.
    private fun answerCall(): String {
        if (context.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) {
            return "Allow phone calls on the Calls screen first."
        }
        @Suppress("DEPRECATION")
        context.getSystemService(TelecomManager::class.java).acceptRingingCall()
        return ""
    }

    private fun alias(name: String) = Settings(context).aliases[name.lowercase().removePrefix("my ")] ?: name

    private fun apps(): List<InstalledApp> {
        val pm = context.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
    }

    private fun remember(said: String): String {
        val settings = Settings(context)
        val fact = Fact.read(said)
        val reply = when (fact) {
            is Fact.MusicApp -> when (val match = AppMatcher.match(fact.app, apps())) {
                is AppMatch.Found -> {
                    settings.musicApp = match.app.packageName
                    "Okay, ${match.app.label} is your music app."
                }
                is AppMatch.Ambiguous -> return "Which one: ${match.labels.take(4).joinToString(", ")}?"
                AppMatch.None -> return "I couldn't find an app called ${fact.app}."
            }
            is Fact.Alias -> {
                settings.aliases = settings.aliases + (fact.alias to fact.target)
                "Okay, ${fact.alias} means ${fact.target}."
            }
            is Fact.Note -> "I'll remember that."
        }
        settings.notes = settings.notes - said + said
        return reply
    }

    private fun forget(what: String): String {
        val settings = Settings(context)
        if (what.equals("everything", ignoreCase = true)) {
            settings.notes = emptyList()
            settings.aliases = emptyMap()
            settings.musicApp = ""
            return "Forgotten."
        }
        val kept = settings.notes.filterNot { what.lowercase() in it.lowercase() }
        if (kept.size == settings.notes.size) return "I had nothing about $what."
        settings.notes = kept
        settings.aliases = settings.aliases.filterNot { what.equals(it.key, true) || what.equals(it.value, true) }
        if (what.contains("music", ignoreCase = true)) settings.musicApp = ""
        return "Forgotten."
    }

    private fun openChat(command: Command.OpenChat): String {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return "Allow contacts in Chintu's Setup so I can find the chat."
        }
        val wanted = alias(command.name)
        val people = mutableMapOf<String, String>()
        context.contentResolver.query(
            Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NORMALIZED_NUMBER, Phone.NUMBER), null, null, null,
        )?.use {
            while (it.moveToNext()) {
                val name = it.getString(0) ?: continue
                val number = it.getString(1) ?: it.getString(2) ?: continue
                people.putIfAbsent(name, number)
            }
        }
        val match = AppMatcher.match(wanted, people.map { InstalledApp(it.key, it.key) })
        val name = when (match) {
            is AppMatch.Found -> match.app.label
            is AppMatch.Ambiguous -> return "Which one: ${match.labels.take(4).joinToString(", ")}?"
            AppMatch.None -> return "I couldn't find $wanted in your contacts."
        }
        val digits = people.getValue(name).filter(Char::isDigit)
        // A ten-digit number without a country code is taken as Indian.
        val international = if (digits.length == 10) "91$digits" else digits
        val intent = if (command.sms) {
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:+$international"))
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$international")).setPackage("com.whatsapp")
        }
        return start(intent, "Opening $name's chat", "I couldn't open that chat. Is WhatsApp installed?")
    }

    private fun open(said: String): String {
        val pm = context.packageManager
        val music = Settings(context).musicApp
        if (music.isNotEmpty() && said.lowercase().removePrefix("my ") in setOf("music", "music app", "music player", "the music app")) {
            val intent = pm.getLaunchIntentForPackage(music) ?: return "Your music app isn't installed any more."
            return start(intent, "Opening your music app", "Your music app can't be opened.")
        }
        val name = alias(said)
        return when (val match = AppMatcher.match(name, apps())) {
            is AppMatch.Found -> {
                val intent = pm.getLaunchIntentForPackage(match.app.packageName)
                    ?: return "${match.app.label} can't be opened."
                start(intent, "Opening ${match.app.label}", "${match.app.label} can't be opened.")
            }
            is AppMatch.Ambiguous -> "Which one: ${match.labels.take(4).joinToString(", ")}?"
            AppMatch.None -> "I couldn't find an app called $name."
        }
    }

    private fun play(said: String?, app: String?): String {
        var query = said
        var target = if (app != null) MUSIC_APPS[app] ?: installed(app) ?: return "I don't know the music app $app."
        else Settings(context).musicApp
        // "play Kesariya on <any installed app>"
        if (app == null && said != null) {
            val named = Regex("^(.+) (?:on|in|using) (.+)$", RegexOption.IGNORE_CASE).matchEntire(said)
            val found = named?.let { installed(it.groupValues[2]) }
            if (found != null) {
                query = named.groupValues[1]
                target = found
            }
        }
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            .putExtra(SearchManager.QUERY, query.orEmpty())
        if (target.isNotEmpty()) intent.setPackage(target)
        val what = query ?: "music"
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Playing $what"
        } catch (e: ActivityNotFoundException) {
            if (target.isEmpty()) "Choose your music app in Chintu's Setup." else openAndPlay(target, query)
        }
    }

    private fun installed(name: String) = (AppMatcher.match(name, apps()) as? AppMatch.Found)?.app?.packageName

    /** For players that can't be asked for a song: open them and press play. */
    private fun openAndPlay(target: String, query: String?): String {
        val launch = context.packageManager.getLaunchIntentForPackage(target)
            ?: return "That music app isn't installed. Choose another in Chintu's Setup."
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        // Give the player a moment to start before pressing play.
        Handler(Looper.getMainLooper()).postDelayed({ control(MediaControl.PLAY) }, 2500)
        return if (query == null) "Opening your music" else "Opened your music app. Pick $query there."
    }

    private fun control(control: MediaControl): String {
        val (code, said) = when (control) {
            MediaControl.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY to "Resuming"
            MediaControl.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE to "Paused"
            MediaControl.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT to "Next"
            MediaControl.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS to "Previous"
        }
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return said
    }

    private fun start(intent: Intent, success: String, failure: String): String = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        success
    } catch (e: ActivityNotFoundException) {
        failure
    }

    private companion object {
        val MUSIC_APPS = mapOf(
            "spotify" to "com.spotify.music",
            "youtube music" to "com.google.android.apps.youtube.music",
            "youtube" to "com.google.android.youtube",
            "jiosaavn" to "com.jio.media.jiobeats",
            "gaana" to "com.gaana",
            "wynk" to "com.bsbportal.music",
            "amazon music" to "com.amazon.mp3",
            "apple music" to "com.apple.android.music",
        )
    }
}
