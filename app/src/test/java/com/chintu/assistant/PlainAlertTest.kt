package com.chintu.assistant

import com.chintu.assistant.core.PlainAlert
import com.chintu.assistant.core.PlainAlert.Message
import com.chintu.assistant.core.PlainAlert.Skip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlainAlertTest {
    private fun read(title: String, text: String, canReply: Boolean = true, id: String? = null) =
        PlainAlert.read("WhatsApp", title, text, canReply, id)

    @Test fun aMessageWithoutTheChatIsStillAMessage() {
        assertEquals(Message("Ravi Kumar", "are you home?"), read("Ravi Kumar", "are you home?"))
        assertEquals(Message("Ravi Kumar", "ok"), read("Ravi Kumar (3 messages)", "ok"))
        assertEquals(Message("Ravi", "Note: bring keys"), read("Ravi", "Note: bring keys", id = "911@s.whatsapp.net"))
    }

    @Test fun groupsAndStatusAlertsAreLeftAlone() {
        assertEquals(Skip("group chat"), read("Family", "hi", id = "123@g.us"))
        assertTrue(read("Family", "Asha: hi") is Skip)
        assertTrue(read("Asha @ Family", "hi") is Skip)
        assertTrue(read("WhatsApp", "Backup in progress", canReply = false) is Skip)
        assertTrue(read("WhatsApp", "something") is Skip)
        assertTrue(read("Ravi", "") is Skip)
    }

    @Test fun whatThePhoneOwnerCanFixIsSaid() {
        assertNotNull((read("WhatsApp", "1 new message", canReply = false) as Skip).fix)
        assertNotNull((read("WhatsApp", "You may have new messages", canReply = false) as Skip).fix)
        // The words of an alert never reach the Activity list.
        val skipped = read("Asha @ Family", "secret plan") as Skip
        assertTrue("secret" !in skipped.why && "Asha" !in skipped.why)
    }
}
