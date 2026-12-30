package com.chintu.assistant.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import com.chintu.assistant.core.AgendaDay
import com.chintu.assistant.core.AgendaText
import com.chintu.assistant.core.CalendarEvent
import com.chintu.assistant.core.Command
import java.time.ZoneId

/** Reads the calendars already synced to the phone (Google, Outlook and so on). */
class CalendarReader(private val context: Context) {
    /** Puts an event in your main calendar. False when there is no calendar that takes one. */
    fun add(event: Command.AddEvent): Boolean {
        val allowed = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            .all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (!allowed) return false
        val calendar = context.contentResolver.query(
            Calendars.CONTENT_URI, arrayOf(Calendars._ID),
            "${Calendars.VISIBLE} = 1 AND ${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}", null,
            "${Calendars.IS_PRIMARY} DESC, ${Calendars.CALENDAR_ACCESS_LEVEL} DESC, ${Calendars._ID}",
        )?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: return false
        val zone = ZoneId.systemDefault()
        val begin = event.start.atZone(zone).toInstant().toEpochMilli()
        val values = ContentValues().apply {
            put(Events.CALENDAR_ID, calendar)
            put(Events.TITLE, event.title)
            put(Events.DTSTART, begin)
            put(Events.DTEND, begin + event.minutes * 60_000)
            put(Events.EVENT_TIMEZONE, zone.id)
        }
        return context.contentResolver.insert(Events.CONTENT_URI, values) != null
    }

    fun describe(day: AgendaDay): String {
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return "Allow calendar access in Chintu first."
        }
        val now = System.currentTimeMillis()
        val dayMs = 86_400_000L
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now - dayMs)
            ContentUris.appendId(it, now + 8 * dayMs)
        }.build()
        val columns = arrayOf(Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY)
        val cursor = context.contentResolver.query(uri, columns, "${Instances.VISIBLE} = 1", null, Instances.BEGIN)
            ?: return "The phone's calendar didn't answer."
        val events = cursor.use {
            generateSequence { if (it.moveToNext()) it else null }
                .map { row ->
                    CalendarEvent(row.getString(0) ?: "Untitled", row.getLong(1), row.getLong(2), row.getInt(3) == 1)
                }
                .toList()
        }
        return AgendaText.describe(day, events, now, ZoneId.systemDefault())
    }
}
