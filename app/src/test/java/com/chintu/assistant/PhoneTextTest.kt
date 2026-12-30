package com.chintu.assistant

import com.chintu.assistant.core.Ability
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.Gadget
import com.chintu.assistant.core.Language
import com.chintu.assistant.core.Level
import com.chintu.assistant.core.Move
import com.chintu.assistant.core.PhoneSpeech
import com.chintu.assistant.core.PhoneText
import com.chintu.assistant.core.Phrases
import com.chintu.assistant.core.Reminder
import com.chintu.assistant.core.ReminderText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime

class PhoneTextTest {
    private val now = LocalDateTime.of(2026, 12, 30, 21, 10)
    private val others = listOf(Language.KANNADA, Language.TELUGU, Language.HINDI, Language.TAMIL)

    @Test fun `times are said plainly`() {
        assertEquals("tomorrow at 6:00 AM", PhoneText.moment(LocalDateTime.of(2026, 12, 31, 6, 0), now))
        assertEquals("on Friday at 6:30 PM", PhoneText.moment(LocalDateTime.of(2027, 1, 1, 18, 30), now))
        assertEquals("on 15 January at 9:00 AM", PhoneText.moment(LocalDateTime.of(2027, 1, 15, 9, 0), now))
        assertEquals("every day at 6:00 AM", PhoneText.moment(LocalDateTime.of(2026, 12, 31, 6, 0), now, DayOfWeek.entries.toSet()))
        assertEquals("1 hour 30 minutes", PhoneText.length(5400))
    }

    @Test fun `the same times in the other languages`() {
        val line = Phrases.of("Alarm set for tomorrow at 6:00 AM.", Language.KANNADA)!!
        assertEquals("naale beligge 6 gantege alarm ittiddini.", line.shown)
        assertEquals("ನಾಳೆ ಬೆಳಿಗ್ಗೆ 6 ಗಂಟೆಗೆ ಅಲಾರ್ಮ್ ಇಟ್ಟಿದ್ದೀನಿ.", line.spoken)
        assertEquals("kal subah 6:30 baje ka alarm laga diya.", Phrases.of("Alarm set for tomorrow at 6:30 AM.", Language.HINDI)!!.shown)
        assertEquals("repu udayam 6 gantalaki alarm pettanu.", Phrases.of("Alarm set for tomorrow at 6:00 AM.", Language.TELUGU)!!.shown)
        assertEquals("naalaikku kaalai 6 manikku alarm vechutten.", Phrases.of("Alarm set for tomorrow at 6:00 AM.", Language.TAMIL)!!.shown)
        assertEquals("ಸರಿ, ಇವತ್ತು ರಾತ್ರಿ 10 ಗಂಟೆಗೆ ನೆನಪಿಸ್ತೀನಿ: Call Ravi.", Phrases.of("Okay, I'll remind you today at 10:00 PM: Call Ravi.", Language.KANNADA)!!.spoken)
    }

    /** Every line the phone functions can answer with; see PhoneControl. */
    private val lines = listOf(
        "Alarm set for today at 10:00 PM.", "I asked your clock app for an alarm today at 10:00 PM, but I can't see it set. Say show alarms to check.",
        "I asked your clock app for an alarm today at 10:00 PM.", "What time?", "How long?", "When?", "Here are your alarms.", "Here are your timers. You can stop them there.",
        "That alarm is off now.", "I asked your clock app to stop the alarm.", "I asked your clock app to snooze.", "Starting a timer for 10 minutes.", "No clock app here can do that.",
        "The clock app only takes alarms up to a day ahead. Shall I remind you on Friday at 6:00 AM instead?", "No alarm is set.", "Your next alarm is tomorrow at 6:00 AM.",
        "What should I remind you about?", "Okay, I'll remind you every Monday, Friday at 6:00 AM: Gym.", "No reminders.", "One reminder: Gym, tomorrow at 6:00 AM.", "2 reminders: a, today at 9:00 PM; b, today at 10:00 PM.",
        "Delete the reminder Gym, yes or no?", "Delete all 3 reminders, yes or no?", "Deleted.", "Okay, kept.", "I found no reminder about gym.",
        "Do not disturb is still on, because something else turned it on.", "This phone has no torch.", "The torch won't change right now. The camera may be using it.",
        "Volume 50%.", "Ring volume 50%.", "Alarm volume 50%.", "The phone won't let me change that sound.", "Muted.", "Sound is back on.", "The phone is on silent.", "The phone is on vibrate.", "The phone will ring.", "Brightness 40%.",
        "Opening battery settings", "This phone has no page for that. Opening Settings.", "Here's App info for Maps. Uninstall, Force stop and Permissions are there for you to tap.",
        "The camera is open. Tap the shutter.", "The camera is open. Switch to the front one if it isn't already, and tap the shutter.", "The video camera is open. Tap record.",
        "Opening directions to Majestic", "Searching for cricket", "Opening github.com", "No app here can open that.", "Battery is at 57%.", "Battery is at 57% and charging.", "It's 9:10 PM.", "Today is Wednesday, 30 December.",
        "41 GB free out of 128 GB.", "Here's what I can do. Tap one to try it.", "Added to your calendar, tomorrow at 6:00 PM: Dinner.", "Check it and tap save.", "Here's your home screen.", PhoneSpeech.NO_POWER, PhoneSpeech.NO_SCREENSHOT, PhoneSpeech.NO_LOCK, PhoneSpeech.NOT_HOURLY, PhoneSpeech.ONE_AT_A_TIME,
        "Tap Allow to turn Bluetooth on. Android wants your tap for this one.", "Tap Allow to turn Bluetooth off. Android wants your tap for this one.",
        "To ask you about Bluetooth with one tap, Android wants you to allow nearby devices for Chintu once.",
        "Paused", "Resuming", "Next", "Previous",
        "To set your phone's brightness and rotation, Android needs you to switch on \"Allow modifying system settings\" for Chintu once. Then come back.",
        "To use silent and Do not disturb, Android needs you to switch Chintu on in this list once. Then come back.", "Reminders show as notifications, so Android asks if Chintu may show them.",
        "To remind you on the minute, Android needs you to allow exact alarms for Chintu once. Then come back.", "To put this in your calendar by itself, Android asks for calendar access.",
        "Okay. I can't do that without it. You can allow it later in Chintu's Setup.",
    ) + Gadget.entries.flatMap { gadget ->
        listOf(
            "is on.", "is off.", "is already on.", "is already off.",
        ).map { "${gadget.label} $it" } + listOf(
            "Tap the ${gadget.label} switch to turn it on. Android wants your tap for this one.", "Tap the ${gadget.label} switch to turn it off. Android wants your tap for this one.",
            "Here's the ${gadget.label} switch.", "Android doesn't tell me if ${gadget.label} is on. Here's its switch.", "I couldn't change ${gadget.label}. Here's its switch.",
        )
    }

    @Test fun `every line has all four languages in both writings`() {
        for (line in lines) for (language in others) {
            val said = Phrases.of(line, language)
            assertTrue("$line in $language", said != null)
            assertFalse(line, "{" in said!!.shown + said.spoken)
            assertEquals("$line in $language", language, Language.ofScript(said.spoken))
            assertEquals("$line in $language", null, Language.ofScript(said.shown))
        }
    }

    @Test fun `every example on the abilities screen works`() {
        val lost = Ability.entries.flatMap { ability -> Language.entries.flatMap { ability.examples(it) } }.distinct()
            .filter { CommandParser.parse(it, now) is Command.Unknown }
        assertEquals(emptyList<String>(), lost)
    }

    @Test fun `brightness follows the phone's slider`() {
        assertEquals(1, PhoneText.brightness(0))
        assertEquals(255, PhoneText.brightness(100))
        for (percent in listOf(0, 10, 30, 50, 60, 80, 100)) assertEquals(percent.toDouble(), PhoneText.brightnessPercent(PhoneText.brightness(percent)).toDouble(), 5.0)
        assertEquals(70, PhoneText.level(Level(Move.UP), 50))
        assertEquals(0, PhoneText.level(Level(Move.DOWN), 10))
        assertEquals(40, PhoneText.level(Level(Move.SET, 40), 90))
    }

    @Test fun `reminders are kept and repeated`() {
        val all = listOf(Reminder(1, "Pay\trent", now, emptySet()), Reminder(2, "ಹಾಲು ತರೋದು", now.plusDays(1), setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)))
        val back = ReminderText.read(ReminderText.write(all))
        assertEquals("Pay rent", back[0].text)
        assertEquals(all[1], back[1])
        assertEquals(emptyList<Reminder>(), ReminderText.read(""))
        assertEquals(listOf(back[0]), ReminderText.about(back, "rent"))
        // Wednesday 21:10, so the next Friday is the 1st, and a phone that was off for a week catches up.
        assertEquals(LocalDateTime.of(2027, 1, 1, 21, 10), PhoneText.next(now, setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), now))
        assertEquals(LocalDateTime.of(2027, 1, 8, 21, 10), PhoneText.next(now, setOf(DayOfWeek.FRIDAY), now.plusDays(3)))
        assertEquals(null, PhoneText.next(now, emptySet(), now))
    }
}
