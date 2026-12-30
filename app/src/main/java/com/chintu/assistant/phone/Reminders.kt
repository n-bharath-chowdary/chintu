package com.chintu.assistant.phone

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.chintu.assistant.R
import com.chintu.assistant.core.PhoneText
import com.chintu.assistant.core.Reminder
import com.chintu.assistant.core.ReminderText
import com.chintu.assistant.data.Settings
import com.chintu.assistant.reply.Notifier
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

/** The reminders you asked for: kept on this phone and rung by Android's alarm clock, also after a restart. */
class Reminders(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    // Written at once: the phone may stop the app at any moment.
    private var kept: List<Reminder>
        get() = ReminderText.read(prefs.getString("all", "")!!)
        set(value) {
            prefs.edit().putString("all", ReminderText.write(value)).commit()
        }

    fun all(): List<Reminder> = synchronized(lock) { kept }

    /** Android lets this phone ring on the minute; before Android 13 you can take that away. */
    val exact: Boolean
        get() = Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun add(text: String, at: LocalDateTime, days: Set<DayOfWeek>): Reminder = synchronized(lock) {
        val id = prefs.getInt("next", 1)
        prefs.edit().putInt("next", id + 1).commit()
        Reminder(id, text.trim().take(200), at, days).also {
            kept = kept + it
            set(it)
        }
    }

    fun remove(ids: Collection<Int>) = synchronized(lock) {
        kept = kept.filterNot { it.id in ids }
        rung = rung - ids.map { it.toString() }.toSet()
        for (id in ids) {
            context.getSystemService(AlarmManager::class.java).cancel(ring(id))
            context.getSystemService(NotificationManager::class.java).cancel(TAG, id)
        }
    }

    /** The ones that have rung and are waiting for your Done. */
    private var rung: Set<String>
        get() = prefs.getStringSet("rung", null).orEmpty()
        set(value) {
            prefs.edit().putStringSet("rung", value).commit()
        }

    /**
     * Puts the reminders back in the alarm clock. One that came due while the phone was off rings now. [all] also
     * rings those you hadn't marked done, because a restart clears their notifications.
     */
    fun schedule(all: Boolean = false) = synchronized(lock) {
        for (reminder in kept) if (all || reminder.id.toString() !in rung) set(reminder)
    }

    private fun set(reminder: Reminder) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val at = reminder.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring(reminder.id))
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring(reminder.id))
    }

    private fun intent(id: Int, action: String) =
        Intent(context, ReminderReceiver::class.java).setAction(action).setData(Uri.fromParts("reminder", id.toString(), null))

    private fun pending(id: Int, action: String) = PendingIntent.getBroadcast(
        context, 0, intent(id, action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun ring(id: Int) = pending(id, RING)

    internal fun rang(id: Int) = synchronized(lock) {
        val reminder = kept.firstOrNull { it.id == id } ?: return@synchronized
        val now = LocalDateTime.now()
        // Snoozed or moved since this alarm was set.
        if (reminder.at > now.plusSeconds(30)) return@synchronized
        Notifier.createChannels(context)
        val notification = NotificationCompat.Builder(context, Notifier.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_chintu)
            .setContentTitle(reminder.text)
            .setContentText("Reminder, ${PhoneText.clock(reminder.at.toLocalTime())}")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            // On a locked phone the text waits until you unlock, like message alerts.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(pending(id, DONE))
            .setAutoCancel(true)
            .addAction(0, "Done", pending(id, DONE))
            .addAction(0, "In 10 minutes", pending(id, LATER))
            .setDeleteIntent(pending(id, DONE))
            .build()
        context.getSystemService(NotificationManager::class.java).notify(TAG, id, notification)
        val next = PhoneText.next(reminder.at, reminder.days, now)
        if (next != null) {
            val moved = reminder.copy(at = next)
            kept = kept.map { if (it.id == id) moved else it }
            set(moved)
        } else {
            rung = rung + id.toString()
        }
        Settings(context).log("Reminded you.")
    }

    internal fun done(id: Int) = synchronized(lock) {
        // A repeating one stays; it is already set for its next day.
        if (kept.firstOrNull { it.id == id }?.days.isNullOrEmpty()) remove(listOf(id))
        else context.getSystemService(NotificationManager::class.java).cancel(TAG, id)
    }

    internal fun later(id: Int) = synchronized(lock) {
        val reminder = kept.firstOrNull { it.id == id } ?: return@synchronized
        val at = LocalDateTime.now().plusMinutes(10).withNano(0)
        context.getSystemService(NotificationManager::class.java).cancel(TAG, id)
        if (reminder.days.isEmpty()) {
            kept = kept.map { if (it.id == id) it.copy(at = at) else it }
            rung = rung - id.toString()
            set(reminder.copy(at = at))
        } else {
            // Its own days stay as they are; the ten minutes are a one-off.
            add(reminder.text, at, emptySet())
        }
    }

    companion object {
        private val lock = Any()
        private const val TAG = "reminder"
        internal const val RING = "ring"
        internal const val DONE = "done"
        internal const val LATER = "later"
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart?.toIntOrNull() ?: return
        val reminders = Reminders(context)
        when (intent.action) {
            Reminders.RING -> reminders.rang(id)
            Reminders.DONE -> reminders.done(id)
            Reminders.LATER -> reminders.later(id)
        }
    }
}
