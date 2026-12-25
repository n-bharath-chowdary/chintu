package com.chintu.assistant.assist

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.CalendarContract
import android.provider.MediaStore
import android.view.KeyEvent
import com.chintu.assistant.calendar.CalendarReader
import com.chintu.assistant.core.AppMatch
import com.chintu.assistant.core.AppMatcher
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.InstalledApp
import com.chintu.assistant.core.MediaControl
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

    private fun open(name: String): String {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pm = context.packageManager
        val apps = pm.queryIntentActivities(launcher, 0)
            .map { InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        return when (val match = AppMatcher.match(name, apps)) {
            is AppMatch.Found -> {
                val intent = pm.getLaunchIntentForPackage(match.app.packageName)
                    ?: return "${match.app.label} can't be opened."
                start(intent, "Opening ${match.app.label}", "${match.app.label} can't be opened.")
            }
            is AppMatch.Ambiguous -> "Which one: ${match.labels.take(4).joinToString(", ")}?"
            AppMatch.None -> "I couldn't find an app called $name."
        }
    }

    private fun play(query: String?, app: String?): String {
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            .putExtra(SearchManager.QUERY, query.orEmpty())
        if (app != null) {
            intent.setPackage(MUSIC_APPS[app] ?: return "I don't know the music app $app.")
        }
        val what = query ?: "music"
        return start(
            intent,
            "Playing $what",
            if (app != null) "$app isn't installed or can't play from a search."
            else "No installed app can play from a search. Install YouTube Music or Spotify.",
        )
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
        )
    }
}
