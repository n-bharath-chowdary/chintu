package com.chintu.assistant.assist

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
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
import com.chintu.assistant.core.Greeting
import com.chintu.assistant.core.InstalledApp
import com.chintu.assistant.core.Language
import com.chintu.assistant.core.MediaControl
import com.chintu.assistant.core.People
import com.chintu.assistant.core.PhoneCommand
import com.chintu.assistant.core.PhoneText
import com.chintu.assistant.core.Phrases
import com.chintu.assistant.core.ReplyText
import com.chintu.assistant.core.Talk
import com.chintu.assistant.data.Settings
import com.chintu.assistant.mail.MailActivity
import java.time.LocalDateTime
import java.time.ZoneId

/** Carries out a command from the foreground and returns what to say. */
class CommandExecutor(private val context: Context) {
    /** Your greeting back, or the question that learns your name first. */
    fun greet(language: Language? = Settings(context).talkLanguage): Command.Say {
        val settings = Settings(context)
        if (settings.userName.isNotEmpty()) return Greeting.hello(settings.userName, language)
        Contacts.drop()
        askedName = System.currentTimeMillis()
        val asking = Phrases.of(Greeting.ASK_NAME, language)
        return Command.Say(asking?.shown ?: Greeting.ASK_NAME, asking?.spoken)
    }

    /** The words after "What's your name?". Null when that wasn't asked or they aren't a name. */
    fun nameAnswer(said: String): String? {
        val asked = askedName
        askedName = 0
        if (System.currentTimeMillis() - asked > NAME_WAIT_MS) return null
        if (ReplyText.isNo(said)) return "Okay."
        val name = Greeting.name(said) ?: return null
        Settings(context).userName = name
        return "Oh, hi $name. How can I help you?"
    }

    /** Greetings and small talk, answered in the language they were said in. */
    fun chat(command: Command.SmallTalk): Command.Say {
        val language = command.language ?: Settings(context).talkLanguage
        return if (command.kind == Talk.HELLO) greet(language) else Phrases.smallTalk(command.kind, language)
    }

    fun execute(command: Command): String = when (command) {
        is Command.SmallTalk -> chat(command).text
        is Command.OpenApp -> open(command.name)
        is Command.PlayMusic -> play(command.query, command.app)
        is Command.Control -> control(command.control)
        is Command.Say -> command.text
        Command.Greet -> greet().text
        is Command.SetLanguage -> command.who?.let { PeopleBook(context).setLanguage(it, command.language) }
            ?: speakIn(command)
        is Command.MyName -> "Nice to meet you, ${command.name}.".also { Settings(context).userName = command.name }
        is Command.Agenda -> CalendarReader(context).describe(command.day)
        is Command.AddEvent -> addEvent(command)
        Command.CheckMail -> start(Intent(context, MailActivity::class.java), "Opening your mail", "Couldn't open mail.")
        is Command.OpenChat -> Contacts(context).reach(command.name, if (command.sms) Then.SMS else Then.WHATSAPP)
        is Command.Call -> Contacts(context).reach(command.who, Then.CALL)
        is Command.ReadMessage -> Messages(context).read(command.from, command.all)
        is Command.ReplyMessage -> Messages(context).reply(command.text, command.to)
        is Command.ThisIs -> Contacts(context).askWhoIs(command.relation)
        is Command.Remember -> remember(command.fact)
        is Command.Forget -> forget(command.what)
        Command.Recall -> Settings(context).notes.let { if (it.isEmpty()) "Nothing yet." else it.joinToString(". ") }
        is Command.TakeNote -> takeNote(command.text)
        is Command.About -> PeopleBook(context).about(command.who) ?: "I have nothing on ${command.who} yet."
        is Command.PersonNote -> PeopleBook(context).note(command.who, command.text)?.let { "Noted about $it." }
            ?: "I didn't keep that. Check Remember people on the People screen."
        is PhoneCommand -> error("PhoneControl carries these out")
        is Command.Unsupported -> command.reason
        is Command.Screen -> error("The assistant panel answers these: only it holds the screen")
        is Command.Unknown -> error("Unknown commands are resolved before execution")
    }

    private fun speakIn(command: Command.SetLanguage): String {
        Settings(context).talkIn(command.language)
        return "Okay, I'll talk to you in ${command.language.label}."
    }

    private fun addEvent(event: Command.AddEvent): String {
        if (CalendarReader(context).add(event)) {
            return "Added to your calendar, ${PhoneText.moment(event.start, LocalDateTime.now())}: ${event.title}."
        }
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
        PeopleBook(context).remember(text)
        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        return start(Intent.createChooser(share, "Save the note in"), "Noted. Pick your notes app.", "Noted. I kept it here.")
    }

    fun alias(name: String) = Settings(context).aliases[People.key(name)] ?: name

    fun apps(): List<InstalledApp> {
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
            // "Lakshmi is my mom" also answers a waiting "who is mom?", and then makes that call.
            is Fact.Alias -> Contacts.pending()?.takeIf { it.alias == People.key(fact.alias) }
                ?.let { Contacts(context).answer(fact.target) } ?: Contacts(context).learn(fact.alias, fact.target)
            is Fact.Note -> PeopleBook(context).remember(said)?.let { "I'll remember that about $it." } ?: "I'll remember that."
        }
        settings.notes = settings.notes - said + said
        return reply
    }

    private fun forget(what: String): String {
        val settings = Settings(context)
        if (what.equals("everything", ignoreCase = true)) {
            settings.notes = emptyList()
            settings.aliases = emptyMap()
            settings.numbers = emptyMap()
            settings.musicApp = ""
            settings.userName = ""
            settings.talkIn(Language.ENGLISH)
            PeopleBook(context).clear()
            return "Forgotten."
        }
        if (what.equals("my name", ignoreCase = true)) {
            settings.userName = ""
            return "Forgotten."
        }
        if (what.equals("my language", ignoreCase = true)) {
            settings.talkIn(Language.ENGLISH)
            return "Forgotten."
        }
        val kept = settings.notes.filterNot { what.lowercase() in it.lowercase() }
        val gone = settings.aliases.filter { People.key(what) == it.key || what.equals(it.value, true) }.keys
        val page = PeopleBook(context).forget(what)
        if (kept.size == settings.notes.size && gone.isEmpty() && !page) return "I had nothing about $what."
        settings.notes = kept
        settings.aliases = settings.aliases - gone
        settings.numbers = settings.numbers - gone
        if (what.contains("music", ignoreCase = true)) settings.musicApp = ""
        return "Forgotten."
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
        const val NAME_WAIT_MS = 60_000L
        var askedName = 0L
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
