package com.chintu.assistant.reply

import android.app.Notification
import android.content.ComponentName
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat.MessagingStyle
import com.chintu.assistant.assist.PeopleBook
import com.chintu.assistant.core.ChatLine
import com.chintu.assistant.core.Channel
import com.chintu.assistant.core.Contact
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.SensitiveFilter
import com.chintu.assistant.data.Settings
import com.chintu.assistant.llm.LlmClient
import java.util.concurrent.Executors

class ReplyListenerService : NotificationListenerService() {
    private val worker = Executors.newSingleThreadExecutor()
    private val settings by lazy { Settings(this) }

    override fun onListenerConnected() {
        Notifier.createChannels(this)
        settings.log("Listening for messages.")
    }

    override fun onListenerDisconnected() {
        settings.log("Stopped listening; asking Android to reconnect.")
        requestRebind(ComponentName(this, ReplyListenerService::class.java))
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun channelFor(packageName: String): Channel? = when (packageName) {
        "com.whatsapp", "com.whatsapp.w4b" -> Channel.WHATSAPP
        Telephony.Sms.getDefaultSmsPackage(this) -> Channel.SMS
        else -> null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val channel = channelFor(sbn.packageName) ?: return
        val notification = sbn.notification
        if (notification.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0) return
        if (notification.category == Notification.CATEGORY_CALL) return

        // Calls, "checking for messages" and the like carry no chat, so they end here.
        val style = MessagingStyle.extractMessagingStyleFromNotification(notification)
        if (style == null) {
            settings.log("Skipped a ${channel.label} notification that had no readable chat.")
            return
        }
        if (style.isGroupConversation) return
        val last = style.messages.lastOrNull() ?: return
        val conversation = "${sbn.packageName}|${sbn.tag}|${sbn.id}"
        val me = style.user.name?.toString()
        fun fromMe(m: MessagingStyle.Message) = m.person == null || m.person?.name?.toString() == me
        val text = last.text?.toString().orEmpty().trim()

        val echo = PendingReplies.isOurEcho(conversation, text)
        if (fromMe(last) || echo) {
            // You (or Chintu) have replied, so any waiting draft is out of date.
            PendingReplies.remove(conversation)?.let {
                Notifier.cancel(this, conversation)
                // Typed in the messaging app itself; what Chintu sent is already noted.
                if (!echo) PeopleBook(this).said(it.contact.name, "me", text)
            }
            return
        }
        val name = last.person?.name?.toString()?.trim()
        if (text.isEmpty() || name.isNullOrEmpty()) return
        val now = System.currentTimeMillis()
        if (now - last.timestamp > MAX_AGE_MS) return

        val contact = Contact(channel, name)
        val signature = "${contact.encode().hashCode()}:${last.timestamp}:${text.hashCode()}"
        if (!settings.markHandled(signature)) return

        if (SensitiveFilter.isSensitive(text)) {
            PendingReplies.remove(conversation)
            Notifier.cancel(this, conversation)
            settings.log("Skipped $name: looks like a code, password or account number. Nothing was sent out.")
            return
        }
        val book = PeopleBook(this)
        book.said(name, "them", text)
        val handle = ReplyHandle.from(notification)
        if (handle == null) {
            settings.log("${channel.label} gave no reply button for $name.")
            return
        }

        // Nothing is sent from here. You are shown the message; it goes out only when you say or tap so.
        PendingReplies.put(conversation, Pending(contact, handle, signature, text, now))
        Notifier.message(this, conversation, contact, text, noted = book.brief(name))
        if (settings.suggestReplies) {
            val history = style.messages.map { ChatLine(fromMe(it), it.text?.toString().orEmpty()) }
            worker.execute { suggest(conversation, signature, history) }
        }
    }

    private fun suggest(conversation: String, signature: String, history: List<ChatLine>) {
        // A newer message has replaced this one; suggest only for the latest.
        if (PendingReplies.get(conversation)?.signature != signature) return
        val waiting = PendingReplies.get(conversation) ?: return
        val language = PeopleBook(this).replyLanguage(waiting.contact.name, waiting.text)
        val reply = try {
            LlmProtocol.cleanReply(LlmClient(this)
                .complete(LlmProtocol.replyPrompt(language), LlmProtocol.transcript(history), LlmProtocol.REPLY_TOKENS))
        } catch (e: LlmException) {
            settings.log("No reply suggested: ${e.message}")
            return
        }
        val pending = PendingReplies.get(conversation)?.takeIf { it.signature == signature } ?: return
        PendingReplies.put(conversation, pending.copy(draft = reply))
        Notifier.message(this, conversation, pending.contact, pending.text, reply, PeopleBook(this).brief(pending.contact.name))
    }

    private companion object {
        const val MAX_AGE_MS = 10 * 60_000L
    }
}
