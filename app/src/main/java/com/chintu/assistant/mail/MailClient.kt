package com.chintu.assistant.mail

import com.chintu.assistant.core.MailText
import com.sun.mail.imap.IMAPMessage
import java.util.Properties
import javax.mail.Authenticator
import javax.mail.FetchProfile
import javax.mail.Flags
import javax.mail.Folder
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.UIDFolder
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage
import javax.mail.search.FlagTerm

data class MailServer(
    val imapHost: String = "imap.gmail.com",
    val imapPort: Int = 993,
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: Int = 465,
    /** Only tests turn this off. */
    val tls: Boolean = true,
)

data class MailSummary(val uid: Long, val from: String, val subject: String)
data class MailBody(val from: String, val replyTo: String, val subject: String, val body: String)

/**
 * IMAP and SMTP with a Google app password. Connects only when asked: no polling, no idle connection.
 * Every call blocks, so never use it on the main thread. Errors are [javax.mail.MessagingException].
 */
class MailClient(private val address: String, private val password: String, private val server: MailServer = MailServer()) {

    private fun session(): Session {
        val props = Properties()
        for (p in listOf("imap", "imaps", "smtp", "smtps")) {
            props["mail.$p.connectiontimeout"] = "15000"
            props["mail.$p.timeout"] = "30000"
            props["mail.$p.writetimeout"] = "30000"
            // The library does not check the server's certificate name unless told to.
            props["mail.$p.ssl.checkserveridentity"] = "true"
        }
        props["mail.smtps.auth"] = "true"
        props["mail.smtp.auth"] = "true"
        return Session.getInstance(
            props,
            object : Authenticator() {
                override fun getPasswordAuthentication() = PasswordAuthentication(address, password)
            },
        )
    }

    private fun <T> inbox(block: (Folder) -> T): T {
        val store = session().getStore(if (server.tls) "imaps" else "imap")
        store.connect(server.imapHost, server.imapPort, address, password)
        try {
            val folder = store.getFolder("INBOX")
            // Read-only, so looking at a mail here does not mark it as read.
            folder.open(Folder.READ_ONLY)
            try {
                return block(folder)
            } finally {
                folder.close(false)
            }
        } finally {
            store.close()
        }
    }

    fun unread(limit: Int = 10): List<MailSummary> = inbox { folder ->
        val latest = folder.search(FlagTerm(Flags(Flags.Flag.SEEN), false)).takeLast(limit).toTypedArray()
        // Ask for all the headers at once; one by one is a trip to the server for every mail.
        folder.fetch(latest, FetchProfile().apply { add(FetchProfile.Item.ENVELOPE); add(UIDFolder.FetchProfileItem.UID) })
        latest.reversed()
            .map { MailSummary((folder as UIDFolder).getUID(it), name(it), it.subject ?: "(no subject)") }
    }

    fun read(uid: Long): MailBody = inbox { folder ->
        val message = find(folder, uid)
        val replyTo = message.replyTo.filterIsInstance<InternetAddress>().joinToString(", ") { it.address }
        MailBody(name(message), replyTo, message.subject ?: "(no subject)", MailText.trim(text(message)))
    }

    /** Replies to the sender only (not "reply all"), keeping the thread. Gmail files it under Sent. */
    fun reply(uid: Long, body: String) {
        val reply = inbox { folder ->
            val original = find(folder, uid)
            (original.reply(false) as MimeMessage).apply {
                setFrom(InternetAddress(address))
                setText(body, "UTF-8")
                saveChanges()
            }
        }
        val protocol = if (server.tls) "smtps" else "smtp"
        val transport: Transport = session().getTransport(protocol)
        transport.connect(server.smtpHost, server.smtpPort, address, password)
        try {
            transport.sendMessage(reply, reply.allRecipients)
        } finally {
            transport.close()
        }
    }

    private fun find(folder: Folder, uid: Long): IMAPMessage =
        ((folder as UIDFolder).getMessageByUID(uid) as IMAPMessage?)
            ?.apply { peek = true }
            ?: throw javax.mail.MessagingException("That mail is no longer in the inbox.")

    private fun name(message: Message): String {
        val from = message.from?.firstOrNull() as InternetAddress?
        return from?.personal ?: from?.address ?: "Unknown"
    }

    /** The plain-text part if there is one, else the HTML part stripped. Attachments are skipped. */
    private fun text(part: Part): String {
        if (Part.ATTACHMENT.equals(part.disposition, ignoreCase = true)) return ""
        if (part.isMimeType("text/plain")) return part.content.toString()
        if (part.isMimeType("text/html")) return MailText.fromHtml(part.content.toString())
        if (!part.isMimeType("multipart/*")) return ""
        val multi = part.content as Multipart
        val parts = (0 until multi.count).map(multi::getBodyPart)
        val ordered = if (part.isMimeType("multipart/alternative")) {
            parts.sortedBy { if (it.isMimeType("text/plain")) 0 else 1 }.take(1)
        } else {
            parts
        }
        return ordered.map(::text).filter { it.isNotBlank() }.joinToString("\n")
    }
}
