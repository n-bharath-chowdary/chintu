package com.chintu.assistant.phone

import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.SearchManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.MediaStore
import android.telephony.TelephonyManager
import com.chintu.assistant.assist.ChintuVoiceService
import com.chintu.assistant.assist.CommandExecutor
import com.chintu.assistant.core.AppMatch
import com.chintu.assistant.core.AppMatcher
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.Gadget
import com.chintu.assistant.core.PhoneCommand
import com.chintu.assistant.core.PhoneFact
import com.chintu.assistant.core.PhoneSpeech
import com.chintu.assistant.core.PhoneText
import com.chintu.assistant.core.ReminderText
import com.chintu.assistant.core.ReplyText
import com.chintu.assistant.core.Ringer
import com.chintu.assistant.core.SearchIn
import com.chintu.assistant.core.Shot
import com.chintu.assistant.core.VolumeOf
import com.chintu.assistant.ui.AbilitiesActivity
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import android.provider.Settings as System

/**
 * The phone's own functions. Uses only what Android gives an ordinary app: no accessibility service, no developer
 * options. Where Android keeps a switch for your finger, this opens it and says so. Every answer describes what was
 * checked afterwards, or says that it was only asked for.
 */
class PhoneControl(private val activity: Activity) {
    private val context: Context = activity
    private val main = Handler(Looper.getMainLooper())

    /** Does it and answers once, straight away or a few seconds later when the result has to be waited for. */
    fun run(command: PhoneCommand, answer: (String) -> Unit) {
        waiting = null
        when (command) {
            is PhoneCommand.SetAlarm -> setAlarm(command, answer)
            is PhoneCommand.DismissAlarm -> dismissAlarm(command, answer)
            is PhoneCommand.Switch -> switch(command.what, command.on, answer)
            else -> answer(now(command))
        }
    }

    private fun now(command: PhoneCommand): String = when (command) {
        PhoneCommand.ShowAlarms -> open(Intent(AlarmClock.ACTION_SHOW_ALARMS), "Here are your alarms.", NO_CLOCK)
        PhoneCommand.SnoozeAlarm -> open(Intent(AlarmClock.ACTION_SNOOZE_ALARM), "I asked your clock app to snooze.", NO_CLOCK)
        is PhoneCommand.SetTimer -> setTimer(command)
        PhoneCommand.ShowTimers -> open(Intent(AlarmClock.ACTION_SHOW_TIMERS), "Here are your timers. You can stop them there.", NO_CLOCK)
        is PhoneCommand.Remind -> remind(command)
        PhoneCommand.ShowReminders -> ReminderText.list(Reminders(context).all(), LocalDateTime.now())
        is PhoneCommand.DropReminder -> dropReminder(command.about)
        is PhoneCommand.IsOn -> isOn(command.what)
        is PhoneCommand.Volume -> volume(command)
        is PhoneCommand.Mute -> mute(command.on)
        is PhoneCommand.Ring -> ring(command.mode)
        is PhoneCommand.Brightness -> brightness(command)
        is PhoneCommand.OpenSettings -> settings("Opening ${command.page.label} settings", command.page.action)
        is PhoneCommand.AppInfo -> appInfo(command.app)
        is PhoneCommand.OpenSite -> open(view(command.url), "Opening ${Uri.parse(command.url).host}", NO_APP)
        is PhoneCommand.Search -> search(command)
        is PhoneCommand.Camera -> camera(command.shot)
        is PhoneCommand.Directions -> open(
            view("https://www.google.com/maps/dir/?api=1&destination=${Uri.encode(command.to)}"), "Opening directions to ${command.to}", NO_APP,
        )
        is PhoneCommand.Tell -> tell(command.fact)
        PhoneCommand.Home -> open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), "Here's your home screen.", NO_APP)
        PhoneCommand.Abilities -> open(Intent(context, AbilitiesActivity::class.java), "Here's what I can do. Tap one to try it.", NO_APP)
        is PhoneCommand.SetAlarm, is PhoneCommand.DismissAlarm, is PhoneCommand.Switch -> error("Answered in run")
    }

    /**
     * The words after a question of Chintu's own: a time, a length, what to be reminded of, or yes and no. Gives the
     * command they complete, or what to say. Null when nothing was asked or the words are about something else. A
     * question is only good for the very next words.
     */
    fun answer(said: String): Command? {
        val asked = waiting ?: return null
        waiting = null
        if (SystemClock.elapsedRealtime() - asked.since > ASK_MS) return null
        val now = LocalDateTime.now()
        val about = asked.about
        if (ReplyText.isNo(said)) return Command.Say(if (about is Ask.Drop) "Okay, kept." else "Okay.")
        val yes = ReplyText.isYes(said) || said.trim().trimEnd('.', '!').lowercase() in SURE
        return when (about) {
            is Ask.Drop -> if (yes) Command.Say("Deleted.").also { Reminders(context).remove(about.ids) } else null
            is Ask.Instead -> about.reminder.takeIf { yes }
            is Ask.More -> when (val half = about.command) {
                is PhoneCommand.SetAlarm -> PhoneSpeech.time(said, now, plan = false)?.let { (at, days) -> half.copy(at = at, days = days) }
                is PhoneCommand.SetTimer -> PhoneSpeech.length(said)?.let { PhoneCommand.SetTimer(it) }
                is PhoneCommand.Remind -> if (half.text == null) {
                    // "Wifi off" instead of an answer is a new command.
                    said.trim().takeIf { CommandParser.parse(it) is Command.Unknown }?.let { half.copy(text = ReplyText.tidy(it)) }
                } else {
                    PhoneSpeech.time(said, now, plan = true)?.let { (at, days) -> half.copy(at = at, days = days) }
                }
                else -> null
            }
        }
    }

    // Alarms and timers belong to the clock app.

    private fun setAlarm(command: PhoneCommand.SetAlarm, answer: (String) -> Unit) {
        val at = command.at ?: return answer(ask("What time?", Ask.More(command)))
        val now = LocalDateTime.now()
        // A clock alarm has a time and no date, so one for next week would ring tomorrow.
        if (command.days.isEmpty() && at > now.plusHours(24)) {
            val instead = PhoneCommand.Remind(command.label ?: "Alarm", at)
            val offer = "The clock app only takes alarms up to a day ahead. Shall I remind you ${PhoneText.moment(at, now)} instead?"
            return answer(ask(offer, Ask.Instead(instead)))
        }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, at.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, at.minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        command.label?.let { intent.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
        // Calendar counts Sunday as 1; java.time counts Monday as 1.
        if (command.days.isNotEmpty()) intent.putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, ArrayList(command.days.map { it.value % 7 + 1 }))
        val before = nextAlarm()
        if (!launch(intent)) return answer(NO_CLOCK)
        val moment = PhoneText.moment(at, now, command.days)
        poll(ALARM_MS, { nextAlarm() == at }) { seen ->
            answer(
                when {
                    seen -> "Alarm set for $moment."
                    // An earlier alarm hides this one: Android only shows the next.
                    before != null && before < at -> "I asked your clock app for an alarm $moment."
                    else -> "I asked your clock app for an alarm $moment, but I can't see it set. Say show alarms to check."
                },
            )
        }
    }

    /** The next alarm of any app, to the minute. */
    private fun nextAlarm(): LocalDateTime? = context.getSystemService(AlarmManager::class.java).nextAlarmClock
        ?.let { Instant.ofEpochMilli(it.triggerTime).atZone(ZoneId.systemDefault()).toLocalDateTime().withSecond(0).withNano(0) }

    private fun dismissAlarm(command: PhoneCommand.DismissAlarm, answer: (String) -> Unit) {
        val intent = Intent(AlarmClock.ACTION_DISMISS_ALARM)
        val at = command.at
        if (at == null) {
            intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT)
        } else {
            intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_TIME)
                .putExtra(AlarmClock.EXTRA_HOUR, at.hour).putExtra(AlarmClock.EXTRA_MINUTES, at.minute)
                .putExtra(AlarmClock.EXTRA_IS_PM, at.hour >= 12)
        }
        val before = nextAlarm()
        if (!launch(intent)) return answer(NO_CLOCK)
        val meant = before != null && (at == null || before.toLocalTime() == at)
        poll(if (meant) ALARM_MS else 0, { meant && nextAlarm() != before }) { gone ->
            answer(if (gone) "That alarm is off now." else "I asked your clock app to stop the alarm.")
        }
    }

    private fun setTimer(command: PhoneCommand.SetTimer): String {
        val seconds = command.seconds ?: return ask("How long?", Ask.More(command))
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds.toInt())
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return open(intent, "Starting a timer for ${PhoneText.length(seconds)}.", NO_CLOCK)
    }

    // Reminders are Chintu's own.

    private fun remind(command: PhoneCommand.Remind): String {
        val text = command.text ?: return ask("What should I remind you about?", Ask.More(command))
        val at = command.at ?: return ask("When?", Ask.More(command))
        Reminders(context).add(text, at, command.days)
        return "Okay, I'll remind you ${PhoneText.moment(at, LocalDateTime.now(), command.days)}: $text."
    }

    private fun dropReminder(about: String?): String {
        val all = Reminders(context).all()
        if (all.isEmpty()) return "No reminders."
        val found = if (about == null) all else ReminderText.about(all, about)
        if (found.isEmpty()) return "I found no reminder about $about."
        val question = found.singleOrNull()?.let { "Delete the reminder ${it.text}, yes or no?" } ?: "Delete all ${found.size} reminders, yes or no?"
        return ask(question, Ask.Drop(found.map { it.id }))
    }

    // Switches.

    /** Whether it is on now; null when Android doesn't say. */
    private fun state(what: Gadget): Boolean? = try {
        when (what) {
            Gadget.TORCH -> torchState()
            Gadget.WIFI -> context.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled
            Gadget.BLUETOOTH -> context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled
            Gadget.MOBILE_DATA -> context.getSystemService(TelephonyManager::class.java)?.isDataEnabled
            Gadget.HOTSPOT -> null
            Gadget.AIRPLANE -> System.Global.getInt(context.contentResolver, System.Global.AIRPLANE_MODE_ON, 0) == 1
            Gadget.LOCATION -> context.getSystemService(LocationManager::class.java)?.isLocationEnabled
            Gadget.DND -> notifications.currentInterruptionFilter.let {
                if (it == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) null else it != NotificationManager.INTERRUPTION_FILTER_ALL
            }
            Gadget.ROTATE -> System.System.getInt(context.contentResolver, System.System.ACCELEROMETER_ROTATION, 0) == 1
            Gadget.BATTERY_SAVER -> context.getSystemService(PowerManager::class.java).isPowerSaveMode
            Gadget.NFC -> NfcAdapter.getDefaultAdapter(context)?.isEnabled
            Gadget.AUTO_BRIGHTNESS -> System.System.getInt(context.contentResolver, System.System.SCREEN_BRIGHTNESS_MODE, 0) == 1
        }
    } catch (e: SecurityException) {
        null
    }

    private fun isOn(what: Gadget): String = when (state(what)) {
        true -> "${what.label} is on."
        false -> "${what.label} is off."
        null -> settings("Android doesn't tell me if ${what.label} is on. Here's its switch.", *pages(what))
    }

    private fun switch(what: Gadget, on: Boolean?, answer: (String) -> Unit) {
        if (on == null) return answer(settings("Here's the ${what.label} switch.", *pages(what)))
        val word = if (on) "on" else "off"
        if (what == Gadget.TORCH) return answer(torch(on))
        if (state(what) == on) return answer("${what.label} is already $word.")
        val done = "${what.label} is $word."
        val failed = "I couldn't change ${what.label}. Here's its switch."
        fun checked(ms: Long) = poll(ms, { state(what) == on }) { yes ->
            answer(
                when {
                    yes -> done
                    what == Gadget.DND && !on -> settings("Do not disturb is still on, because something else turned it on.", *pages(what))
                    else -> settings(failed, *pages(what))
                },
            )
        }
        when (what) {
            Gadget.DND -> {
                notifications.setInterruptionFilter(
                    if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL,
                )
                checked(1500)
            }
            Gadget.ROTATE -> {
                System.System.putInt(context.contentResolver, System.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
                checked(500)
            }
            Gadget.AUTO_BRIGHTNESS -> {
                System.System.putInt(context.contentResolver, System.System.SCREEN_BRIGHTNESS_MODE, if (on) 1 else 0)
                checked(500)
            }
            Gadget.AIRPLANE, Gadget.BATTERY_SAVER -> {
                // The digital assistant may flip these two by voice.
                val asked = if (what == Gadget.AIRPLANE) {
                    ChintuVoiceService.flip(System.ACTION_VOICE_CONTROL_AIRPLANE_MODE, System.EXTRA_AIRPLANE_MODE_ENABLED, on)
                } else {
                    ChintuVoiceService.flip(System.ACTION_VOICE_CONTROL_BATTERY_SAVER_MODE, System.EXTRA_BATTERY_SAVER_MODE_ENABLED, on)
                }
                if (asked) poll(FLIP_MS, { state(what) == on }) { yes -> if (yes) answer(done) else answer(byTap(what, on)) }
                else answer(byTap(what, on))
            }
            else -> answer(byTap(what, on))
        }
    }

    /** Android keeps this one for your finger: put the switch in front of you, and check it when you come back. */
    private fun byTap(what: Gadget, on: Boolean): String {
        if (what == Gadget.BLUETOOTH && Need.bluetooth(context) == null) {
            // Asking to turn it off is not in Android's published list, though its Settings app has it; the page is the way round.
            val ask = if (on) BluetoothAdapter.ACTION_REQUEST_ENABLE else "android.bluetooth.adapter.action.REQUEST_DISABLE"
            if (launch(Intent(ask))) {
                tapped = Tapped(what, on)
                return "Tap Allow to turn Bluetooth ${if (on) "on" else "off"}. Android wants your tap for this one."
            }
        }
        val said = settings("Tap the ${what.label} switch to turn it ${if (on) "on" else "off"}. Android wants your tap for this one.", *pages(what))
        tapped = Tapped(what, on)
        return said
    }

    /** After you come back from a switch: says what it is now, if you did tap it. */
    fun afterTap(answer: (String) -> Unit) {
        val was = tapped ?: return
        tapped = null
        // Wi-Fi and Bluetooth take a moment to go up or down.
        poll(2500, { state(was.what) == was.on }) { yes -> if (yes) answer("${was.what.label} is ${if (was.on) "on" else "off"}.") }
    }

    private fun pages(what: Gadget): Array<String> = when (what) {
        Gadget.WIFI -> arrayOf(System.Panel.ACTION_WIFI, System.ACTION_WIFI_SETTINGS)
        Gadget.BLUETOOTH -> arrayOf(System.ACTION_BLUETOOTH_SETTINGS)
        Gadget.MOBILE_DATA -> arrayOf(System.Panel.ACTION_INTERNET_CONNECTIVITY, System.ACTION_DATA_USAGE_SETTINGS)
        // Not a published page, but Android's own Settings has it; the last one always exists.
        Gadget.HOTSPOT -> arrayOf("android.settings.TETHER_SETTINGS", "com.android.settings.WIFI_TETHER_SETTINGS", System.ACTION_WIRELESS_SETTINGS)
        Gadget.AIRPLANE -> arrayOf(System.ACTION_AIRPLANE_MODE_SETTINGS)
        Gadget.LOCATION -> arrayOf(System.ACTION_LOCATION_SOURCE_SETTINGS)
        Gadget.DND -> arrayOf("android.settings.ZEN_MODE_SETTINGS", System.ACTION_SOUND_SETTINGS)
        Gadget.BATTERY_SAVER -> arrayOf(System.ACTION_BATTERY_SAVER_SETTINGS)
        Gadget.NFC -> arrayOf(System.Panel.ACTION_NFC, System.ACTION_NFC_SETTINGS)
        Gadget.TORCH, Gadget.ROTATE, Gadget.AUTO_BRIGHTNESS -> arrayOf(System.ACTION_DISPLAY_SETTINGS)
    }

    private val notifications get() = context.getSystemService(NotificationManager::class.java)
    private val cameras get() = context.applicationContext.getSystemService(CameraManager::class.java)

    private fun torchCamera(): String? = cameras.cameraIdList.firstOrNull {
        cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    }

    private fun torch(on: Boolean): String = try {
        val camera = torchCamera()
        if (camera == null) "This phone has no torch."
        else {
            // The light belongs to this app's process, which the "Stay running" service keeps alive.
            cameras.setTorchMode(camera, on)
            "Torch is ${if (on) "on" else "off"}."
        }
    } catch (e: CameraAccessException) {
        TORCH_BUSY
    } catch (e: IllegalArgumentException) {
        TORCH_BUSY
    }

    /** Android tells a newly added listener the torch's state at once. */
    private fun torchState(): Boolean? {
        val camera = try {
            torchCamera()
        } catch (e: CameraAccessException) {
            null
        } ?: return null
        var lit: Boolean? = null
        val told = CountDownLatch(1)
        val listener = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(id: String, enabled: Boolean) {
                if (id != camera) return
                lit = enabled
                told.countDown()
            }
        }
        cameras.registerTorchCallback({ it.run() }, listener)
        told.await(400, TimeUnit.MILLISECONDS)
        cameras.unregisterTorchCallback(listener)
        return lit
    }

    // Sound and light.

    private val audio get() = context.getSystemService(AudioManager::class.java)

    private fun volume(command: PhoneCommand.Volume): String {
        val (stream, name) = when (command.sound) {
            VolumeOf.MEDIA -> AudioManager.STREAM_MUSIC to "Volume"
            VolumeOf.RING -> AudioManager.STREAM_RING to "Ring volume"
            VolumeOf.ALARM -> AudioManager.STREAM_ALARM to "Alarm volume"
        }
        val top = audio.getStreamMaxVolume(stream)
        val least = audio.getStreamMinVolume(stream)
        val before = audio.getStreamVolume(stream)
        val percent = PhoneText.level(command.level, (before * 100.0 / top).roundToInt())
        val wanted = (percent * top / 100.0).roundToInt().coerceIn(least, top)
        try {
            audio.setStreamVolume(stream, wanted, AudioManager.FLAG_SHOW_UI)
        } catch (e: SecurityException) {
            // The ring volume can't reach zero, or leave it, while Do not disturb is not ours to change.
            return "The phone won't let me change that sound."
        }
        val after = audio.getStreamVolume(stream)
        if (after == before && wanted != before) return "The phone won't let me change that sound."
        return "$name ${(after * 100.0 / top).roundToInt()}%."
    }

    private fun mute(on: Boolean): String {
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC, if (on) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI,
        )
        // Muted by turning it all the way down: there is nothing to unmute, so give some sound back.
        if (!on && audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 3, AudioManager.FLAG_SHOW_UI)
        }
        val quiet = audio.isStreamMute(AudioManager.STREAM_MUSIC) || audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
        return if (quiet != on) "The phone won't let me change that sound." else if (on) "Muted." else "Sound is back on."
    }

    private fun ring(mode: Ringer): String {
        val wanted = when (mode) {
            Ringer.NORMAL -> AudioManager.RINGER_MODE_NORMAL
            Ringer.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
            Ringer.SILENT -> AudioManager.RINGER_MODE_SILENT
        }
        try {
            audio.ringerMode = wanted
        } catch (e: SecurityException) {
            return "The phone won't let me change that sound."
        }
        if (audio.ringerMode != wanted) return "The phone won't let me change that sound."
        return when (mode) {
            Ringer.NORMAL -> "The phone will ring."
            Ringer.VIBRATE -> "The phone is on vibrate."
            Ringer.SILENT -> "The phone is on silent."
        }
    }

    private fun brightness(command: PhoneCommand.Brightness): String {
        val resolver = context.contentResolver
        val now = PhoneText.brightnessPercent(System.System.getInt(resolver, System.System.SCREEN_BRIGHTNESS, 128))
        val percent = PhoneText.level(command.level, now)
        // While it adjusts itself, a level you ask for would not stay.
        System.System.putInt(resolver, System.System.SCREEN_BRIGHTNESS_MODE, System.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        System.System.putInt(resolver, System.System.SCREEN_BRIGHTNESS, PhoneText.brightness(percent))
        return "Brightness $percent%."
    }

    // Opening things.

    private fun view(url: String) = Intent(Intent.ACTION_VIEW, Uri.parse(url))

    private fun search(command: PhoneCommand.Search): String {
        val query = command.query
        val word = Uri.encode(query)
        val tries = when (command.where) {
            SearchIn.WEB -> listOf(
                Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query), view("https://www.google.com/search?q=$word"),
            )
            SearchIn.YOUTUBE -> listOf(view("https://www.youtube.com/results?search_query=$word"))
            SearchIn.PLAY_STORE -> listOf(view("market://search?q=$word"), view("https://play.google.com/store/search?q=$word"))
            SearchIn.MAPS -> listOf(view("geo:0,0?q=$word"), view("https://www.google.com/maps/search/?api=1&query=$word"))
        }
        return if (tries.any(::launch)) "Searching for $query" else NO_APP
    }

    private fun camera(shot: Shot): String {
        if (shot == Shot.VIDEO) return open(Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA), "The video camera is open. Tap record.", NO_APP)
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        if (shot == Shot.PHOTO) return open(intent, "The camera is open. Tap the shutter.", NO_APP)
        // Not promised by Android; most camera apps understand one of these.
        intent.putExtra("android.intent.extras.CAMERA_FACING", 1).putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
            .putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
        return open(intent, "The camera is open. Switch to the front one if it isn't already, and tap the shutter.", NO_APP)
    }

    private fun appInfo(said: String): String {
        val executor = CommandExecutor(context)
        return when (val match = AppMatcher.match(executor.alias(said), executor.apps())) {
            is AppMatch.Found -> open(
                Intent(System.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", match.app.packageName, null)),
                "Here's App info for ${match.app.label}. Uninstall, Force stop and Permissions are there for you to tap.", NO_APP,
            )
            is AppMatch.Ambiguous -> "Which one: ${match.labels.take(4).joinToString(", ")}?"
            AppMatch.None -> "I couldn't find an app called $said."
        }
    }

    /** Opens the first of [actions] this phone has. Phone makers leave some out. */
    private fun settings(said: String, vararg actions: String): String {
        if (actions.any { launch(Intent(it)) }) return said
        return open(Intent(System.ACTION_SETTINGS), "This phone has no page for that. Opening Settings.", NO_APP)
    }

    private fun open(intent: Intent, success: String, failure: String) = if (launch(intent)) success else failure

    // In a task of its own, so Back returns to this panel's app and not to the middle of another.
    private fun launch(intent: Intent): Boolean = try {
        activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        // Some phone makers keep a page to themselves.
        false
    }

    // Facts.

    private fun tell(fact: PhoneFact): String {
        val now = LocalDateTime.now()
        return when (fact) {
            PhoneFact.BATTERY -> {
                val battery = context.getSystemService(BatteryManager::class.java)
                val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                "Battery is at $level%${if (battery.isCharging) " and charging" else ""}."
            }
            PhoneFact.TIME -> "It's ${PhoneText.clock(now.toLocalTime())}."
            PhoneFact.DATE -> "Today is ${PhoneText.date(now)}."
            PhoneFact.STORAGE -> StatFs(Environment.getDataDirectory().path).let { "${gb(it.availableBytes)} free out of ${gb(it.totalBytes)}." }
            PhoneFact.NEXT_ALARM -> nextAlarm()?.let { "Your next alarm is ${PhoneText.moment(it, now)}." } ?: "No alarm is set."
        }
    }

    private fun gb(bytes: Long) = "${(bytes / 1e9).roundToInt()} GB"

    /** Looks every quarter of a second until [seen] or the time is up. */
    private fun poll(ms: Long, seen: () -> Boolean, then: (Boolean) -> Unit) {
        val until = SystemClock.elapsedRealtime() + ms
        fun look() {
            if (seen()) then(true)
            else if (SystemClock.elapsedRealtime() >= until) then(false)
            else main.postDelayed(::look, 250)
        }
        look()
    }

    private fun ask(question: String, about: Ask): String {
        waiting = Waiting(about)
        return question
    }

    private sealed interface Ask {
        data class More(val command: PhoneCommand) : Ask
        data class Instead(val reminder: PhoneCommand.Remind) : Ask
        data class Drop(val ids: List<Int>) : Ask
    }

    private class Waiting(val about: Ask, val since: Long = SystemClock.elapsedRealtime())
    private class Tapped(val what: Gadget, val on: Boolean)

    companion object {
        private const val ASK_MS = 60_000L
        private const val ALARM_MS = 8_000L
        private const val FLIP_MS = 4_000L
        private const val NO_CLOCK = "No clock app here can do that."
        private const val NO_APP = "No app here can open that."
        private const val TORCH_BUSY = "The torch won't change right now. The camera may be using it."
        private val SURE = setOf("ok", "okay", "sure", "yeah", "yep", "yes please", "yes delete", "yes delete it", "delete", "delete it", "do it", "haan ji", "ಸರಿ", "sari", "సరే", "sare", "ठीक है", "theek hai", "சரி")
        private var waiting: Waiting? = null
        private var tapped: Tapped? = null

        /** Something else is being talked about now. */
        fun drop() {
            waiting = null
        }
    }
}
