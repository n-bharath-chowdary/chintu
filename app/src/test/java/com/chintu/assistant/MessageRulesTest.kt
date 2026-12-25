package com.chintu.assistant

import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.ReplyText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageRulesTest {
    private fun parse(said: String) = CommandParser.parse(said)

    @Test fun asksToRead() {
        for (said in listOf("read it", "Read the message", "hey Chintu read that out", "what does it say")) {
            assertEquals(said, Command.ReadMessage(), parse(said))
        }
        assertEquals(Command.ReadMessage(all = true), parse("read my messages"))
        assertEquals(Command.ReadMessage("ravi"), parse("read Ravi's message"))
        assertEquals(Command.ReadMessage("ravi"), parse("what did Ravi say"))
        assertEquals(Command.CheckMail, parse("read my mail"))
        assertEquals(Command.Recall, parse("what did I ask you to remember"))
    }

    @Test fun asksToReply() {
        assertEquals(Command.ReplyMessage(), parse("reply"))
        assertEquals(Command.ReplyMessage(), parse("reply to him"))
        assertEquals(Command.ReplyMessage("I will call now"), parse("reply I will call now"))
        assertEquals(Command.ReplyMessage("on my way"), parse("tell her that on my way"))
        assertEquals(Command.ReplyMessage("ok", "Ravi"), parse("reply to Ravi saying ok"))
        assertEquals(Command.ReplyMessage(null, "Ravi"), parse("reply to Ravi"))
    }

    @Test fun onlyAClearYesSends() {
        for (said in listOf("send", "Send it.", "yes", "okay send", "yes, send it")) assertTrue(said, ReplyText.isYes(said))
        for (said in listOf("ok", "send me the file", "yes but later", "no", "don't send")) assertFalse(said, ReplyText.isYes(said))
        for (said in listOf("cancel", "No.", "don't send it", "leave it")) assertTrue(said, ReplyText.isNo(said))
    }

    @Test fun tidiesDictation() = assertEquals("I think I can come", ReplyText.tidy("  i think  i can come "))

    @Test fun findsWhoWasMeant() {
        val names = listOf("Ravi Kumar", "Amma")
        assertEquals("Amma" to null, ReplyText.match("amma", names))
        assertEquals("Ravi Kumar" to null, ReplyText.match("Ravi", names))
        assertEquals("Ravi Kumar" to "coming soon", ReplyText.match("ravi coming soon", names))
        assertEquals("Amma" to "I ate", ReplyText.match("Amma I ate", names))
        assertNull(ReplyText.match("Sita", names))
        assertNull(ReplyText.match("Ravi", listOf("Ravi Kumar", "Ravi Teja")))
    }

    @Test fun turnsTheModelsLinesIntoButtons() {
        assertEquals(
            listOf("Sure, tell me", "What time?", "Later please"),
            com.chintu.assistant.core.LlmProtocol.suggestions("Here are three:\n1. Sure, tell me\n- What time?\n\n\"Later please\"\nOne too many"),
        )
    }
}
