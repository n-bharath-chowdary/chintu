package com.chintu.assistant

import com.chintu.assistant.core.MailText
import com.chintu.assistant.mail.MailClient
import com.chintu.assistant.mail.MailServer
import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.GreenMailUtil
import com.icegreen.greenmail.util.ServerSetup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.ServerSocket
import javax.mail.AuthenticationFailedException
import javax.mail.Flags

/** Runs the real IMAP and SMTP code against an in-process mail server (without TLS). */
class MailTest {
    private lateinit var server: GreenMail
    private lateinit var config: MailServer

    private fun freePort() = ServerSocket(0).use { it.localPort }

    @Before fun start() {
        val imap = ServerSetup(freePort(), "127.0.0.1", "imap")
        val smtp = ServerSetup(freePort(), "127.0.0.1", "smtp")
        server = GreenMail(arrayOf(imap, smtp)).also { it.start() }
        server.setUser("me@example.com", "me@example.com", "app-password")
        server.setUser("asha@example.com", "asha@example.com", "other")
        config = MailServer("127.0.0.1", imap.port, "127.0.0.1", smtp.port, tls = false)
        GreenMailUtil.sendTextEmail(
            "me@example.com", "asha@example.com", "Lunch?",
            "Free at 1?\n\nOn Mon, someone wrote:\n> old stuff", smtp,
        )
        server.waitForIncomingEmail(5000, 1)
    }

    @After fun stop() = server.stop()

    private fun client(password: String = "app-password") = MailClient("me@example.com", password, config)

    @Test fun readingDoesNotMarkAsRead() {
        val mail = client().unread().single()
        assertEquals("Lunch?", mail.subject)
        val body = client().read(mail.uid)
        assertEquals("Free at 1?", body.body)
        assertEquals("asha@example.com", body.replyTo)
        assertEquals(1, client().unread().size)
        assertTrue(!server.receivedMessages[0].flags.contains(Flags.Flag.SEEN))
    }

    @Test fun replyGoesToTheSenderInTheSameThread() {
        client().reply(client().unread().single().uid, "Yes, see you.")
        server.waitForIncomingEmail(5000, 2)
        val sent = server.receivedMessages.single { it.subject == "Re: Lunch?" }
        assertEquals("asha@example.com", sent.allRecipients.single().toString())
        assertEquals("me@example.com", sent.from.single().toString())
        assertEquals(server.receivedMessages[0].messageID, sent.getHeader("In-Reply-To").single())
        assertEquals("Yes, see you.", sent.content.toString().trim())
    }

    @Test fun wrongPasswordIsReported() {
        assertThrows(AuthenticationFailedException::class.java) { client("wrong").unread() }
    }

    @Test fun mailTextDropsQuotesSignaturesAndMarkup() {
        org.junit.Assert.assertTrue(MailText.isAppPassword("abcdefghijklmnop"))
        org.junit.Assert.assertFalse(MailText.isAppPassword("MyPass@123456789"))
        org.junit.Assert.assertFalse(MailText.isAppPassword("abcdefgh"))
        assertEquals("Hi\nBye", MailText.trim("Hi\r\n> quoted\nBye\n-- \nMy signature"))
        assertEquals("Hello\nTom & co", MailText.fromHtml("<style>a{}</style><p>Hello</p>Tom &amp; co"))
        assertEquals(MailText.MAX_BODY, MailText.trim("x".repeat(9000)).length)
    }
}
