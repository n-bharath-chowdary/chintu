package com.chintu.assistant.core

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Times and amounts as Chintu says them. [PhoneLines] knows how to say the same words in the other languages. */
object PhoneText {
    private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val date = DateTimeFormatter.ofPattern("d MMMM", Locale.US)
    private val fullDate = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.US)

    fun clock(time: LocalTime): String = time.format(clock)
    fun date(day: LocalDateTime): String = day.format(fullDate)

    private fun name(day: DayOfWeek) = day.name.lowercase().replaceFirstChar { it.uppercase() }

    /** "tomorrow at 6:00 AM", "every day at 9:00 PM", "on 5 January at 6:00 PM". */
    fun moment(at: LocalDateTime, now: LocalDateTime, days: Set<DayOfWeek> = emptySet()): String {
        val ahead = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())
        val day = when {
            days.size == 7 -> "every day"
            days == DayOfWeek.entries.take(5).toSet() -> "on weekdays"
            days.isNotEmpty() -> "every " + days.sorted().joinToString(", ") { name(it) }
            ahead == 0L -> "today"
            ahead == 1L -> "tomorrow"
            ahead in 2..6 -> "on " + name(at.dayOfWeek)
            else -> "on " + at.format(date)
        }
        return "$day at ${clock(at.toLocalTime())}"
    }

    fun length(seconds: Long): String {
        val parts = listOf(seconds / 3600 to "hour", seconds % 3600 / 60 to "minute", seconds % 60 to "second")
        return parts.filter { it.first > 0 }.joinToString(" ") { (n, unit) -> if (n == 1L) "1 $unit" else "$n ${unit}s" }
    }

    /** The first time after [last] that falls on one of [days], at the same time of day. */
    fun next(last: LocalDateTime, days: Set<DayOfWeek>, now: LocalDateTime): LocalDateTime? {
        if (days.isEmpty()) return null
        var at = last.plusDays(1)
        while (at <= now || at.dayOfWeek !in days) at = at.plusDays(1)
        return at
    }

    /**
     * The phone's own brightness slider is not even: half-way is far less than half the light. These are the
     * figures Android uses for it, so "50 percent" puts the slider in the middle.
     */
    fun brightness(percent: Int): Int {
        val slider = percent.coerceIn(0, 100) / 100.0
        val light = if (slider <= 0.5) (slider / 0.5) * (slider / 0.5) else exp((slider - 0.55991073) / 0.17883277) + 0.28466892
        return (1 + 254 * light.coerceIn(0.0, 12.0) / 12).roundToInt().coerceIn(1, 255)
    }

    fun brightnessPercent(value: Int): Int {
        val light = (value - 1).coerceIn(0, 254) / 254.0 * 12
        val slider = if (light <= 1) sqrt(light) * 0.5 else 0.17883277 * ln(light - 0.28466892) + 0.55991073
        return (slider * 100).roundToInt().coerceIn(0, 100)
    }

    /** Where [level] lands from [now], both in percent. Never turns the screen black. */
    fun level(level: Level, now: Int, step: Int = 20): Int = when (level.move) {
        Move.UP -> now + step
        Move.DOWN -> now - step
        Move.MAX -> 100
        Move.MIN -> 0
        Move.SET -> level.percent
    }.coerceIn(0, 100)
}

data class Reminder(val id: Int, val text: String, val at: LocalDateTime, val days: Set<DayOfWeek> = emptySet())

/** Reminders as they are kept on the phone, one per line. */
object ReminderText {
    fun write(all: List<Reminder>): String = all.joinToString("\n") {
        listOf(it.id, it.at, it.days.joinToString(",") { d -> d.value.toString() }, it.text.replace(Regex("\\s+"), " ")).joinToString("\t")
    }

    fun read(kept: String): List<Reminder> = kept.lines().mapNotNull { line ->
        val (id, at, days, text) = line.split('\t', limit = 4).takeIf { it.size == 4 } ?: return@mapNotNull null
        Reminder(id.toInt(), text, LocalDateTime.parse(at), days.split(',').filter { it.isNotEmpty() }.map { DayOfWeek.of(it.toInt()) }.toSet())
    }

    fun list(all: List<Reminder>, now: LocalDateTime): String {
        if (all.isEmpty()) return "No reminders."
        val listed = all.sortedBy { it.at }.take(5).joinToString("; ") { "${it.text}, ${PhoneText.moment(it.at, now, it.days)}" }
        return if (all.size == 1) "One reminder: $listed." else "${all.size} reminders: $listed."
    }

    /** The reminders [about] means: all of its words in the text. */
    fun about(all: List<Reminder>, about: String): List<Reminder> {
        val words = about.lowercase().split(' ').filter { it.isNotEmpty() }
        return all.filter { reminder -> words.all { it in reminder.text.lowercase() } }
    }
}
