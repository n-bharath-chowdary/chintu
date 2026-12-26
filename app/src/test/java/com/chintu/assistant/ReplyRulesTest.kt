package com.chintu.assistant

import com.chintu.assistant.core.Channel
import com.chintu.assistant.core.ChatLine
import com.chintu.assistant.core.Contact
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.SensitiveFilter
import com.chintu.assistant.core.Unread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyRulesTest {
    private fun wa(name: String) = Contact(Channel.WHATSAPP, name)

    @Test fun contactsSurviveStorage() {
        assertEquals(wa("Ravi Kumar"), Contact.decode(wa("Ravi Kumar").encode()))
        assertEquals(null, Contact.decode("TELEGRAM\tx"))
        assertEquals(null, Contact.decode("SMS"))
    }

    @Test fun codesAndNumbersNeverLeaveThePhone() {
        for (secret in listOf(
            "Your OTP is 482913", "482913 is your verification code", "use code 5521 to log in",
            "my upi pin changed", "Password: hunter2", "card 4111 1111 1111 1111", "A/c XX1234 debited",
        )) assertTrue(secret, SensitiveFilter.isSensitive(secret))
        for (fine in listOf("are we meeting at 6?", "I'll bring 2000 rupees", "call me on +91 98765 43210", "nice pin code story")) {
            assertFalse(fine, SensitiveFilter.isSensitive(fine))
        }
    }

    @Test fun transcriptIsTrimmedAndFiltered() {
        val history = (1..8).map { ChatLine(it % 2 == 0, "m$it") } + ChatLine(false, "OTP 1234") + ChatLine(false, "ok?")
        assertEquals("Them: m5\nMe: m6\nThem: m7\nMe: m8\nThem: ok?", LlmProtocol.transcript(history))
    }

    @Test fun messagesSentInARowAreOneMessage() {
        val parts = listOf("we saw a flat", "for the time being", "can you come?")
        assertEquals("we saw a flat. for the time being. can you come?", Unread.together(parts))
        val chat = listOf(ChatLine(true, "any news")) + parts.map { ChatLine(false, it) }
        assertEquals("Me: any news\nThem: we saw a flat. for the time being. can you come?", LlmProtocol.transcript(chat))
        // More waiting than the usual history: none of them is left out.
        val many = (1..9).map { ChatLine(false, "n$it") }
        assertTrue(LlmProtocol.transcript(many).startsWith("Them: n1. n2."))
    }

    @Test fun unansweredMessagesAreKeptTogether() {
        val held = listOf(Unread.Part(1_000, "old"), Unread.Part(3_000, "first"))
        val fresh = listOf(Unread.Part(3_000, "first"), Unread.Part(4_000, "second"))
        assertEquals(listOf("first", "second"), Unread.merge(held, fresh, myLast = 2_000).map { it.text })
        // The newest alert is trusted over the clock: a text message's time may come from the network.
        assertEquals(listOf("second"), Unread.merge(held, fresh.drop(1), myLast = 5_000).map { it.text })
        val muchLater = Unread.Part(30_000_000, "today")
        assertEquals(listOf(muchLater), Unread.merge(held, listOf(muchLater), myLast = 0))
        assertEquals(Unread.MAX, Unread.merge(emptyList(), (1L..15L).map { Unread.Part(it, "m$it") }, 0).size)
    }

    @Test fun providerAnswersAreRead() {
        assertEquals("hi", LlmProtocol.responseText("{\"choices\":[{\"message\":{\"content\":\" hi \"}}]}"))
        assertEquals("hi", LlmProtocol.cleanReply("\"hi\""))
        for (bad in listOf("{}", "<html>", "{\"choices\":[{\"message\":{\"content\":null}}]}")) {
            assertThrows(bad, LlmException::class.java) { LlmProtocol.responseText(bad) }
        }
    }

    @Test
    fun removesLabelsTheSmallModelEchoes() {
        assertEquals("I'll check.", LlmProtocol.cleanReply("Me: I'll check."))
        assertEquals("Baagunnanu.", LlmProtocol.cleanReply("Me: Them: enti ra? -> Baagunnanu."))
        assertEquals("Meet me: at 5", LlmProtocol.cleanReply("Meet me: at 5"))
    }

    @Test
    fun emojiNeverReachTheOnPhoneModel() {
        assertEquals("nice  one", LlmProtocol.forLocalModel("nice \uD83D\uDC4D one"))
        assertEquals("नमस्ते, ఎలా ఉన్నావు?", LlmProtocol.forLocalModel("नमस्ते, ఎలా ఉన్నావు?"))
    }
}
