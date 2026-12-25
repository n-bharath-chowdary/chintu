package com.chintu.assistant.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CalendarEvent(val title: String, val begin: Long, val end: Long, val allDay: Boolean)

/** Turns calendar entries into one short spoken answer. Runs on the phone; no model involved. */
object AgendaText {
    private const val MAX = 4
    private val time = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val date = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.US)

    fun describe(day: AgendaDay, events: List<CalendarEvent>, now: Long, zone: ZoneId): String {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

        // All-day events are stored as UTC midnights, timed ones as real instants.
        fun first(e: CalendarEvent): LocalDate =
            Instant.ofEpochMilli(e.begin).atZone(if (e.allDay) ZoneOffset.UTC else zone).toLocalDate()
        fun last(e: CalendarEvent): LocalDate =
            Instant.ofEpochMilli(maxOf(e.begin, e.end - 1)).atZone(if (e.allDay) ZoneOffset.UTC else zone).toLocalDate()

        fun clock(e: CalendarEvent) = Instant.ofEpochMilli(e.begin).atZone(zone).format(time)

        if (day == AgendaDay.NEXT) {
            val next = events.filter { !it.allDay && it.begin >= now }.minByOrNull { it.begin }
                ?: return "No meeting in the next 7 days."
            val on = when (first(next)) {
                today -> "today"
                today.plusDays(1) -> "tomorrow"
                else -> "on " + first(next).format(date)
            }
            return "Next: ${next.title}, $on at ${clock(next)}."
        }

        val target = if (day == AgendaDay.TOMORROW) today.plusDays(1) else today
        val word = if (day == AgendaDay.TOMORROW) "tomorrow" else "today"
        val hits = events
            .filter { target >= first(it) && target <= last(it) }
            // For today, what has already finished is noise.
            .filter { day != AgendaDay.TODAY || it.allDay || it.end > now }
            .sortedWith(compareBy({ !it.allDay }, { it.begin }))
        if (hits.isEmpty()) return "Nothing left $word."
        val listed = hits.take(MAX).joinToString("; ") { if (it.allDay) "${it.title}, all day" else "${it.title} at ${clock(it)}" }
        val more = if (hits.size > MAX) "; and ${hits.size - MAX} more" else ""
        return "${word.replaceFirstChar(Char::uppercase)}: $listed$more."
    }
}
