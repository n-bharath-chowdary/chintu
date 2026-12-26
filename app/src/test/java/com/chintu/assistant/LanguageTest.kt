package com.chintu.assistant

import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.Greeting
import com.chintu.assistant.core.Language
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.PeopleMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDateTime

class LanguageTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun tellsWhichLanguageAMessageIsIn() {
        assertEquals(Language.KANNADA, Language.detect("naale ba"))
        assertEquals(Language.TELUGU, Language.detect("repu ekkada unnav"))
        assertEquals(Language.HINDI, Language.detect("kal kya kar raha hai"))
        assertEquals(Language.TAMIL, Language.detect("enna panra machan"))
        assertEquals(Language.ENGLISH, Language.detect("where are you coming from"))
        assertEquals(Language.KANNADA, Language.detect("ನಾಳೆ ಬಾ"))
        assertEquals(Language.TELUGU, Language.detect("రేపు రా"))
        assertNull(Language.detect("ok"))
        assertNull(Language.detect("👍 123"))
    }

    @Test fun yourWordForAPersonWinsThenTheMessage() {
        assertEquals(Language.HINDI, Language.forReply(Language.HINDI, "repu ekkada unnav", null, null))
        assertEquals(Language.TELUGU, Language.forReply(null, "repu ekkada unnav", Language.KANNADA, null))
        assertEquals(Language.KANNADA, Language.forReply(null, "ok", Language.KANNADA, Language.HINDI))
        assertEquals(Language.HINDI, Language.forReply(null, "ok", null, Language.HINDI))
        assertEquals(Language.MARATHI, Language.forReply(null, "उद्या ये", Language.MARATHI, null))
        assertNull(Language.forReply(null, "ok", null, null))
    }

    @Test fun understandsTheWords() {
        fun parse(said: String) = CommandParser.parse(said)
        assertEquals(Command.SetLanguage(null, Language.KANNADA), parse("talk to me in Kannada"))
        assertEquals(Command.SetLanguage(null, Language.KANNADA), parse("Hey Chintu, reply in Kanglish from now on"))
        assertEquals(Command.SetLanguage(null, Language.TELUGU), parse("speak Telugu"))
        assertEquals(Command.SetLanguage(null, Language.HINDI), parse("I speak Hindi"))
        assertEquals(Command.SetLanguage("Ravi", Language.TAMIL), parse("reply to Ravi in Tamil"))
        assertEquals(Command.SetLanguage("mom", Language.TELUGU), parse("remember that mom speaks Telugu"))
        assertEquals(Command.ReplyMessage("I am coming"), parse("reply I am coming"))
        assertEquals(Command.MyName("Bharat"), parse("my name is bharat"))
        assertEquals(Command.Greet, parse("Hi Chintu"))
    }

    @Test fun readsAName() {
        assertEquals("Bharat", Greeting.name("bharat"))
        assertEquals("Bharat", Greeting.name("I am Bharat."))
        assertEquals("భరత్", Greeting.name("భరత్"))
        assertNull(Greeting.name("what is the time"))
        assertNull(Greeting.name("no"))
        assertEquals("Hello Bharat, how can I help you today?", Greeting.hello("Bharat", null).text)
        assertTrue(Greeting.hello("Bharat", Language.KANNADA).text.startsWith("Namaskara Bharat"))
    }

    @Test fun thePageKeepsTheLanguage() {
        val memory = PeopleMemory(folder.root)
        memory.language("Ravi", Language.KANNADA, told = false)
        assertEquals(Language.KANNADA, memory.read("Ravi")!!.language)
        memory.language("Ravi", Language.HINDI, told = true)
        memory.language("Ravi", Language.TELUGU, told = false)
        memory.note("Ravi", "likes tea", "2026-01-01")
        val page = memory.read("Ravi")!!
        assertEquals(Language.HINDI, page.language)
        assertTrue(page.told)
        assertEquals(listOf("2026-01-01 likes tea"), page.notes)
    }

    @Test fun thePromptsNameTheLanguage() {
        assertTrue("in Kannada written in English letters" in LlmProtocol.replyPrompt(Language.KANNADA))
        assertTrue("in Telugu written in English letters" in LlmProtocol.suggestPrompt(Language.TELUGU))
        assertEquals(LlmProtocol.REPLY_PROMPT, LlmProtocol.replyPrompt(null))
        assertTrue("in Tamil written in English letters" in com.chintu.assistant.core.ScreenText.prompt(Language.TAMIL))
        val now = LocalDateTime.of(2026, 1, 1, 10, 0)
        assertTrue("\"speak\"" in LlmProtocol.commandPrompt(now, Language.HINDI))
        assertEquals(LlmProtocol.commandPrompt(now), LlmProtocol.commandPrompt(now, Language.ENGLISH))
        assertEquals(
            Command.Say("sari", "ಸರಿ"),
            LlmProtocol.parseCommand("""{"action":"say","text":"sari","speak":"ಸರಿ"}"""),
        )
        assertEquals(Command.Say("sari"), LlmProtocol.parseCommand("""{"action":"say","text":"sari","speak":"sari"}"""))
    }
}
