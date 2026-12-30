package com.chintu.assistant

import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.Greeting
import com.chintu.assistant.core.Language
import com.chintu.assistant.core.Phrases
import com.chintu.assistant.core.ReplyText
import com.chintu.assistant.core.Talk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndianSpeechTest {
    private fun how(language: Language) = Command.SmallTalk(Talk.HOW_ARE_YOU, language)

    @Test
    fun `asking how Chintu is, in your language`() {
        assertEquals(how(Language.KANNADA), CommandParser.parse("ಹಲೋ ಚಿಂಟು ಹೇಗಿದ್ದೀಯ"))
        assertEquals(how(Language.KANNADA), CommandParser.parse("Hello Chintu, hegiddiya?"))
        assertEquals(how(Language.TELUGU), CommandParser.parse("హాయ్ చింటూ ఎలా ఉన్నావ్"))
        assertEquals(how(Language.HINDI), CommandParser.parse("चिंटू कैसे हो"))
        assertEquals(how(Language.TAMIL), CommandParser.parse("வணக்கம் சிண்டு எப்படி இருக்கீங்க"))
        assertEquals(Command.SmallTalk(Talk.FINE, Language.KANNADA), CommandParser.parse("naanu chennagiddini"))
        assertEquals(Command.SmallTalk(Talk.HELLO, Language.KANNADA), CommandParser.parse("ನಮಸ್ಕಾರ ಚಿಂಟು"))
        assertEquals(Command.Greet, CommandParser.parse("hello chintu"))
    }

    @Test
    fun `everyday commands work in their own writing`() {
        assertEquals(Command.OpenApp("WhatsApp"), CommandParser.parse("ವಾಟ್ಸಾಪ್ ಓಪನ್ ಮಾಡು"))
        assertEquals(Command.Call("mom"), CommandParser.parse("ಅಮ್ಮನಿಗೆ ಕಾಲ್ ಮಾಡು"))
        assertEquals(Command.Call("mom"), CommandParser.parse("అమ్మకి కాల్ చేయి"))
        assertEquals(Command.Call("dad"), CommandParser.parse("पापा को फोन करो"))
        assertEquals(Command.Call("ரவி"), CommandParser.parse("ரவிக்கு கால் பண்ணு"))
        assertEquals(Command.OpenApp("YouTube"), CommandParser.parse("यूट्यूब खोलो"))
        assertEquals(Command.PlayMusic(null, null), CommandParser.parse("ಹಾಡು ಹಾಕು"))
        assertEquals(CommandParser.parse("read my messages"), CommandParser.parse("నా మెసేజ్‌లు చదువు"))
        // An alarm is not a song.
        assertEquals(com.chintu.assistant.core.PhoneCommand.SetAlarm(null), CommandParser.parse("ಅಲಾರ್ಮ್ ಹಾಕು"))
        assertEquals(Command.OpenApp("maps"), CommandParser.parse("open maps"))
    }

    @Test
    fun `send and cancel in your language`() {
        listOf("ಕಳಿಸು", "పంపు", "भेज दो", "அனுப்பு", "haan bhejo", "send").forEach { assertTrue(it, ReplyText.isYes(it)) }
        listOf("ಬೇಡ", "వద్దు", "नहीं।", "வேண்டாம்", "no").forEach { assertTrue(it, ReplyText.isNo(it)) }
        assertFalse(ReplyText.isYes("ಕಳಿಸು ಬೇಡ"))
        assertFalse(ReplyText.isYes("मत भेजो"))
    }

    @Test
    fun `Chintu's own lines follow the language`() {
        assertEquals("WhatsApp open maadtiddini", Phrases.of("Opening WhatsApp", Language.KANNADA)!!.shown)
        assertEquals("Ravi ko call kar raha hoon", Phrases.of("Calling Ravi", Language.HINDI)!!.shown)
        val draft = Phrases.of("To Ravi: I'm on the way. Say send or cancel.", Language.TELUGU)!!
        assertEquals("Ravi ki: I'm on the way. Pampu leda vaddu anandi.", draft.shown)
        assertEquals(Language.TELUGU, Language.ofScript(draft.spoken))
        assertNull(Phrases.of("Opening WhatsApp", null))
        assertNull(Phrases.of("Opening WhatsApp", Language.FRENCH))
        assertNull(Phrases.of("Something else.", Language.KANNADA))
        assertEquals("Naanu chennagiddini! Neevu hegiddeera?", Phrases.smallTalk(Talk.HOW_ARE_YOU, Language.KANNADA).text)
    }

    @Test
    fun `a name said with my name is`() {
        assertEquals("ಕಿರಣ್", Greeting.name("ನನ್ನ ಹೆಸರು ಕಿರಣ್"))
        assertEquals("किरण", Greeting.name("मेरा नाम किरण है"))
    }
}
