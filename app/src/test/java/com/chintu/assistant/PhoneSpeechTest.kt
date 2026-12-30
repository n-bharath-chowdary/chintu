package com.chintu.assistant

import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.Gadget
import com.chintu.assistant.core.Level
import com.chintu.assistant.core.MediaControl
import com.chintu.assistant.core.Move
import com.chintu.assistant.core.PhoneCommand
import com.chintu.assistant.core.PhoneFact
import com.chintu.assistant.core.PhoneSpeech
import com.chintu.assistant.core.Ringer
import com.chintu.assistant.core.SearchIn
import com.chintu.assistant.core.SettingsPage
import com.chintu.assistant.core.Shot
import com.chintu.assistant.core.VolumeOf
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.nullValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ErrorCollector
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

class PhoneSpeechTest {
    /** Every phrase is tried, so one failure does not hide the rest. */
    @get:Rule val all = ErrorCollector()
    /** A Wednesday, 9:10 in the evening. */
    private val now = LocalDateTime.of(2026, 12, 30, 21, 10)
    private fun parse(said: String, at: LocalDateTime = now) = CommandParser.parse(said, at)

    private fun same(expected: Command, vararg said: String) = said.forEach { all.checkThat(it, parse(it), equalTo(expected)) }

    private fun alarm(expected: String, vararg said: String, at: LocalDateTime = now) = said.forEach {
        val found = parse(it, at)
        all.checkThat<Any>(it, (found as? PhoneCommand.SetAlarm)?.at ?: found, equalTo(LocalDateTime.parse(expected)))
    }

    @Test fun `alarms in English, however they are asked for`() {
        alarm(
            "2026-12-31T06:00", "set alarm for 6 am", "Set an alarm at 6", "wake me at six", "wake me up at 6 o'clock", "alarm 6 AM",
            "Hey Chintu, please set an alarm for 6 a.m.", "wake me six", "alarm for tomorrow morning 6", "set the alarm to 6:00 am tomorrow",
            "can you wake me up at six in the morning", "Set alarm 6am.", "wake me tomorrow at 6",
        )
        alarm("2026-12-31T06:30", "alarm at 6:30", "wake me at half past six", "set an alarm for six thirty", "alarm for 6.30 am", "set alarm 630 am")
        alarm("2026-12-31T05:45", "wake me at quarter to six")
        alarm("2026-12-30T22:00", "alarm at 10", "alarm at 10 pm", "alarm at 10 tonight")
        alarm("2026-12-31T00:00", "alarm at midnight")
        alarm("2026-12-30T21:40", "wake me in 30 minutes", "alarm in half an hour", "wake me up after 30 minutes", "set an alarm for 30 minutes from now")
        alarm("2026-12-31T18:00", "alarm for 6 pm", "alarm at 18:00")
        // In the daytime "wake me at four" is a nap; "wake me at six" is still tomorrow.
        alarm("2026-12-30T16:00", "wake me at 4", at = now.withHour(14))
        alarm("2026-12-31T06:00", "wake me at six", at = now.withHour(10))
    }

    @Test fun `alarms in Kannada, Telugu, Hindi and Tamil`() {
        alarm(
            "2026-12-31T06:00",
            "ಬೆಳಿಗ್ಗೆ 6 ಗಂಟೆಗೆ ಅಲಾರ್ಮ್ ಇಡು", "ನಾಳೆ ಬೆಳಿಗ್ಗೆ ಆರು ಗಂಟೆಗೆ ಅಲಾರಂ ಹಾಕು", "ಆರು ಗಂಟೆಗೆ ಎಬ್ಬಿಸು", "ಬೆಳಿಗ್ಗೆ ಆರಕ್ಕೆ ಎಬ್ಬಿಸು", "beligge aarakke ebbisu", "ನನ್ನನ್ನು 6 ಗಂಟೆಗೆ ಎಬ್ಬಿಸು", "೬ ಗಂಟೆಗೆ ಅಲಾರ್ಮ್ ಸೆಟ್ ಮಾಡು",
            "beligge 6 gantege alarm idu", "naale beligge aaru gantege alarm haaku", "6 gantege nanna ebbisu", "alarm 6 gantege set maadu",
            "ఉదయం 6 గంటలకు అలారం పెట్టు", "రేపు ఉదయం ఆరు గంటలకు అలారం సెట్ చేయి", "నన్ను 6 గంటలకు లేపు", "repu udayam 6 gantalaku alarm pettu",
            "सुबह 6 बजे अलार्म लगाओ", "कल सुबह छह बजे का अलार्म लगा दो", "मुझे सुबह 6 बजे जगा देना", "subah 6 baje alarm lagao", "mujhe 6 baje jaga do",
            "காலை 6 மணிக்கு அலாரம் வை", "நாளைக்கு காலையில ஆறு மணிக்கு அலாரம் வை", "என்னை 6 மணிக்கு எழுப்பு", "kaalai 6 manikku alarm vai",
        )
        alarm(
            "2026-12-31T06:30",
            "ಬೆಳಿಗ್ಗೆ ಆರೂವರೆಗೆ ಅಲಾರ್ಮ್ ಇಡು", "beligge aaruvarege alarm idu", "ಬೆಳಿಗ್ಗೆ ಆರೂವರೆ ಗಂಟೆಗೆ ಅಲಾರ್ಮ್ ಇಡು", "beligge aaruvare gantege alarm idu", "6 ಗಂಟೆ 30 ನಿಮಿಷಕ್ಕೆ ಅಲಾರ್ಮ್ ಇಡು", "6:30 ಕ್ಕೆ ಅಲಾರ್ಮ್ ಇಡು",
            "ఉదయం ఆరున్నరకు అలారం పెట్టు", "सुबह साढ़े छह बजे अलार्म लगाओ", "subah saadhe che baje alarm laga do", "காலை ஆறரை மணிக்கு அலாரம் வை",
        )
        alarm("2026-12-31T18:00", "ಸಂಜೆ 6 ಗಂಟೆಗೆ ಅಲಾರ್ಮ್ ಇಡು", "సాయంత్రం 6 గంటలకు అలారం పెట్టు", "शाम 6 बजे अलार्म लगाओ", "மாலை 6 மணிக்கு அலாரம் வை")
        same(PhoneCommand.SetAlarm(null), "set alarm", "Set an alarm", "ಅಲಾರ್ಮ್ ಇಡು", "ಅಲಾರ್ಮ್ ಹಾಕು", "alarm idu", "అలారం పెట్టు", "अलार्म लगाओ", "அலாரம் வை")
    }

    @Test fun `repeating and named alarms`() {
        fun days(said: String) = ((parse(said) as? PhoneCommand.SetAlarm) ?: error(said)).let { it.at!!.toLocalTime() to it.days }
        assertEquals(LocalTime.of(6, 0) to DayOfWeek.entries.toSet(), days("wake me every day at 6"))
        assertEquals(LocalTime.of(6, 0) to DayOfWeek.entries.toSet(), days("every morning at 6 set alarm"))
        assertEquals(LocalTime.of(7, 0) to DayOfWeek.entries.take(5).toSet(), days("alarm for 7 on weekdays"))
        assertEquals(LocalTime.of(7, 0) to setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), days("alarm every monday and thursday at 7 am"))
        assertEquals(LocalTime.of(6, 0) to DayOfWeek.entries.toSet(), days("ಪ್ರತಿದಿನ ಬೆಳಿಗ್ಗೆ 6 ಗಂಟೆಗೆ ಅಲಾರ್ಮ್ ಇಡು"))
        assertEquals("gym", (parse("set an alarm at 6 am for gym") as PhoneCommand.SetAlarm).label)
        assertEquals("take medicine", (parse("alarm at 9 pm to take medicine") as PhoneCommand.SetAlarm).label)
    }

    @Test fun `showing and stopping alarms`() {
        same(PhoneCommand.ShowAlarms, "show my alarms", "what alarms do I have", "ಅಲಾರ್ಮ್ ತೋರಿಸು", "अलार्म दिखाओ", "cancel all my alarms")
        same(PhoneCommand.DismissAlarm(), "cancel the alarm", "stop the alarm", "turn off alarm", "ಅಲಾರ್ಮ್ ಆಫ್ ಮಾಡು", "అలారం ఆపు", "अलार्म बंद करो", "அலாரம் நிறுத்து", "dismiss my next alarm")
        same(PhoneCommand.DismissAlarm(LocalTime.of(6, 0)), "cancel my 6 am alarm", "ಬೆಳಿಗ್ಗೆ 6 ಗಂಟೆ ಅಲಾರ್ಮ್ ಕ್ಯಾನ್ಸಲ್ ಮಾಡು")
        same(PhoneCommand.SnoozeAlarm, "snooze", "snooze the alarm", "ಅಲಾರ್ಮ್ ಸ್ನೂಜ್ ಮಾಡು")
        same(PhoneCommand.Tell(PhoneFact.NEXT_ALARM), "when is my next alarm", "next alarm")
    }

    @Test fun timers() {
        same(
            PhoneCommand.SetTimer(600), "set a timer for 10 minutes", "10 minute timer", "timer 10 mins", "start a ten minute timer",
            "10 ನಿಮಿಷ ಟೈಮರ್ ಇಡು", "ಹತ್ತು ನಿಮಿಷಕ್ಕೆ ಟೈಮರ್ ಹಾಕು", "hattu nimisha timer idu", "10 నిమిషాలకు టైమర్ పెట్టు", "10 मिनट का टाइमर लगाओ", "10 நிமிஷம் டைமர் வை",
        )
        same(PhoneCommand.SetTimer(5400), "timer for 1 hour 30 minutes", "timer for an hour and a half", "one and a half hour timer".replace("one and a half", "1.5"))
        same(PhoneCommand.SetTimer(3600), "timer for an hour", "1 ಗಂಟೆ ಟೈಮರ್ ಇಡು", "एक घंटे का टाइमर लगाओ")
        same(PhoneCommand.SetTimer(1800), "half an hour timer", "ardha gante timer idu")
        same(PhoneCommand.SetTimer(30), "timer 30 seconds")
        same(PhoneCommand.SetTimer(null), "set a timer", "ಟೈಮರ್ ಇಡು")
        same(PhoneCommand.ShowTimers, "show timers", "stop the timer", "cancel timer", "ಟೈಮರ್ ನಿಲ್ಲಿಸು")
    }

    @Test fun reminders() {
        fun remind(at: String?, text: String?, vararg said: String) = said.forEach {
            all.checkThat<Command>(it, parse(it), equalTo(PhoneCommand.Remind(text, at?.let(LocalDateTime::parse))))
        }
        remind("2026-12-31T17:00", "Call Ravi", "remind me to call Ravi tomorrow at 5", "remind me tomorrow at 5 pm to call Ravi", "tomorrow at 5 remind me to call Ravi", "set a reminder to call Ravi tomorrow at 5 pm", "Remind me at 5 pm to call Ravi")
        remind("2026-12-30T21:30", "Take the food out", "remind me in 20 minutes to take the food out", "remind me to take the food out in 20 minutes", "remind me to take the food out after 20 minutes")
        remind("2026-12-31T09:00", "Buy 2 eggs", "remind me tomorrow to buy 2 eggs", "remind me to buy 2 eggs tomorrow morning")
        remind(null, "Pay rent", "remind me to pay rent")
        remind(null, null, "remind me", "set a reminder", "ರಿಮೈಂಡರ್ ಇಡು")
        remind("2026-12-31T09:00", "ಹಾಲು ತರೋದು", "ನಾಳೆ ಬೆಳಿಗ್ಗೆ 9 ಗಂಟೆಗೆ ಹಾಲು ತರೋದು ನೆನಪಿಸು", "ನನಗೆ ನಾಳೆ 9 ಗಂಟೆಗೆ ಹಾಲು ತರೋದು ನೆನಪು ಮಾಡು")
        remind("2026-12-31T09:00", "Haalu tarodu", "naale beligge 9 gantege haalu tarodu nenapisu")
        remind("2026-12-31T09:00", "పాలు తేవడం", "రేపు ఉదయం 9 గంటలకు పాలు తేవడం గుర్తు చేయి")
        remind("2026-12-31T09:00", "दूध लाना", "मुझे कल सुबह 9 बजे दूध लाना याद दिलाना")
        remind("2026-12-31T09:00", "Doodh lana", "mujhe kal subah 9 baje doodh lana yaad dilana")
        remind("2026-12-31T09:00", "பால் வாங்க", "நாளைக்கு காலை 9 மணிக்கு பால் வாங்க ஞாபகப்படுத்து")
        remind("2027-01-01T18:00", "Pay rent", "remind me on friday evening to pay rent")
        remind("2027-01-05T09:00", "Pay rent", "remind me on january 5 to pay rent", "remind me to pay rent on 5th january")
        val daily = parse("remind me to take tablets every day at 9 pm") as PhoneCommand.Remind
        assertEquals("Take tablets" to 7, daily.text to daily.days.size)
        same(PhoneCommand.ShowReminders, "what are my reminders", "show my reminders", "ರಿಮೈಂಡರ್ ತೋರಿಸು", "my reminders")
        same(PhoneCommand.DropReminder("ravi"), "delete the reminder about Ravi")
        same(PhoneCommand.DropReminder(null), "delete all my reminders", "cancel my reminder")
    }

    @Test fun events() {
        fun event(title: String, at: String, vararg said: String) = same(Command.AddEvent(title, LocalDateTime.parse(at), 60), *said)
        event("Meeting with Ravi", "2026-12-31T17:00", "schedule a meeting with Ravi tomorrow at 5", "add a meeting with Ravi tomorrow at 5 pm")
        event("Dinner", "2027-01-01T20:00", "put dinner on my calendar on friday at 8 pm", "add dinner to my calendar friday at 8 pm")
        event("Meeting", "2026-12-31T17:00", "add meeting tomorrow at 5")
        event("ಮೀಟಿಂಗ್", "2026-12-31T17:00", "ನಾಳೆ ಸಂಜೆ 5 ಗಂಟೆಗೆ ಮೀಟಿಂಗ್ ಹಾಕು")
    }

    @Test fun `switches in every language`() {
        fun off(gadget: Gadget, vararg said: String) = same(PhoneCommand.Switch(gadget, false), *said)
        fun on(gadget: Gadget, vararg said: String) = same(PhoneCommand.Switch(gadget, true), *said)
        off(
            Gadget.WIFI, "switch off Wi-Fi", "turn off the wifi", "turn wifi off", "Wi-Fi off", "disable wifi please", "ವೈಫೈ ಆಫ್ ಮಾಡು", "wifi off maadu", "ವೈ-ಫೈ ಬಂದ್ ಮಾಡು",
            "వైఫై ఆఫ్ చేయి", "వైఫై ఆపు", "वाईफाई बंद करो", "wifi band karo", "வைஃபை ஆஃப் பண்ணு", "வைஃபை அணை",
        )
        on(Gadget.BLUETOOTH, "turn on bluetooth", "switch the bluetooth on", "ಬ್ಲೂಟೂತ್ ಆನ್ ಮಾಡು", "బ్లూటూత్ ఆన్ చేయి", "ब्लूटूथ चालू करो", "ப்ளூடூத் ஆன் பண்ணு", "bluetooth chalu karo")
        on(Gadget.TORCH, "torch", "torch on", "switch on the flashlight", "turn on the light", "ಟಾರ್ಚ್ ಹಾಕು", "ಟಾರ್ಚ್ ಆನ್ ಮಾಡಿ", "torch haaku", "టార్చ్ ఆన్ చెయ్యి", "टॉर्च जलाओ", "டார்ச் போடு")
        off(Gadget.TORCH, "torch off", "turn off the torch", "ಟಾರ್ಚ್ ಆರಿಸು", "ಲೈಟ್ ಆಫ್ ಮಾಡು", "టార్చ్ ఆపు", "टॉर्च बंद करो", "டார்ச் அணை")
        off(Gadget.MOBILE_DATA, "turn off mobile data", "ಮೊಬೈಲ್ ಡೇಟಾ ಆಫ್ ಮಾಡು", "डाटा बंद करो", "switch off internet")
        on(Gadget.HOTSPOT, "turn on hotspot", "ಹಾಟ್‌ಸ್ಪಾಟ್ ಆನ್ ಮಾಡು", "हॉटस्पॉट चालू करो")
        on(Gadget.AIRPLANE, "turn on airplane mode", "flight mode on", "ಏರೋಪ್ಲೇನ್ ಮೋಡ್ ಆನ್ ಮಾಡು", "एयरप्लेन मोड ऑन करो")
        on(Gadget.LOCATION, "turn on location", "gps on", "ಲೊಕೇಶನ್ ಆನ್ ಮಾಡು")
        on(Gadget.DND, "turn on do not disturb", "dnd on", "enable do not disturb mode", "ಡು ನಾಟ್ ಡಿಸ್ಟರ್ಬ್ ಆನ್ ಮಾಡು")
        off(Gadget.ROTATE, "turn off auto rotate", "auto-rotate off", "ಆಟೋ ರೊಟೇಟ್ ಆಫ್ ಮಾಡು")
        on(Gadget.BATTERY_SAVER, "turn on battery saver", "ಬ್ಯಾಟರಿ ಸೇವರ್ ಆನ್ ಮಾಡು")
        on(Gadget.AUTO_BRIGHTNESS, "turn on auto brightness")
        same(PhoneCommand.Switch(Gadget.WIFI, null), "wifi", "open wifi")
        same(PhoneCommand.IsOn(Gadget.WIFI), "is wifi on", "is my wi-fi on?", "wifi on hai kya")
    }

    @Test fun `volume, ringer and brightness`() {
        fun volume(level: Level, vararg said: String) = same(PhoneCommand.Volume(level), *said)
        volume(Level(Move.DOWN), "it's too loud", "volume down", "turn down the volume", "turn it down", "lower the volume", "reduce volume", "ಸೌಂಡ್ ಕಮ್ಮಿ ಮಾಡು", "volume kammi maadu", "వాల్యూమ్ తగ్గించు", "आवाज़ कम करो", "awaaz kam karo", "சத்தம் குறை", "சவுண்ட் கம்மி பண்ணு")
        volume(Level(Move.UP), "louder", "I can't hear", "increase the volume", "volume up", "ವಾಲ್ಯೂಮ್ ಜಾಸ್ತಿ ಮಾಡು", "సౌండ్ పెంచు", "आवाज़ बढ़ाओ", "வால்யூம் கூட்டு")
        volume(Level(Move.SET, 50), "set volume to 50", "volume 50%", "volume 50 percent", "half volume", "ವಾಲ್ಯೂಮ್ 50 ಮಾಡು")
        volume(Level(Move.MAX), "full volume", "max volume", "ವಾಲ್ಯೂಮ್ ಫುಲ್ ಮಾಡು", "फुल वॉल्यूम")
        same(PhoneCommand.Volume(Level(Move.UP), VolumeOf.RING), "increase the ring volume")
        same(PhoneCommand.Volume(Level(Move.SET, 80), VolumeOf.ALARM), "alarm volume 80")
        same(PhoneCommand.Mute(true), "mute", "ಮ್ಯೂಟ್ ಮಾಡು", "म्यूट करो")
        same(PhoneCommand.Mute(false), "unmute")
        same(PhoneCommand.Ring(Ringer.SILENT), "silent mode", "put my phone on silent", "ಸೈಲೆಂಟ್ ಮಾಡು", "ఫోన్ సైలెంట్ లో పెట్టు", "फोन साइलेंट करो", "mute my phone")
        same(PhoneCommand.Ring(Ringer.VIBRATE), "vibrate", "put the phone on vibrate", "ವೈಬ್ರೇಟ್ ಮೋಡ್", "वाइब्रेट पर लगाओ")
        same(PhoneCommand.Ring(Ringer.NORMAL), "turn off silent mode", "ring mode", "ಸೈಲೆಂಟ್ ಆಫ್ ಮಾಡು")
        same(PhoneCommand.Brightness(Level(Move.UP)), "increase brightness", "screen is too dark", "brighter", "turn up the brightness", "ಬ್ರೈಟ್ನೆಸ್ ಜಾಸ್ತಿ ಮಾಡು", "ब्राइटनेस बढ़ाओ")
        same(PhoneCommand.Brightness(Level(Move.DOWN)), "dim the screen", "it's too bright", "ಬ್ರೈಟ್ನೆಸ್ ಕಡಿಮೆ ಮಾಡು", "బ్రైట్నెస్ తగ్గించు", "பிரைட்னஸ் குறை")
        same(PhoneCommand.Brightness(Level(Move.SET, 40)), "brightness 40", "set brightness to 40 percent")
        same(PhoneCommand.Brightness(Level(Move.MAX)), "full brightness")
    }

    @Test fun `camera, facts and music`() {
        same(PhoneCommand.Camera(Shot.PHOTO), "take a photo", "take a picture", "click a pic", "ಫೋಟೋ ತೆಗಿ", "photo tegi", "ఫోటో తీయి", "फोटो खींचो", "photo kheecho", "போட்டோ எடு", "photo edu")
        same(PhoneCommand.Camera(Shot.SELFIE), "take a selfie", "selfie", "ಸೆಲ್ಫಿ ತೆಗಿ", "सेल्फी लो", "open the front camera")
        same(PhoneCommand.Camera(Shot.VIDEO), "record a video", "take a video", "ವಿಡಿಯೋ ತೆಗಿ", "वीडियो बनाओ")
        same(PhoneCommand.Tell(PhoneFact.BATTERY), "battery", "how much battery is left", "what's my battery percentage", "ಬ್ಯಾಟರಿ ಎಷ್ಟಿದೆ", "battery eshtide", "బ్యాటరీ ఎంత ఉంది", "बैटरी कितनी है", "battery kitni hai", "பேட்டரி எவ்வளவு இருக்கு")
        same(PhoneCommand.Tell(PhoneFact.TIME), "what time is it", "what's the time", "tell me the time", "ಟೈಮ್ ಎಷ್ಟು", "ಗಂಟೆ ಎಷ್ಟು", "gante eshtu", "time eshtu", "టైమ్ ఎంత", "టైం ఎంతైంది", "टाइम क्या हुआ", "कितने बजे हैं", "time kya hua", "டைம் என்ன", "மணி என்ன")
        same(PhoneCommand.Tell(PhoneFact.DATE), "what's the date", "what's today's date", "what day is it today", "ಇವತ್ತು ಯಾವ ದಿನ", "ಇವತ್ತಿನ ದಿನಾಂಕ ಏನು", "ఈ రోజు తేదీ ఎంత", "आज कौन सी तारीख है", "இன்னைக்கு என்ன தேதி")
        same(PhoneCommand.Tell(PhoneFact.STORAGE), "how much storage is left")
        same(Command.Control(MediaControl.NEXT), "ಮುಂದಿನ ಹಾಡು", "next song haaku", "अगला गाना", "తర్వాత పాట", "அடுத்த பாட்டு", "skip this song")
        same(Command.Control(MediaControl.PREVIOUS), "ಹಿಂದಿನ ಹಾಡು", "पिछला गाना")
        same(Command.Control(MediaControl.PAUSE), "ಹಾಡು ನಿಲ್ಲಿಸು", "haadu nillisu", "गाना बंद करो", "పాట ఆపు", "பாட்டு நிறுத்து", "stop the song")
        assertEquals(Command.PlayMusic(null), parse("ಹಾಡು ಹಾಕು"))
    }

    @Test fun `settings, sites, searches and directions`() {
        same(PhoneCommand.OpenSettings(SettingsPage.WIFI), "open wifi settings", "wi-fi settings", "ವೈಫೈ ಸೆಟ್ಟಿಂಗ್ಸ್ ಓಪನ್ ಮಾಡು")
        same(PhoneCommand.OpenSettings(SettingsPage.DISPLAY), "open display settings", "turn on dark mode", "change the wallpaper")
        same(PhoneCommand.OpenSettings(SettingsPage.SECURITY), "open security settings")
        same(PhoneCommand.OpenSettings(SettingsPage.BATTERY), "show me battery settings")
        same(PhoneCommand.OpenSettings(SettingsPage.UPDATE), "check for system updates")
        same(PhoneCommand.OpenSettings(SettingsPage.ALL), "open settings", "ಸೆಟ್ಟಿಂಗ್ಸ್ ಓಪನ್ ಮಾಡು", "सेटिंग्स खोलो")
        same(PhoneCommand.OpenSite("https://github.com"), "open github.com", "go to github dot com")
        same(PhoneCommand.OpenSite("https://irctc.co.in"), "open irctc.co.in")
        same(PhoneCommand.Search("cricket score"), "search for cricket score", "google cricket score", "search the web for cricket score", "cricket score search maadu", "cricket score search karo")
        same(PhoneCommand.Search("ಕ್ರಿಕೆಟ್ ಸ್ಕೋರ್"), "ಕ್ರಿಕೆಟ್ ಸ್ಕೋರ್ ಹುಡುಕು")
        same(PhoneCommand.Search("kannada songs", SearchIn.YOUTUBE), "search kannada songs on youtube", "search youtube for kannada songs", "open youtube and search for kannada songs", "youtube nalli kannada songs search maadu")
        same(PhoneCommand.Search("Signal", SearchIn.PLAY_STORE), "install Signal", "search Signal on play store")
        same(PhoneCommand.Search("petrol pump", SearchIn.MAPS), "find the nearest petrol pump", "petrol pump near me")
        same(PhoneCommand.Directions("Majestic"), "directions to Majestic", "navigate to Majestic", "take me to Majestic", "how do I get to Majestic", "Majestic ge daari torisu", "Majestic ka rasta dikhao", "Majestic ki daari chupinchu", "Majestic ku vazhi kaattu")
        same(PhoneCommand.Directions("ಮೆಜೆಸ್ಟಿಕ್"), "ಮೆಜೆಸ್ಟಿಕ್‌ಗೆ ದಾರಿ ತೋರಿಸು")
        same(PhoneCommand.AppInfo("Instagram"), "uninstall Instagram", "app info for Instagram")
        assertEquals(Command.OpenApp("Google Pay"), parse("open Google Pay"))
        assertEquals(Command.OpenApp("camera"), parse("open camera"))
    }

    @Test fun `asking what it can do`() {
        same(PhoneCommand.Abilities, "what can you do", "What can you do?", "Hey Chintu, what can you do", "help", "ನೀನು ಏನು ಮಾಡ್ತೀಯ", "ನೀವು ಏನೇನು ಮಾಡ್ತೀರಾ", "neenu yenu maadtiya", "నువ్వు ఏం చేయగలవు", "तुम क्या कर सकते हो", "tum kya kya kar sakte ho", "நீ என்ன பண்ணுவ")
    }

    @Test fun `ordinary talk is left alone`() {
        for (said in listOf(
            "tell Ravi the wifi is off", "don't turn off the wifi", "why is my wifi off", "how do I turn off the wifi", "the alarm didn't ring", "don't set an alarm", "I missed my alarm at 6",
            "what is a torch", "is it going to rain tomorrow", "my phone is old", "the light in the kitchen", "how loud is a jet", "why is the battery hot", "ವೈಫೈ ಆಫ್ ಮಾಡಬೇಡ",
            "tell Ravi to remind me at 5", "time flies", "what is the best time to visit Goa", "what's the capital of Peru", "how do I get rich", "wifi password",
        )) {
            all.checkThat(said, PhoneSpeech.parse(said, now), nullValue())
        }
        assertTrue(parse("reply remind me at 5") is Command.ReplyMessage)
        assertTrue(parse("reply the wifi is off") is Command.ReplyMessage)
        assertTrue(parse("remember that the wifi password is on the fridge") is Command.Remember)
        assertTrue(parse("take a note call the bank at 5") is Command.TakeNote)
    }

    @Test fun `loose and impossible things`() {
        same(PhoneCommand.Volume(Level(Move.DOWN)), "ಸೌಂಡ್ ತುಂಬಾ ಜಾಸ್ತಿ ಇದೆ", "sound tumba jaasti ide", "आवाज़ बहुत ज्यादा है")
        same(PhoneCommand.Volume(Level(Move.UP)), "ಸೌಂಡ್ ತುಂಬಾ ಕಡಿಮೆ ಇದೆ")
        same(PhoneCommand.Switch(Gadget.HOTSPOT, true), "turn on wifi hotspot", "turn on mobile hotspot")
        same(PhoneCommand.DismissAlarm(), "alarm beda", "ಅಲಾರ್ಮ್ ಬೇಡ")
        same(PhoneCommand.OpenSettings(SettingsPage.DISPLAY), "light mode")
        same(PhoneCommand.Home, "go home", "go to the home screen")
        same(PhoneCommand.Tell(PhoneFact.DATE), "ಇವತ್ತು ಯಾವ ವಾರ", "ivattu yaava dina")
        same(Command.Control(MediaControl.NEXT), "play the next song", "play next")
        same(Command.Control(MediaControl.PAUSE), "stop")
        same(Command.Unsupported(PhoneSpeech.NO_POWER), "switch off the phone", "restart my phone", "ಫೋನ್ ಆಫ್ ಮಾಡು", "ಫೋನ್ ರೀಸ್ಟಾರ್ಟ್ ಮಾಡು")
        same(Command.Unsupported(PhoneSpeech.NO_SCREENSHOT), "take a screenshot", "ಸ್ಕ್ರೀನ್‌ಶಾಟ್ ತೆಗಿ")
        same(Command.Unsupported(PhoneSpeech.NO_LOCK), "lock my phone", "lock the screen")
        same(Command.Unsupported(PhoneSpeech.ONE_AT_A_TIME), "switch off wifi and bluetooth", "ವೈಫೈ ಬ್ಲೂಟೂತ್ ಆಫ್ ಮಾಡು")
        same(Command.Unsupported(PhoneSpeech.NOT_HOURLY), "can you remind me to drink water every hour")
        same(PhoneCommand.Remind("Pay rent", LocalDateTime.of(2027, 1, 5, 9, 0)), "remind me to pay rent on the 5th", "remind me on 5th january to pay rent")
        same(Command.PlayMusic("lights"), "play lights")
    }

    @Test fun `answers to what time and how long`() {
        fun time(said: String) = PhoneSpeech.time(said, now, plan = false)?.first
        for (said in listOf("six", "6 am", "at 6", "ಆರು ಗಂಟೆಗೆ", "ಬೆಳಿಗ್ಗೆ ಆರು", "सुबह छह बजे", "tomorrow at 6", "6 gantege")) assertEquals(said, LocalDateTime.of(2026, 12, 31, 6, 0), time(said))
        assertNull(time("open whatsapp"))
        assertEquals(600L, PhoneSpeech.length("ten minutes"))
        assertEquals(600L, PhoneSpeech.length("ten"))
        assertEquals(600L, PhoneSpeech.length("ಹತ್ತು ನಿಮಿಷ"))
        assertNull(PhoneSpeech.length("call mom"))
    }
}
