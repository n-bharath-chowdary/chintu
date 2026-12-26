package com.chintu.assistant.reply

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat.MessagingStyle
import androidx.core.app.Person
import com.chintu.assistant.assist.PeopleBook
import com.chintu.assistant.core.ChatLine
import com.chintu.assistant.core.Channel
import com.chintu.assistant.core.Contact
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.SensitiveFilter
import com.chintu.assistant.core.Unread
import com.chintu.assistant.data.Settings
import com.chintu.assistant.llm.LlmClient
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ReplyListenerService : NotificationListenerService() {
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private val settings by lazy { Settings(this) }

    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) =
            Notifier.reveal(context) { PeopleBook(context).brief(it) }
    }

    override fun onCreate() {
        super.onCreate()
        registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_PRESENT))
    }

    override fun onListenerConnected() {
        Notifier.createChannels(this)
        settings.log("Listening for messages.")
        // Messages that came while the phone had stopped Chintu, and reply buttons that were lost with it.
        val showing = try {
            activeNotifications.orEmpty().sortedBy { it.postTime }
        } catch (e: SecurityException) {
            emptyList()
        }
        showing.forEach { take(it, catchingUp = true) }
    }

    override fun onListenerDisconnected() {
        settings.log("Stopped listening; asking Android to reconnect.")
        requestRebind(ComponentName(this, ReplyListenerService::class.java))
    }

    override fun onDestroy() {
        unregisterReceiver(unlocked)
        worker.shutdown()
        super.onDestroy()
    }

    private fun channelFor(packageName: String): Channel? = when (packageName) {
        "com.whatsapp", "com.whatsapp.w4b" -> Channel.WHATSAPP
        Telephony.Sms.getDefaultSmsPackage(this) -> Channel.SMS
        else -> null
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?, reason: Int) {
        if (sbn == null || channelFor(sbn.packageName) == null) return
        // Opened or cleared by the messaging app itself: the next message starts a fresh batch.
        if (reason == REASON_CLICK || reason == REASON_APP_CANCEL || reason == REASON_APP_CANCEL_ALL) {
            PendingReplies.conversationOf(alertKey(sbn))?.let(PendingReplies::seen)
        }
    }

    private fun alertKey(sbn: StatusBarNotification) = "${sbn.packageName}|${sbn.tag}|${sbn.id}"

    /**
     * One person's chat. The name is part of it, so an alert reused for someone else never mixes two people's
     * messages. Text messages may come as one alert each, so those go by the sender's number, not by the alert.
     */
    private fun conversation(sbn: StatusBarNotification, channel: Channel, sender: Person, name: String) =
        if (channel == Channel.SMS) {
            "${sbn.packageName}|${sender.uri ?: sender.key ?: sbn.notification.shortcutId.orEmpty()}|$name"
        } else {
            "${alertKey(sbn)}|$name"
        }

    override fun onNotificationPosted(sbn: StatusBarNotification) = take(sbn, catchingUp = false)

    private fun take(sbn: StatusBarNotification, catchingUp: Boolean) {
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
        val me = style.user.name?.toString()
        fun fromMe(m: MessagingStyle.Message) = m.person == null || m.person?.name?.toString() == me
        val text = last.text?.toString().orEmpty().trim()

        val known = PendingReplies.conversationOf(alertKey(sbn))
        val echo = known != null && PendingReplies.isOurEcho(known, text, last.timestamp)
        if (fromMe(last) || echo) {
            if (known == null) return
            // You (or Chintu) have replied, so any waiting draft is out of date.
            PendingReplies.remove(known)?.let {
                Notifier.cancel(this, known)
                // Typed in the messaging app itself; what Chintu sent is already noted.
                if (!echo) PeopleBook(this).said(it.contact.name, "me", text)
            }
            return
        }
        val sender = last.person ?: return
        val name = sender.name?.toString()?.trim()
        if (text.isEmpty() || name.isNullOrEmpty()) return
        val conversation = conversation(sbn, channel, sender, name)
        // Chintu's own reply, posted back in an alert not seen before.
        if (PendingReplies.isOurEcho(conversation, text, last.timestamp)) return
        val now = System.currentTimeMillis()
        val contact = Contact(channel, name)
        fun signature(at: Long, words: String) = "${contact.encode().hashCode()}:$at:${words.hashCode()}"
        val signature = signature(last.timestamp, text)
        if (settings.wasHandled(signature)) {
            // Already shown to you. After a restart, only the reply button is taken up again, silently.
            if (!catchingUp || PendingReplies.get(conversation) != null) return
            if (last.timestamp <= PendingReplies.answeredAt(conversation)) return
        } else {
            if (now - last.timestamp > MAX_AGE_MS) return
            if (SensitiveFilter.isSensitive(text)) {
                settings.markHandled(signature)
                settings.log("Skipped $name: looks like a code, password or account number. Nothing was sent out.")
                return
            }
        }
        if (SensitiveFilter.isSensitive(text)) return

        val held = PendingReplies.get(conversation)
        val answered = PendingReplies.answeredAt(conversation)
        // Everything they sent since your last message, not only the newest one.
        val fresh = style.messages.takeLastWhile { !fromMe(it) }
            .filter { it === last || (it.person?.name?.toString()?.trim() == name && it.timestamp > answered) }
            .map { Unread.Part(it.timestamp, it.text?.toString().orEmpty().trim()) }
            .filter { it.text.isNotEmpty() && !SensitiveFilter.isSensitive(it.text) }
            .filterNot { PendingReplies.isOurEcho(conversation, it.text, it.at) }
        val myLast = maxOf(answered, style.messages.lastOrNull(::fromMe)?.timestamp ?: 0L)
        val lines = Unread.merge(held?.takeUnless { it.seen }?.lines.orEmpty(), fresh, myLast)
        if (lines.isEmpty()) return

        val isNew = settings.markHandled(signature)
        val book = PeopleBook(this)
        if (isNew) book.said(name, "them", text)
        // Earlier ones that were never seen on their own.
        lines.filter { it.at != last.timestamp && settings.markHandled(signature(it.at, it.text)) }
            .forEach { book.said(name, "them", it.text) }
        val handle = ReplyHandle.from(notification)
        if (handle == null) {
            settings.log("${channel.label} gave no reply button for $name.")
            return
        }

        // Nothing is sent from here. You are shown the message; it goes out only when you say or tap so.
        PendingReplies.shownIn(alertKey(sbn), conversation)
        PendingReplies.put(conversation, Pending(contact, handle, signature, lines, now))
        if (!isNew) return
        Notifier.message(this, conversation, contact, lines.map { it.text }, noted = book.brief(name))
        if (settings.suggestReplies) {
            val earlier = style.messages.dropLastWhile { !fromMe(it) }
                .map { ChatLine(fromMe(it), it.text?.toString().orEmpty()) }
            draftSoon(conversation, signature, earlier + lines.map { ChatLine(false, it.text) })
        }
    }

    /** Writes the reply now, with the app closed and the screen off, so it is ready when you look. */
    private fun draftSoon(conversation: String, signature: String, history: List<ChatLine>) {
        // Without this the processor sleeps again as soon as the alert is posted, and the model waits with it.
        val awake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "chintu:draft")
            .apply { setReferenceCounted(false) }
        awake.acquire(AWAKE_MS)
        // People often send a thought in pieces: wait a moment so the reply is written once, for all of them.
        worker.schedule({
            try {
                // An earlier draft may have used up the time.
                awake.acquire(AWAKE_MS)
                suggest(conversation, signature, history)
            } finally {
                awake.release()
            }
        }, PAUSE_MS, TimeUnit.MILLISECONDS)
    }

    private fun suggest(conversation: String, signature: String, history: List<ChatLine>) {
        // A newer message has replaced this one; suggest only for the latest.
        val waiting = PendingReplies.get(conversation)?.takeIf { it.signature == signature } ?: return
        // You may have switched this off, or chosen a hosted model, since the message came.
        if (!settings.suggestReplies) return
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
        settings.log("A reply to ${pending.contact.name} is ready.")
        Notifier.message(
            this, conversation, pending.contact, pending.lines.map { it.text }, reply,
            PeopleBook(this).brief(pending.contact.name),
        )
    }

    private companion object {
        const val MAX_AGE_MS = 10 * 60_000L
        const val PAUSE_MS = 3_000L
        const val AWAKE_MS = 3 * 60_000L
    }
}
