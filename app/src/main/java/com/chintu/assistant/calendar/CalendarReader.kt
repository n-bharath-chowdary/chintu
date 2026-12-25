package com.chintu.assistant.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Instances
import com.chintu.assistant.core.AgendaDay
import com.chintu.assistant.core.AgendaText
import com.chintu.assistant.core.CalendarEvent
import java.time.ZoneId

/** Reads the calendars already synced to the phone (Google, Outlook and so on). */
class CalendarReader(private val context: Context) {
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
