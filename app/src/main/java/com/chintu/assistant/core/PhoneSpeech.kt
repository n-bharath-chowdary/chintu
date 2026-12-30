package com.chintu.assistant.core

import java.time.LocalDateTime

/**
 * Phone commands in English, Kannada, Telugu, Hindi and Tamil, in any word order. Plain rules, no model. Every
 * word has to be understood: one stray word and it is not taken as a command, so "tell Ravi the wifi is off"
 * never touches the Wi-Fi. Only a reminder, an alarm's name, a place and a search may hold free words.
 */
object PhoneSpeech {
    const val NO_POWER = "Android lets no ordinary app switch the phone off or restart it. Hold the power button."
    const val NO_SCREENSHOT = "Android keeps screenshots to itself. Press power and volume down together."
    const val NO_LOCK = "Android lets no ordinary app lock the screen. Press the power button."
    const val ONE_AT_A_TIME = "One switch at a time, please. Which one first?"
    const val NOT_HOURLY = "I can remind you once, every day or on certain weekdays, but not every hour."

    private fun only(said: Set<W>, vararg allowed: W) = (said - allowed.toSet()).isEmpty()

    private val GADGETS = mapOf(
        W.TORCH to Gadget.TORCH, W.WIFI to Gadget.WIFI, W.BLUETOOTH to Gadget.BLUETOOTH, W.DATA to Gadget.MOBILE_DATA,
        W.HOTSPOT to Gadget.HOTSPOT, W.AIRPLANE to Gadget.AIRPLANE, W.LOCATION to Gadget.LOCATION, W.DND to Gadget.DND,
        W.ROTATE to Gadget.ROTATE, W.SAVER to Gadget.BATTERY_SAVER, W.NFC to Gadget.NFC,
    )
    private val PAGES = mapOf(
        W.TORCH to null, W.WIFI to SettingsPage.WIFI, W.BLUETOOTH to SettingsPage.BLUETOOTH, W.DATA to SettingsPage.DATA,
        W.HOTSPOT to SettingsPage.HOTSPOT, W.AIRPLANE to SettingsPage.AIRPLANE, W.LOCATION to SettingsPage.LOCATION,
        W.DND to SettingsPage.DND, W.SAVER to SettingsPage.BATTERY_SAVER, W.NFC to SettingsPage.NFC, W.VOLUME to SettingsPage.SOUND,
        W.BRIGHTNESS to SettingsPage.DISPLAY, W.SCREEN to SettingsPage.DISPLAY, W.BATTERY to SettingsPage.BATTERY,
        W.STORAGE to SettingsPage.STORAGE, W.DATE to SettingsPage.DATE, W.TIME to SettingsPage.DATE, W.PHONE to SettingsPage.ALL,
    )
    /** Words that change nothing about what is asked. */
    private val QUIET = setOf(W.FILL, W.PHONE, W.TO, W.AT, W.IN)
    private val STOPS = setOf(W.OFF, W.CANCEL, W.TAKE)
    private val STARTS = setOf(W.ON, W.SET)

    fun parse(input: String, now: LocalDateTime = LocalDateTime.now()): Command? {
        abilities(input)?.let { return it }
        val words = SpokenWords.split(input)
        if (words.isEmpty() || words.size > 40) return null
        val hits = SpokenWords.read(words)
        val means = hits.map { it.w }.toSet()
        return when {
            W.REMIND in means || W.REMINDER in means -> reminder(input, words, hits, means, now)
            W.TIMER in means -> timer(words, hits, means)
            W.VOLUME !in means && (W.ALARM in means || W.WAKE in means || W.SNOOZE in means) -> alarm(words, hits, means, now)
            W.AGENDA in means && (means.any { it in STARTS } || words[0] == "put" || words[0] == "book") -> event(input, words, hits, now)
            else -> simple(hits, means)
        } ?: PhoneAsk.parse(input)
    }

    private val WHAT_CAN_YOU = listOf(
        Regex("(?:tell me |show me )?what (?:all )?(?:can|could) (?:you|u) (?:all )?(?:do|help(?: me)? with)(?: for me)?"),
        Regex("(?:show |list |tell me )?(?:me )?(?:your|all|the) (?:commands|features|abilities)|help(?: me)?|what are your (?:features|commands)|how can you help(?: me)?"),
        Regex("(?:neenu |neevu |ninu )?(?:yenu|enu|yen|en) ?(?:yenu |enu |yen |en )?(?:maad\\S*|madt\\S*|madb\\S*)(?: beku)?|(?:ನೀನು |ನೀವು )?ಏನ(?:ು|ೇನು)?(?: ಏನು)? ?ಮಾಡ(?:್ತೀ\\S*|ಬಲ್ಲ\\S*|ಬಹುದು|ಕ್ಕೆ ಬರುತ್ತೆ)"),
        Regex("(?:nuvvu |meeru )?(?:em|emi|yem|emem) ?(?:cheyagal\\S*|chestav\\S*|chestar\\S*|cheyagalav\\S*)|(?:నువ్వు |మీరు )?(?:ఏం|ఏమి|ఏమేం) ?(?:చేయగల\\S*|చేస్తా\\S*)"),
        Regex("(?:tum |aap )?(?:kya kya|kya) (?:kar sakt\\S*|karte|kar lete) (?:ho|hai|hain)|(?:तुम |आप )?(?:क्या क्या|क्या) (?:कर सकत\\S*|करते|कर लेते) (?:हो|है|हैं)"),
        Regex("(?:nee |neenga |unnala |ungalala )?enna(?: enna)? (?:pann?a mudiyum|pannuv\\S*|seiv\\S*|seiya mudiyum)|(?:நீ |நீங்க |உன்னால |உங்களால )?என்ன(?: என்ன)? (?:பண்ண முடியும்|செய்ய முடியும்|பண்ணுவ\\S*|செய்வ\\S*)"),
    )

    private fun abilities(input: String): Command? {
        val said = SpokenWords.split(input).joinToString(" ").removePrefix("hey ").removePrefix("chintu ").removeSuffix(" chintu")
        return PhoneCommand.Abilities.takeIf { WHAT_CAN_YOU.any { it.matches(said) } }
    }

    /** What is left once the time words are taken out. */
    private fun rest(hits: List<Hit>, time: SpokenTime) = hits.filter { it.from !in time.used }

    private fun alarm(words: List<String>, hits: List<Hit>, means: Set<W>, now: LocalDateTime): Command? {
        val time = SpokenTime.find(hits, words, loose = true)
        val rest = rest(hits, time)
        val left = rest.map { it.w }.toSet()
        if (W.SNOOZE in means) return PhoneCommand.SnoozeAlarm.takeIf { left - QUIET - setOf(W.SNOOZE, W.ALARM, W.NUM, W.MINUTE, W.ON, W.SET) == emptySet<W>() }
        val plain = left - QUIET - setOf(W.ALARM, W.WAKE)
        if (W.ALARM in means && !time.hasAny && plain == setOf(W.NOT) && words.any { it in UNWANTED }) return PhoneCommand.DismissAlarm()
        // "Alarm beda" wants it gone; "don't wake me" is not an order to set one.
        if (W.NOT in left || W.ASK in left && !time.hasTime && W.SHOW !in left) {
            return if (W.ALARM in means && plain - setOf(W.ASK, W.WHAT, W.NEXT, W.TIME) == emptySet<W>()) PhoneCommand.Tell(PhoneFact.NEXT_ALARM) else null
        }
        if (W.WAKE !in means) {
            if (plain.isNotEmpty() && (plain - setOf(W.SHOW, W.WHAT, W.OPEN)).isEmpty() && !time.hasTime) return PhoneCommand.ShowAlarms
            if (W.NEXT in plain && (plain - setOf(W.NEXT, W.WHAT, W.TIME, W.SHOW)).isEmpty() && !time.hasTime) return PhoneCommand.Tell(PhoneFact.NEXT_ALARM)
            if (plain.any { it in STOPS } && (plain - STOPS - setOf(W.NEXT)).isEmpty()) {
                // Only the clock app can clear several, so "all alarms" shows them.
                if (words.any { it in ALL }) return PhoneCommand.ShowAlarms
                val at = if (time.hasTime) time.moment(now, TimeFor.ALARM) ?: return null else null
                return PhoneCommand.DismissAlarm(at?.toLocalTime())
            }
        }
        val unknown = rest.filter { it.w !in QUIET && it.w !in STARTS && it.w != W.ALARM && it.w != W.WAKE }
        val at = time.moment(now, if (W.WAKE in means) TimeFor.WAKING else TimeFor.ALARM)
        if (time.hasTime && at == null) return null
        if (unknown.isEmpty()) return PhoneCommand.SetAlarm(at, time.days)
        // What is left may be the alarm's name: "alarm at 6 for the gym".
        val together = unknown.last().to - unknown.first().from
        if (at == null || W.ALARM !in means || together > 5) return null
        if (unknown.any { it.w == W.OFF || it.w == W.CANCEL || it.w == W.ASK || it.w == W.WHAT || it.w == W.SHOW }) return null
        if (words.getOrNull(unknown.first().from - 1) !in NAMING && words[unknown.first().from] !in NAMING) return null
        val label = words.subList(unknown.first().from, unknown.last().to).joinToString(" ")
        return PhoneCommand.SetAlarm(at, time.days, label.removePrefix("called ").removePrefix("named "))
    }

    private val UNWANTED = setOf("beda", "ಬೇಡ", "vaddu", "వద్దు", "vendam", "வேண்டாம்", "nahi", "नहीं")
    private val NAMING = setOf("for", "to", "called", "named", "my")

    private fun timer(words: List<String>, hits: List<Hit>, means: Set<W>): Command? {
        val time = SpokenTime.find(hits, words, loose = false)
        val plain = rest(hits, time).map { it.w }.toSet() - QUIET - setOf(W.TIMER)
        if (time.length == null && plain.isNotEmpty() && (plain - STOPS - setOf(W.SHOW, W.WHAT, W.OPEN)).isEmpty()) return PhoneCommand.ShowTimers
        if ((plain - STARTS).isNotEmpty()) return null
        if (time.hasAny && time.length == null) return null
        return PhoneCommand.SetTimer(time.length?.takeIf { it in 1..86_400 } ?: if (time.length == null) null else return null)
    }

    private val ALL = setOf("all", "every", "everything", "ella", "yella", "ಎಲ್ಲಾ", "ಎಲ್ಲ", "anni", "అన్ని", "sab", "saare", "sabhi", "सब", "सभी", "सारे", "ellaa", "எல்லா")
    // Small words around a reminder's text that are not part of it.
    private val AROUND = setOf(W.FILL, W.AT, W.IN, W.TO, W.SET, W.ON, W.REMIND, W.REMINDER)
    private val LEAD = setOf("can", "could", "will", "would", "you", "to", "that", "about", "for", "of", "me", "a", "the", "nanage", "nange", "naaku", "naku", "mujhe", "enakku", "ನನಗೆ", "ನಂಗೆ", "నాకు", "मुझे", "எனக்கு", "ki", "saying", "please", "chintu", "hey", "my")
    private val TAIL = setOf("to", "at", "on", "for", "ki", "ka", "ke", "ko", "anta", "antha", "ani", "nu", "ಅಂತ", "ಎಂದು", "అని", "की", "का", "के", "को", "कि", "னு", "என்று", "please", "chintu", "set", "a", "me", "and")

    private val VERBS = setOf("maadu", "madu", "cheyi", "karo", "karna", "pannu")

    private fun reminder(input: String, words: List<String>, hits: List<Hit>, means: Set<W>, now: LocalDateTime): Command? {
        // "Every hour" would need a reminder that never lets go.
        if (hits.zipWithNext().any { (a, b) -> a.w == W.EVERY && b.w in setOf(W.HOUR, W.MINUTE, W.GANTE) }) return Command.Unsupported(NOT_HOURLY)
        val time = SpokenTime.find(hits, words, loose = false)
        val rest = rest(hits, time)
        val left = rest.map { it.w }.toSet()
        if (W.NOT in rest.take(2).map { it.w }) return null
        val asked = hits.firstOrNull { it.w == W.REMIND }
        // "Tell Ravi to remind me" is not for the phone. In the other languages the verb comes last, after the text.
        if (asked != null && words[asked.from] == "remind" && words.getOrNull(asked.from + 1) !in VERBS && rest.any { it.from < asked.from && it.w !in QUIET }) return null
        if (W.REMIND !in means) {
            val plain = left - QUIET - setOf(W.REMINDER)
            val all = words.any { it in ALL }
            if (plain.any { it in STOPS }) {
                val about = rest.filter { it.w == W.UNKNOWN }.map { words[it.from] }.filter { it !in ALL && it !in setOf("about", "called") }
                return PhoneCommand.DropReminder(about.joinToString(" ").ifEmpty { null }).takeIf { about.isNotEmpty() || all || plain.all { w -> w in STOPS } }
            }
            if (plain.isNotEmpty() && (plain - setOf(W.SHOW, W.WHAT, W.ASK, W.OPEN, W.NEXT)).isEmpty() || plain.isEmpty() && "reminders" in words) {
                return PhoneCommand.ShowReminders
            }
        }
        if (asked == null && left.none { it in STARTS }) return null
        // The words left between and around the time, less "remind me to".
        val kept = rest.filter { it.w !in setOf(W.REMIND, W.REMINDER) }.toMutableList()
        while (kept.isNotEmpty() && (kept.first().w == W.SET && W.REMINDER in means || words[kept.first().from] in LEAD)) kept.removeAt(0)
        while (kept.isNotEmpty() && (kept.last().w == W.SET && W.REMINDER in means || words[kept.last().from] in TAIL)) kept.removeAt(kept.lastIndex)
        val text = original(input, kept.flatMap { it.from until it.to }, words)
        if (time.hasAny && time.moment(now, TimeFor.PLAN) == null && time.hasTime) return null
        return PhoneCommand.Remind(text.ifEmpty { null }, time.moment(now, TimeFor.PLAN), time.days)
    }

    /** The chosen words as they were written, with their capitals. */
    private fun original(input: String, chosen: List<Int>, words: List<String>): String {
        val written = input.trim().split(Regex("\\s+")).map { it.trim('.', ',', '!', '?', '।', '"') }.filter { it.isNotEmpty() }
        val same = written.size == words.size
        return chosen.joinToString(" ") { if (same) written[it] else words[it] }.replaceFirstChar { it.uppercase() }
    }

    /** "Schedule a meeting with Ravi tomorrow at 5", "put dinner on my calendar on Friday at 8". */
    private fun event(input: String, words: List<String>, hits: List<Hit>, now: LocalDateTime): Command? {
        val time = SpokenTime.find(hits, words, loose = false)
        val at = time.moment(now, TimeFor.PLAN) ?: return null
        // The calendar form has room for repeats; a rule would only half do it.
        if (!time.hasTime || time.days.isNotEmpty()) return null
        val rest = rest(hits, time).filter { it.w !in STARTS && words[it.from] !in setOf("put", "book", "calendar") }.toMutableList()
        if (rest.any { it.w == W.NOT || it.w == W.ASK || it.w == W.WHAT || it.w == W.CANCEL }) return null
        while (rest.isNotEmpty() && words[rest.first().from] in LEAD) rest.removeAt(0)
        while (rest.isNotEmpty() && words[rest.last().from] in TAIL + "my" + "in") rest.removeAt(rest.lastIndex)
        val title = original(input, rest.flatMap { it.from until it.to }, words)
        return Command.AddEvent(title.ifEmpty { "Event" }, at, 60)
    }

    /** The answer to "what time?" or "how long?": only a time, nothing else. */
    fun time(input: String, now: LocalDateTime, plan: Boolean): Pair<LocalDateTime, Set<java.time.DayOfWeek>>? {
        val words = SpokenWords.split(input)
        val hits = SpokenWords.read(words)
        val time = SpokenTime.find(hits, words, loose = true)
        if (rest(hits, time).any { it.w !in QUIET && it.w !in STARTS }) return null
        return time.moment(now, if (plan) TimeFor.PLAN else TimeFor.ALARM)?.let { it to time.days }
    }

    fun length(input: String): Long? {
        val words = SpokenWords.split(input)
        val hits = SpokenWords.read(words)
        // A bare "ten" means minutes.
        hits.filter { it.w !in QUIET }.singleOrNull()?.takeIf { it.w == W.NUM }?.let { return (it.n * 60).toLong().takeIf { s -> s in 1..86_400 } }
        val time = SpokenTime.find(hits + Hit(W.TIMER, 0.0, words.size, words.size + 1), words + "timer", loose = false)
        if (rest(hits, time).any { it.w !in QUIET && it.w !in STARTS }) return null
        return time.length?.takeIf { it in 1..86_400 }
    }

    /** Everything whose words are all known: switches, volume, brightness, camera, questions about the phone. */
    private fun simple(hits: List<Hit>, means: Set<W>): Command? {
        if (W.UNKNOWN in means || W.NOT in means) return null
        val said = means - QUIET
        if (W.PHONE in means && (said == setOf(W.OFF) || said == setOf(W.RESTART))) return Command.Unsupported(NO_POWER)
        if (W.SCREENSHOT in said && only(said, W.SCREENSHOT, W.TAKE, W.SET)) return Command.Unsupported(NO_SCREENSHOT)
        if (W.LOCK in said && only(said, W.LOCK, W.SCREEN) && (W.PHONE in means || W.SCREEN in said)) return Command.Unsupported(NO_LOCK)
        if (hits.size == 1 && said == setOf(W.CANCEL)) return Command.Control(MediaControl.PAUSE)
        fun only(vararg allowed: W) = (said - allowed.toSet()).isEmpty()
        val number = hits.filter { it.w == W.NUM }
        val on = said.any { it in STARTS }
        val off = W.OFF in said || W.CANCEL in said
        if (number.size > 1) return null

        if (W.SETTINGS in said) {
            val about = said - setOf(W.SETTINGS, W.OPEN, W.SHOW, W.TAKE)
            if (about.isEmpty()) return PhoneCommand.OpenSettings(SettingsPage.ALL)
            return about.singleOrNull()?.let { PAGES[it] }?.let { PhoneCommand.OpenSettings(it) }
        }

        if (W.BRIGHTNESS in said || W.BRIGHTER in said || W.DIMMER in said) {
            if (W.AUTO in said) return PhoneCommand.Switch(Gadget.AUTO_BRIGHTNESS, !off).takeIf { only(W.BRIGHTNESS, W.AUTO, W.ON, W.OFF, W.SET, W.SCREEN) }
            return level(said, number, setOf(W.BRIGHTNESS, W.SCREEN, W.BRIGHTER, W.DIMMER), W.BRIGHTER, W.DIMMER)?.let { PhoneCommand.Brightness(it) }
        }

        if (W.HOTSPOT !in said && GADGETS.keys.count { it in said } > 1 && (on || off) && only(said - GADGETS.keys, W.ON, W.OFF, W.SET, W.CANCEL)) {
            return Command.Unsupported(ONE_AT_A_TIME)
        }
        // "Wi-Fi hotspot" and "data saver" style names hold a second switch's word.
        GADGETS.entries.filter { it.key in said }.let { all -> if (W.HOTSPOT in said) all.filter { it.key == W.HOTSPOT } else all }.singleOrNull()?.let { (word, gadget) ->
            val rest = said - word - if (word == W.HOTSPOT) setOf(W.WIFI, W.DATA) else emptySet()
            if (W.ASK in rest) return PhoneCommand.IsOn(gadget).takeIf { (rest - setOf(W.ASK, W.ON, W.OFF, W.SHOW, W.WHAT)).isEmpty() }
            if (gadget == Gadget.ROTATE && W.SCREEN in rest || rest == setOf(W.AUTO)) return PhoneCommand.Switch(gadget, !off)
            if ((rest - setOf(W.ON, W.OFF, W.SET, W.CANCEL, W.OPEN, W.SHOW, W.AUTO)).isNotEmpty() || on && off || number.isNotEmpty()) return null
            return PhoneCommand.Switch(
                gadget,
                when {
                    off -> false
                    on -> true
                    // A bare "torch" can only mean on; a bare "wifi" shows its switch.
                    else -> if (gadget == Gadget.TORCH && W.SHOW !in rest) true else null
                },
            )
        }

        if (W.MUTE in said) {
            if (!only(W.MUTE, W.ON, W.OFF, W.VOLUME, W.RING, W.SET, W.SONG)) return null
            if (W.RING in said || W.PHONE in means && W.VOLUME !in said) return PhoneCommand.Ring(if (off) Ringer.NORMAL else Ringer.SILENT)
            return PhoneCommand.Mute(!off)
        }
        if (W.UNMUTE in said) return PhoneCommand.Mute(false).takeIf { only(W.UNMUTE, W.VOLUME, W.SONG, W.RING) }
        if (W.SILENT in said || W.VIBRATE in said) {
            if (!only(W.SILENT, W.VIBRATE, W.ON, W.OFF, W.SET, W.CANCEL, W.RING, W.VOLUME) || W.SILENT in said && W.VIBRATE in said) return null
            return PhoneCommand.Ring(if (off) Ringer.NORMAL else if (W.VIBRATE in said) Ringer.VIBRATE else Ringer.SILENT)
        }
        if (W.NORMAL in said) return PhoneCommand.Ring(Ringer.NORMAL).takeIf { only(W.NORMAL, W.ON, W.SET, W.RING) && !(said == setOf(W.NORMAL) && W.PHONE !in means && hits[0].to < 2) }
        if (W.VOLUME in said || W.LOUDER in said || W.QUIETER in said) {
            if (W.VOLUME in said && (said - setOf(W.VOLUME, W.OFF, W.CANCEL)).isEmpty() && off) return PhoneCommand.Mute(true)
            if (said == setOf(W.VOLUME, W.ON)) return PhoneCommand.Mute(false)
            val sound = if (W.RING in said) VolumeOf.RING else if (W.ALARM in said) VolumeOf.ALARM else VolumeOf.MEDIA
            return level(said, number, setOf(W.VOLUME, W.LOUDER, W.QUIETER, W.RING, W.ALARM, W.SONG), W.LOUDER, W.QUIETER)
                ?.let { PhoneCommand.Volume(it, sound) }
        }

        if (W.SELFIE in said) return PhoneCommand.Camera(Shot.SELFIE).takeIf { only(W.SELFIE, W.TAKE, W.PHOTO, W.OPEN, W.CAMERA, W.ON) }
        if (W.FRONT in said) return PhoneCommand.Camera(Shot.SELFIE).takeIf { W.CAMERA in said && only(W.FRONT, W.CAMERA, W.OPEN, W.ON, W.TAKE, W.PHOTO) }
        if (W.PHOTO in said) return PhoneCommand.Camera(Shot.PHOTO).takeIf { W.TAKE in said && only(W.PHOTO, W.TAKE, W.CAMERA, W.OPEN) }
        if (W.VIDEO in said) return PhoneCommand.Camera(Shot.VIDEO).takeIf { W.TAKE in said && only(W.VIDEO, W.TAKE, W.CAMERA, W.OPEN, W.ON) }

        val asking = setOf(W.WHAT, W.ASK, W.SHOW)
        if (W.AGENDA in said && (said - asking - setOf(W.AGENDA, W.TODAY, W.TOMORROW, W.NEXT)).isEmpty() && said.size > 1) {
            return Command.Agenda(if (W.NEXT in said) AgendaDay.NEXT else if (W.TOMORROW in said) AgendaDay.TOMORROW else AgendaDay.TODAY)
        }
        if (W.BATTERY in said) return PhoneCommand.Tell(PhoneFact.BATTERY).takeIf { (said - asking - setOf(W.BATTERY, W.PERCENT, W.ON)).isEmpty() }
        if (W.STORAGE in said) return PhoneCommand.Tell(PhoneFact.STORAGE).takeIf { (said - asking - W.STORAGE).isEmpty() }
        if (said == setOf(W.TODAY, W.WHAT, W.DAILY)) return PhoneCommand.Tell(PhoneFact.DATE)
        if (W.DATE in said) {
            val rest = said - asking - setOf(W.DATE, W.TODAY, W.DAILY)
            return PhoneCommand.Tell(PhoneFact.DATE).takeIf { rest.isEmpty() && (hits.size > 1 || hits[0].to > 1) }
        }
        if (W.TIME in said) return PhoneCommand.Tell(PhoneFact.TIME).takeIf { (said - asking - setOf(W.TIME, W.GANTE, W.TODAY)).isEmpty() }
        if (said == setOf(W.GANTE, W.WHAT) || said == setOf(W.OCLOCK, W.WHAT) || said == setOf(W.OCLOCK, W.WHAT, W.TIME)) return PhoneCommand.Tell(PhoneFact.TIME)

        if (W.SONG in said || W.RESUME in said || said.size == 1 || W.PLAY in said) {
            // Playing something new is the older rules' job.
            if (W.NEXT in said) return Command.Control(MediaControl.NEXT).takeIf { only(W.SONG, W.NEXT, W.ON, W.SET, W.PLAY) }
            if (W.PREVIOUS in said) return Command.Control(MediaControl.PREVIOUS).takeIf { only(W.SONG, W.PREVIOUS, W.ON, W.SET, W.PLAY) }
            if (off && W.SONG in said) return Command.Control(MediaControl.PAUSE).takeIf { only(W.SONG, W.OFF, W.CANCEL) }
            if (on && W.SONG in said) return Command.PlayMusic(null).takeIf { only(W.SONG, W.ON, W.SET) }
            if (W.RESUME in said) return Command.Control(MediaControl.PLAY).takeIf { only(W.SONG, W.RESUME) }
        }
        return null
    }

    private fun level(said: Set<W>, number: List<Hit>, about: Set<W>, more: W, less: W): Level? {
        if ((said - about - setOf(W.LOUDER, W.QUIETER, W.UP, W.DOWN, W.MAX, W.MIN, W.SET, W.ON, W.PERCENT, W.NUM, W.HALF, W.VERY)).isNotEmpty()) return null
        val much = W.UP in said || more in said || W.LOUDER in said
        val little = W.DOWN in said || less in said || W.QUIETER in said
        // "Sound tumba jaasti" says there is too much of it, so it goes the other way.
        val turned = W.VERY in said && (W.UP in said || W.DOWN in said)
        val up = if (turned) little else much
        val down = if (turned) much else little
        return when {
            up && down -> null
            number.isNotEmpty() -> number[0].n.takeIf { it in 0.0..100.0 }?.let { Level(Move.SET, it.toInt()) }
            W.HALF in said -> Level(Move.SET, 50)
            W.MAX in said -> Level(Move.MAX)
            W.MIN in said -> Level(Move.MIN)
            up -> Level(Move.UP)
            down -> Level(Move.DOWN)
            else -> null
        }
    }
}
