package com.chintu.assistant.core

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** What the time is for, because "at six" means different things for an alarm and a dinner. */
internal enum class TimeFor { ALARM, WAKING, PLAN }

/**
 * A time as it was said: "tomorrow morning at half past six", "20 minutes", "every Monday at 7". [used] are the
 * words it was made of, so what is left can be the reminder's text.
 */
internal class SpokenTime private constructor(
    private val hour: Int?,
    private val minute: Int,
    private val half: W?,
    private val part: W?,
    private val date: W?,
    private val weekday: DayOfWeek?,
    private val monthDay: Pair<Int, Int>?,
    val days: Set<DayOfWeek>,
    /** A length of time, in seconds. */
    val length: Long?,
    val used: Set<Int>,
) {
    /** True when a clock time or a length was said, not only a day. */
    val hasTime get() = hour != null || length != null
    val hasAny get() = hasTime || part != null || date != null || weekday != null || monthDay != null || days.isNotEmpty()

    /** The moment meant, seen from [now]; null when what was said is no moment. */
    fun moment(now: LocalDateTime, use: TimeFor): LocalDateTime? {
        val from = now.withSecond(0).withNano(0)
        if (length != null) return if (hour == null) now.plusSeconds(length).withNano(0) else null
        if (!hasAny) return null
        val day = try {
            day(from.toLocalDate())
        } catch (e: DateTimeException) {
            return null
        }
        val times = times(use, from) ?: return null
        if (day != null) {
            val at = times.map { day.atTime(it) }.firstOrNull { it > now }
            if (at != null) return at
            return when {
                weekday != null -> day.plusWeeks(1).atTime(times.first())
                // "Tonight at 12" is after today ends.
                date == W.TODAY && times.first().hour < 5 -> day.plusDays(1).atTime(times.first())
                monthDay != null -> (if (monthDay.first == 0) day.plusMonths(1) else day.plusYears(1)).atTime(times.first())
                else -> null
            }
        }
        if (days.isNotEmpty()) {
            return (0L..7L).map { from.toLocalDate().plusDays(it) }.filter { it.dayOfWeek in days }
                .map { it.atTime(times.first()) }.firstOrNull { it > now }
        }
        return (0L..1L).flatMap { ahead -> times.map { from.toLocalDate().plusDays(ahead).atTime(it) } }.firstOrNull { it > now }
    }

    private fun day(today: LocalDate): LocalDate? = when {
        // "The 5th" is this month's, or next month's once that is over.
        monthDay != null && monthDay.first == 0 ->
            (if (monthDay.second >= today.dayOfMonth) today else today.plusMonths(1)).withDayOfMonth(monthDay.second)
        monthDay != null -> LocalDate.of(today.year, monthDay.first, monthDay.second)
        date == W.TODAY -> today
        date == W.TOMORROW -> today.plusDays(1)
        date == W.DAY_AFTER -> today.plusDays(2)
        weekday != null -> today.plusDays(((weekday.value - today.dayOfWeek.value + 7) % 7).toLong())
        else -> null
    }

    /** The clock times that could be meant, the likelier first. */
    private fun times(use: TimeFor, now: LocalDateTime): List<LocalTime>? {
        val h = hour ?: return when (part) {
            W.MORNING -> 9
            W.AFTERNOON -> 14
            W.EVENING -> 18
            W.NIGHT -> 21
            // "Remind me tomorrow" is a morning nudge; an alarm needs its time said.
            else -> if (use == TimeFor.PLAN && (date != null && date != W.TODAY || weekday != null || monthDay != null)) 9 else return null
        }.let { if (use == TimeFor.PLAN) listOf(LocalTime.of(it, 0)) else null }
        if (h > 24 || minute > 59) return null
        fun at(value: Int) = LocalTime.of(value % 24, minute)
        if (h > 12 || h == 0) return listOf(at(h))
        val exact = when {
            half == W.AM -> h % 12
            half == W.PM -> h % 12 + 12
            part == W.MORNING -> h % 12
            part == W.AFTERNOON -> if (h in 1..6 || h == 12) h % 12 + 12 else h
            part == W.EVENING -> if (h >= 3) h % 12 + 12 else h
            // One at night is after midnight; seven at night is not.
            part == W.NIGHT -> if (h in 6..11) h + 12 else h % 12
            else -> null
        }
        if (exact != null) return listOf(at(exact))
        val am = at(h % 12)
        val pm = at(h % 12 + 12)
        val fixed = date != null && date != W.TODAY || weekday != null || monthDay != null || days.isNotEmpty()
        return when (use) {
            TimeFor.PLAN -> when {
                !fixed -> listOf(am, pm).sortedBy { it <= now.toLocalTime() }
                h in 7..11 -> listOf(am)
                else -> listOf(pm)
            }
            TimeFor.WAKING -> if (h < 6 && now.hour in 10..17 && !fixed) listOf(pm, am) else if (h == 12) listOf(pm) else listOf(am)
            TimeFor.ALARM -> if (fixed) listOf(if (h == 12) pm else am) else listOf(am, pm).sortedBy { it <= now.toLocalTime() }
        }
    }

    companion object {
        private val PARTS = setOf(W.MORNING, W.AFTERNOON, W.EVENING, W.NIGHT)
        private val JOINS = setOf(W.FILL, W.AT, W.TO)
        private val AFTERS = setOf(W.AFTER, W.IN, W.NEXT)
        private val WORK = DayOfWeek.entries.take(5).toSet()

        /** [loose]: a bare number is a time too, as in "wake me six" or the answer to "what time?". */
        fun find(hits: List<Hit>, words: List<String>, loose: Boolean): SpokenTime {
            var hour: Int? = null
            var minute = 0
            var half: W? = null
            var part: W? = null
            var date: W? = null
            var weekday: DayOfWeek? = null
            var monthDay: Pair<Int, Int>? = null
            var days = emptySet<DayOfWeek>()
            var length: Long? = null
            val used = mutableSetOf<Int>()
            fun at(i: Int) = hits.getOrNull(i)?.w
            fun n(i: Int) = hits[i].n
            fun whole(i: Int) = at(i) == W.NUM && n(i) % 1 == 0.0
            fun dayOf(i: Int) = whole(i) || at(i) == W.MONTH_DAY
            fun use(range: IntRange) = range.forEach { i -> hits.getOrNull(i)?.let { used += it.from until it.to } }

            // Days first: they never look like clock times.
            for (i in hits.indices) {
                when (at(i)) {
                    W.TODAY, W.TOMORROW, W.DAY_AFTER -> {
                        date = at(i)
                        use(i..i)
                        if (words[hits[i].from] == "tonight") part = W.NIGHT
                    }
                    in PARTS -> {
                        part = at(i)
                        use(i..i)
                    }
                    W.WEEKDAY -> {
                        val day = DayOfWeek.of(n(i).toInt())
                        val plural = words[hits[i].from].let { it.endsWith("days") }
                        if (at(i - 1) == W.EVERY || days.isNotEmpty() || plural) days = days + day
                        else if (weekday != null) {
                            // "Monday and Thursday".
                            days = setOf(weekday, day)
                            weekday = null
                        } else weekday = day
                        use(if (at(i - 1) in setOf(W.EVERY, W.ON, W.NEXT)) i - 1..i else i..i)
                    }
                    W.DAILY -> {
                        days = DayOfWeek.entries.toSet()
                        if ("morning" in words.subList(hits[i].from, hits[i].to)) part = W.MORNING
                        use(i..i)
                    }
                    W.WORKDAYS -> {
                        days = WORK
                        use(i..i)
                    }
                    W.WEEKENDS -> {
                        days = DayOfWeek.entries.toSet() - WORK
                        use(i..i)
                    }
                    W.EVERY -> if (at(i + 1) in PARTS) {
                        days = DayOfWeek.entries.toSet()
                        use(i..i)
                    }
                    W.MONTH -> {
                        val near = listOf(i - 1, i + 1).firstOrNull { dayOf(it) && n(it) in 1.0..31.0 && hits[it].from !in used }
                            ?: if (at(i - 1) == W.FILL && dayOf(i - 2) && n(i - 2) in 1.0..31.0) i - 2 else null
                        if (near != null) {
                            monthDay = n(i).toInt() to n(near).toInt()
                            val first = minOf(i, near)
                            use((if (at(first - 1) == W.ON) first - 1 else if (at(first - 1) == W.FILL && at(first - 2) == W.ON) first - 2 else first)..maxOf(i, near))
                        }
                    }
                    W.MONTH_DAY -> if (monthDay == null && n(i) >= 1 && at(i + 1) != W.MONTH && at(i - 1) != W.MONTH && at(i + 2) != W.MONTH) {
                        monthDay = 0 to n(i).toInt()
                        use((if (at(i - 1) == W.FILL && at(i - 2) == W.ON) i - 2 else if (at(i - 1) == W.ON) i - 1 else i)..i)
                    }
                    else -> {}
                }
            }

            fun free(i: Int) = i in hits.indices && hits[i].from !in used
            fun number(i: Int) = free(i) && at(i) == W.NUM

            // Then lengths: "20 minutes", "an hour and a half", "2 gante nantara".
            fun isLength(unit: Int, first: Int): Boolean = when (at(unit)) {
                W.MINUTE, W.SECOND, W.HOUR -> true
                // Kannada, Telugu and Tamil use one word for "hours" and "o'clock".
                W.GANTE -> at(unit + 1) in AFTERS || at(first - 1) == W.IN || hits.any { it.w == W.TIMER } ||
                    at(first) in setOf(W.HALF) || words[hits[unit].from].let { it.endsWith("lo") || it.endsWith("లో") || "ಯಲ್ಲಿ" in it } ||
                    hits[unit].to - hits[unit].from == 2
                else -> false
            }
            fun seconds(unit: Int) = when (at(unit)) {
                W.SECOND -> 1.0
                W.MINUTE -> 60.0
                else -> 3600.0
            }
            var i = 0
            while (i < hits.size) {
                val unit = if (at(i + 1) in setOf(W.MINUTE, W.SECOND, W.HOUR, W.GANTE)) i + 1 else i + 2
                val amount = when {
                    number(i) && unit == i + 1 -> n(i)
                    // "Half an hour", "ardha gante".
                    at(i) == W.HALF && (unit == i + 1 || at(i + 1) == W.FILL) -> 0.5
                    // "An hour", "a minute".
                    at(i) == W.FILL && unit == i + 1 && words[hits[i].from] in setOf("a", "an", "oka", "ಒಂದು", "ఒక", "एक", "ஒரு", "oru", "ondhu") &&
                        at(unit) != W.GANTE -> 1.0
                    at(i) == W.SADHE && number(i + 1) && unit == i + 2 -> n(i + 1) + 0.5
                    else -> null
                }
                if (amount == null || !isLength(unit, i) || length == null && hour != null) {
                    i++
                    continue
                }
                // "6 gante 30 nimisha" is a clock time, dealt with below.
                if (at(unit) == W.MINUTE && at(i - 1) in setOf(W.GANTE, W.OCLOCK) && length == null) {
                    i++
                    continue
                }
                length = (length ?: 0) + (amount * seconds(unit)).toLong()
                var end = unit
                // "An hour and a half".
                if (at(end + 1) == W.FILL && at(end + 2) == W.HALF && at(end + 3) !in setOf(W.HOUR, W.GANTE)) {
                    length += (seconds(unit) / 2).toLong()
                    end += 2
                } else if (at(end + 1) == W.FILL && at(end + 2) == W.FILL && at(end + 3) == W.HALF) {
                    length += (seconds(unit) / 2).toLong()
                    end += 3
                }
                var start = i
                if (at(start - 1) == W.IN || at(start - 1) == W.AFTER) start--
                while (at(end + 1) in AFTERS) end++
                use(start..end)
                i = end + 1
            }

            // "Ten past six", "quarter to seven", "half past six".
            fun clock(h: Int, m: Int) {
                val total = h * 60 + m
                hour = Math.floorDiv(total, 60).let { if (it == 0 && h > 0) 12 else it }
                minute = Math.floorMod(total, 60)
            }
            if (length == null) {
                i = 0
                while (i < hits.size && hour == null) {
                    // Words after the hour, and whether they show it is one.
                    fun finish(start: Int, last: Int, sure: Boolean) {
                        var first = start
                        if (at(first - 1) == W.AT) first--
                        var end = last
                        while (at(end + 1) in setOf(W.AM, W.PM, W.OCLOCK)) {
                            end++
                            if (at(end) == W.AM || at(end) == W.PM) half = at(end)
                        }
                        // "Two tablets tomorrow morning" is not two in the morning, so the part of the day must be next to it.
                        val beside = at(first - 1) in PARTS || at(end + 1) in PARTS ||
                            at(end + 1) in JOINS + W.IN && (at(end + 2) in PARTS || at(end + 2) in JOINS && at(end + 3) in PARTS)
                        val shown = sure || end > last || first < start || beside || loose
                        if (shown) use(first..end) else hour = null
                    }
                    when {
                        at(i) == W.CLOCK -> {
                            clock((n(i) / 60).toInt(), (n(i) % 60).toInt())
                            var end = i
                            if (at(end + 1) in setOf(W.OCLOCK, W.GANTE)) end++
                            finish(i, end, true)
                        }
                        at(i) == W.NOON || at(i) == W.MIDNIGHT -> {
                            clock(12, 0)
                            half = if (at(i) == W.NOON) W.PM else W.AM
                            finish(i, i, true)
                        }
                        at(i) == W.HALF && at(i + 1) == W.PAST && whole(i + 2) -> {
                            clock(n(i + 2).toInt(), 30)
                            finish(i, i + 2, true)
                        }
                        at(i) == W.QUARTER && at(i + 1) in setOf(W.PAST, W.TO) && whole(i + 2) -> {
                            clock(n(i + 2).toInt(), if (at(i + 1) == W.PAST) 15 else -15)
                            finish(i, i + 2, true)
                        }
                        number(i) && whole(i) && n(i) < 60 && at(i + 1) in setOf(W.PAST, W.TO) && whole(i + 2) && n(i + 2) in 1.0..12.0 -> {
                            clock(n(i + 2).toInt(), if (at(i + 1) == W.PAST) n(i).toInt() else -n(i).toInt())
                            finish(i, i + 2, true)
                        }
                        at(i) in setOf(W.SADHE, W.SAVA, W.PAUNE) && whole(i + 1) -> {
                            clock(n(i + 1).toInt(), when (at(i)) { W.SADHE -> 30; W.SAVA -> 15; else -> -15 })
                            var end = i + 1
                            if (at(end + 1) in setOf(W.OCLOCK, W.GANTE)) end++
                            finish(i, end, true)
                        }
                        number(i) -> {
                            val said = n(i)
                            var end = i
                            var sure = false
                            if (said % 1 != 0.0) {
                                clock(said.toInt(), if (said % 1 == 0.5) 30 else 60)
                                sure = said % 1 == 0.5
                            } else if (said in 100.0..2359.0) {
                                // "630 am", as recognisers write six thirty.
                                clock((said / 100).toInt(), (said % 100).toInt())
                            } else {
                                clock(said.toInt(), 0)
                            }
                            val h = said.toInt()
                            fun plus(m: Int) = clock(h, m)
                            // "6 gante 30 nimisha", "six thirty", "aaru vare", "aaru kaalu".
                            var gante = false
                            if (at(end + 1) in setOf(W.OCLOCK, W.GANTE)) {
                                end++
                                sure = true
                                gante = true
                            }
                            when {
                                whole(end + 1) && free(end + 1) && n(end + 1) in 1.0..59.0 && said % 1 == 0.0 && said <= 24 &&
                                    (at(end + 2) == W.MINUTE || !gante && n(end + 1) >= 10) -> {
                                    plus(n(end + 1).toInt())
                                    end++
                                    if (at(end + 1) == W.MINUTE) end++
                                    sure = sure || at(end) == W.MINUTE
                                    sure = true
                                }
                                at(end + 1) == W.KALU -> { plus(15); end++; sure = true }
                                at(end + 1) == W.MUKKALU -> { plus(45); end++; sure = true }
                                at(end + 1) == W.HALF && said % 1 == 0.0 -> { plus(30); end++; sure = true }
                            }
                            if (at(end + 1) in setOf(W.OCLOCK, W.GANTE)) {
                                end++
                                sure = true
                            }
                            if (hour!! > 24 || minute > 59 || said % 1 != 0.0 && said % 1 != 0.5) hour = null
                            else finish(i, end, sure)
                        }
                    }
                    i++
                }
            }
            // Small words between used ones belong to the time too: "6 in the morning".
            for (j in hits.indices) {
                val inside = hits[j].from - 1 in used && hits[j].to in used
                if (at(j) in JOINS + W.ON + W.IN && inside) use(j..j)
            }
            return SpokenTime(hour, minute, half, part, date, weekday, monthDay, days, length, used)
        }
    }
}
