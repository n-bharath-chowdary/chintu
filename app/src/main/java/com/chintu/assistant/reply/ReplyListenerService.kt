package com.chintu.assistant.reply

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat.MessagingStyle
import com.chintu.assistant.core.ChatLine
import com.chintu.assistant.core.Channel
import com.chintu.assistant.core.Contact
import com.chintu.assistant.core.Decision
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.ReplyPolicy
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
        val group = style.isGroupConversation
        // Groups are answered only when you asked for everyone, groups included.
        if (group && !(settings.autoEnabled && settings.autoEveryone && settings.autoGroups)) return
        val last = style.messages.lastOrNull() ?: return
        val conversation = "${sbn.packageName}|${sbn.tag}|${sbn.id}"
        val me = style.user.name?.toString()
        fun fromMe(m: MessagingStyle.Message) = m.person == null || m.person?.name?.toString() == me
        val text = last.text?.toString().orEmpty().trim()

        if (fromMe(last) || PendingReplies.isOurEcho(conversation, text)) {
            // You (or Chintu) have replied, so any waiting draft is out of date.
            if (PendingReplies.remove(conversation) != null) Notifier.cancel(this, conversation)
            return
        }
        val name = last.person?.name?.toString()?.trim()
        if (text.isEmpty() || name.isNullOrEmpty()) return
        val now = System.currentTimeMillis()
        if (now - last.timestamp > MAX_AGE_MS) return

        // A group counts as one contact, so the hourly limit applies to the whole group.
        val title = style.conversationTitle?.toString()?.trim().orEmpty()
        val contact = Contact(channel, if (group && title.isNotEmpty()) title else name)
        val signature = "${contact.encode().hashCode()}:${last.timestamp}:${text.hashCode()}"
        if (!settings.markHandled(signature)) return
        settings.rememberSender(contact)

        if (SensitiveFilter.isSensitive(text)) {
            PendingReplies.remove(conversation)
            Notifier.cancel(this, conversation)
            settings.log("Skipped $name: looks like a code, password or account number. Nothing was sent out.")
            return
        }
        if (decide(contact) == Decision.IGNORE) return
        val handle = ReplyHandle.from(notification)
        if (handle == null) {
            settings.log("${channel.label} gave no reply button for $name.")
            return
        }

        PendingReplies.put(conversation, Pending(contact, handle, signature))
        val history = style.messages.map { ChatLine(fromMe(it), it.text?.toString().orEmpty()) }
        worker.execute { answer(conversation, signature, text, history) }
    }

    private fun decide(contact: Contact) = ReplyPolicy.decide(
        contact, settings.allowed, settings.autoEnabled, settings.draftEnabled,
        settings.autoSends(contact), System.currentTimeMillis(), settings.autoEveryone,
    )

    private fun answer(conversation: String, signature: String, incoming: String, history: List<ChatLine>) {
        // A newer message has replaced this one; answer only the latest.
        if (PendingReplies.get(conversation)?.signature != signature) return
        val reply = try {
            LlmProtocol.cleanReply(LlmClient(this)
                .complete(LlmProtocol.REPLY_PROMPT, LlmProtocol.transcript(history), LlmProtocol.REPLY_TOKENS))
        } catch (e: LlmException) {
            val name = PendingReplies.remove(conversation)?.contact?.name ?: return
            settings.log("No reply drafted for $name: ${e.message}")
            Notifier.info(this, conversation, "Couldn't draft a reply to $name", e.message!!)
            return
        }

        val pending = PendingReplies.get(conversation)?.takeIf { it.signature == signature } ?: return
        val contact = pending.contact
        // Decided again here: the switches may have changed while the model was answering.
        when (decide(contact)) {
            Decision.IGNORE -> PendingReplies.remove(conversation)
            Decision.DRAFT -> {
                PendingReplies.put(conversation, pending.copy(draft = reply))
                Notifier.draft(this, conversation, contact, incoming, reply)
            }
            Decision.AUTO_SEND -> try {
                pending.handle.send(this, reply)
                PendingReplies.rememberSent(conversation, reply)
                PendingReplies.remove(conversation)
                settings.recordAutoSend(contact, System.currentTimeMillis())
                settings.log("Auto-replied to ${contact.name} (${contact.channel.label}).")
                Notifier.info(this, conversation, "Auto-replied to ${contact.name}", reply)
            } catch (e: PendingIntent.CanceledException) {
                PendingReplies.remove(conversation)
                settings.log("Auto-reply failed: ${contact.channel.label} withdrew the reply button.")
                Notifier.info(this, conversation, "Couldn't reply to ${contact.name}", "Open ${contact.channel.label} and reply there.")
            }
        }
    }

    private companion object {
        const val MAX_AGE_MS = 10 * 60_000L
    }
}
