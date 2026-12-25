package com.chintu.assistant

import com.chintu.assistant.core.Channel
import com.chintu.assistant.core.ChatLine
import com.chintu.assistant.core.Contact
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.SensitiveFilter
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
