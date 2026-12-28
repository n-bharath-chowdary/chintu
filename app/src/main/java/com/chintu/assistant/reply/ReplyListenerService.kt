package com.chintu.assistant.reply

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.Notification
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat.MessagingStyle
import androidx.core.app.Person
import androidx.core.os.BundleCompat
import com.chintu.assistant.assist.PeopleBook
import com.chintu.assistant.core.ChatLine
import com.chintu.assistant.core.Channel
import com.chintu.assistant.core.Contact
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.PlainAlert
import com.chintu.assistant.core.SensitiveFilter
import com.chintu.assistant.core.Timing
import com.chintu.assistant.core.Unread
import com.chintu.assistant.data.Settings
import com.chintu.assistant.llm.LlmClient
import com.chintu.assistant.service.KeepAliveService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

class ReplyListenerService : NotificationListenerService() {
    // Several at once, so a reply being written never holds up the one for a newer message.
    private val worker = Executors.newScheduledThreadPool(WRITERS)
    private val settings by lazy { Settings(this) }

    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) =
            Notifier.reveal(context).also { retry() }
    }

    override fun onCreate() {
        super.onCreate()
        running = this
        registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_PRESENT))
    }

    override fun onListenerConnected() {
        connected = true
        Notifier.createChannels(this)
        settings.log("Listening for messages.")
        val stopped = stoppedWhileWriting()
        // Keeps the phone from stopping Chintu between messages, also when it was started by a message.
        try {
            KeepAliveService.sync(this)
        } catch (e: IllegalStateException) {
            settings.log("Android didn't let Chintu stay running in the background. Allow unrestricted battery in Setup.")
        }
        // Messages that came while the phone had stopped Chintu, and reply buttons that were lost with it.
        val showing = try {
            activeNotifications.orEmpty().sortedBy { it.postTime }
        } catch (e: SecurityException) {
            emptyList()
        }
        showing.forEach { take(it, catchingUp = true) }
        if (stopped != null) PendingReplies.newestFirst().firstOrNull()?.let { (conversation, pending) ->
            if (pending.draft == null) explain(conversation, pending.signature, stopped)
        }
    }

    override fun onListenerDisconnected() {
        connected = false
        settings.log("Stopped listening; asking Android to reconnect.")
        requestRebind(ComponentName(this, ReplyListenerService::class.java))
    }

    override fun onDestroy() {
        unregisterReceiver(unlocked)
        // A new one may already have taken over.
        if (running === this) {
            running = null
            connected = false
        }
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
        fun skip(why: String) = settings.log("Skipped a ${channel.label} notification: $why.")
        val handle = ReplyHandle.from(notification)
        if (notification.category == Notification.CATEGORY_CALL) return skip("a call")
        if (notification.flags and Notification.FLAG_ONGOING_EVENT != 0) return skip("something in progress, not a message")
        // The heading over several chats repeats what each chat's own alert says, unless it is the message itself.
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 && handle == null) {
            // Android's own bundling heading is empty: nothing to report.
            if (notification.extras.containsKey(Notification.EXTRA_TITLE)) skip("only a heading over other alerts (${shape(notification)})")
            return
        }

        val chat = MessagingStyle.extractMessagingStyleFromNotification(notification)?.takeIf { it.messages.isNotEmpty() }
            ?: loose(notification)
        if (chat == null && hasFullAlert(sbn)) return skip("the same chat has a fuller alert")
        val style = chat
            ?: plain(sbn, channel, handle != null)
            ?: return
        if (style.isGroupConversation) return skip("group chat")
        val last = style.messages.lastOrNull() ?: return
        val me = style.user.name?.toString()
        fun fromMe(m: MessagingStyle.Message) = m.person == null || m.person?.name?.toString() == me
        val text = last.text?.toString().orEmpty().trim()

        val known = PendingReplies.conversationOf(alertKey(sbn))
        val echo = known != null && PendingReplies.isOurEcho(known, text, last.timestamp)
        if (fromMe(last) || echo) {
            if (known == null) return skip("your own message")
            // You (or Chintu) have replied, so any waiting draft is out of date.
            PendingReplies.remove(known)?.let {
                Notifier.cancel(this, known)
                // Typed in the messaging app itself; what Chintu sent is already noted.
                if (!echo) PeopleBook(this).said(it.contact.name, "me", text)
            }
            return
        }
        val sender = last.person ?: return skip("it doesn't say who wrote")
        val name = sender.name?.toString()?.trim()
        if (text.isEmpty() || name.isNullOrEmpty()) return skip("it has no text, as for a photo or voice note")
        val conversation = conversation(sbn, channel, sender, name)
        // Chintu's own reply, posted back in an alert not seen before.
        if (PendingReplies.isOurEcho(conversation, text, last.timestamp)) return skip("the reply Chintu just sent")
        val now = System.currentTimeMillis()
        val contact = Contact(channel, name)
        fun signature(at: Long, words: String) = "${contact.encode().hashCode()}:$at:${words.hashCode()}"
        val signature = signature(last.timestamp, text)
        if (settings.wasHandled(signature)) {
            // Already shown to you. After a restart, only the reply button is taken up again, silently.
            if (!catchingUp || PendingReplies.get(conversation) != null) {
                if (PendingReplies.get(conversation)?.signature == signature) PendingReplies.showing(conversation)
                return skip("already shown to you")
            }
            if (last.timestamp <= PendingReplies.answeredAt(conversation)) return skip("already answered")
        } else {
            // The time is when it was sent: a phone saving battery may only be given it hours later.
            if (now - last.timestamp > MAX_AGE_MS) return skip("the message is more than 12 hours old")
            if (SensitiveFilter.isSensitive(text)) {
                settings.markHandled(signature)
                settings.log("Skipped $name: looks like a code, password or account number. Nothing was sent out.")
                return
            }
        }
        if (SensitiveFilter.isSensitive(text)) return skip("looks like a code or number to keep private")

        val held = PendingReplies.get(conversation)
        // The same words again without the chat may only carry another time.
        if (chat == null && held?.lines?.lastOrNull()?.text == text) return skip("already shown to you")
        // One message in two alerts, as when an app posts a short one first and the full chat after it.
        val twice = PendingReplies.newestFirst().any { (other, it) ->
            val newest = it.lines.last()
            other != conversation && it.contact == contact && newest.text == text && abs(newest.at - last.timestamp) < SAME_MS
        }
        if (twice) return skip("already shown to you")
        val answered = PendingReplies.answeredAt(conversation)
        // Everything they sent since your last message, not only the newest one.
        val fresh = style.messages.takeLastWhile { !fromMe(it) }
            .filter { it === last || (it.person?.name?.toString()?.trim() == name && it.timestamp > answered) }
            .map { Unread.Part(it.timestamp, it.text?.toString().orEmpty().trim()) }
            .filter { it.text.isNotEmpty() && !SensitiveFilter.isSensitive(it.text) }
            .filterNot { PendingReplies.isOurEcho(conversation, it.text, it.at) }
        val myLast = maxOf(answered, style.messages.lastOrNull(::fromMe)?.timestamp ?: 0L)
        val lines = Unread.merge(held?.takeUnless { it.seen }?.lines.orEmpty(), fresh, myLast)
        if (lines.isEmpty()) return skip("nothing new in it")

        val isNew = settings.markHandled(signature)
        val book = PeopleBook(this)
        if (isNew) book.said(name, "them", text)
        // Earlier ones that were never seen on their own.
        lines.filter { it.at != last.timestamp && settings.markHandled(signature(it.at, it.text)) }
            .forEach { book.said(name, "them", it.text) }
        if (handle == null) {
            settings.log("${channel.label} gave no reply button for $name.")
            return
        }

        // Nothing is sent from here. You are shown the message; it goes out only when you say or tap so.
        PendingReplies.shownIn(alertKey(sbn), conversation)
        val earlier = style.messages.dropLastWhile { !fromMe(it) }
            .map { ChatLine(fromMe(it), it.text?.toString().orEmpty()) }
        val suggest = isNew && settings.suggestReplies
        val timing = Timing(last.timestamp, sbn.postTime, now)
        val pending = Pending(
            contact, handle, signature, lines, now,
            history = earlier + lines.map { ChatLine(false, it.text) },
            timing = timing,
            note = if (suggest) WRITING else null,
        )
        PendingReplies.put(conversation, pending)
        if (!isNew) return
        Notifier.message(this, conversation, pending)
        val delay = timing.late(channel.label)?.let { " $it" }.orEmpty()
        settings.log("Showed a message from $name: ${timing.told(channel.label)}.$delay")
        if (suggest) writeSoon(conversation, signature, PAUSE_MS)
    }

    /** Whether the same chat also has an alert that carries its messages, which is read instead of this one. */
    private fun hasFullAlert(sbn: StatusBarNotification): Boolean {
        val title = sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return false
        return try {
            activeNotifications.orEmpty()
        } catch (e: SecurityException) {
            emptyArray()
        }.any {
            it.packageName == sbn.packageName && it.key != sbn.key &&
                it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == title &&
                it.notification.extras.containsKey(Notification.EXTRA_MESSAGES)
        }
    }

    /** The chat's lines read one by one, for an alert that holds them but not in the form Android's reader accepts. */
    private fun loose(notification: Notification): MessagingStyle? {
        val extras = notification.extras
        val lines = BundleCompat.getParcelableArray(extras, Notification.EXTRA_MESSAGES, Bundle::class.java)
            ?.filterIsInstance<Bundle>().orEmpty()
        if (lines.isEmpty()) return null
        val me = extras.getCharSequence(Notification.EXTRA_SELF_DISPLAY_NAME)?.ifBlank { null } ?: "Me"
        val style = MessagingStyle(Person.Builder().setName(me).build())
        for (line in lines) {
            val name = line.getCharSequence("sender")
                ?: BundleCompat.getParcelable(line, "sender_person", android.app.Person::class.java)?.name
            style.addMessage(line.getCharSequence("text"), line.getLong("time"), name?.let { Person.Builder().setName(it).build() })
        }
        return style.setGroupConversation(extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION))
    }

    /** What an alert is made of, for the Activity list: never its words, a name or a number. */
    private fun shape(notification: Notification): String {
        val extras = notification.extras
        val has = listOf(
            "title" to Notification.EXTRA_TITLE, "text" to Notification.EXTRA_TEXT, "bigText" to Notification.EXTRA_BIG_TEXT,
            "lines" to Notification.EXTRA_TEXT_LINES, "messages" to Notification.EXTRA_MESSAGES,
            "user" to Notification.EXTRA_MESSAGING_PERSON,
        ).filter { extras.get(it.second) != null }.joinToString("+") { it.first }
        val actions = notification.actions.orEmpty()
        return listOf(
            extras.getString(Notification.EXTRA_TEMPLATE)?.substringAfterLast('$') ?: "no style",
            "category ${notification.category ?: "none"}",
            "has ${has.ifEmpty { "nothing" }}",
            "${actions.size} buttons, ${actions.count { !it.remoteInputs.isNullOrEmpty() }} for typing",
            "${Notification.WearableExtender(notification).actions.size} watch buttons",
            if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) "heading" else "single",
            // A chat's own channel may have a number in its name.
            "channel ${notification.channelId.orEmpty().filter { it.isLetter() || it == '_' }.take(24)}",
        ).joinToString(", ")
    }

    /** The message in an alert that doesn't carry the chat, in the form the rest of this expects. */
    private fun plain(sbn: StatusBarNotification, channel: Channel, canReply: Boolean): MessagingStyle? {
        val notification = sbn.notification
        val extras = notification.extras
        fun words(key: String) = extras.getCharSequence(key)?.toString().orEmpty()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        val text = lines?.lastOrNull()?.toString() ?: words(Notification.EXTRA_BIG_TEXT).ifEmpty { words(Notification.EXTRA_TEXT) }
        val group = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION)
        val found = if (group) PlainAlert.Skip("group chat")
        else PlainAlert.read(channel.label, words(Notification.EXTRA_TITLE), text, canReply, notification.shortcutId)
        return when (found) {
            is PlainAlert.Message -> {
                val at = notification.`when`.takeIf { it > 0 } ?: sbn.postTime
                val sender = Person.Builder().setName(found.name).build()
                MessagingStyle(Person.Builder().setName("Me").build()).addMessage(found.text, at, sender)
            }
            is PlainAlert.Skip -> {
                settings.log("Skipped a ${channel.label} notification: ${found.why} (${shape(notification)}).")
                // Marked as a message, yet it can't be answered: worth telling you, not only the list.
                if (found.fix == null && !canReply && notification.category == Notification.CATEGORY_MESSAGE) {
                    settings.replyTrouble = "${channel.label} showed a message without a reply button, so Chintu couldn't " +
                        "answer it. The details are in the Activity list at the bottom of Setup."
                }
                found.fix?.let { settings.replyTrouble = it }
                null
            }
        }
    }

    /** Writes the reply now, with the app closed and the screen off, so it is ready when you look. */
    private fun writeSoon(conversation: String, signature: String, pause: Long) {
        // Without this the processor sleeps again as soon as the alert is posted, and the model waits with it.
        val awake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "chintu:draft")
            .apply { setReferenceCounted(false) }
        awake.acquire(AWAKE_MS)
        // People often send a thought in pieces: wait a moment so the reply is written once, for all of them.
        val due = SystemClock.elapsedRealtime() + pause
        worker.schedule({
            try {
                val heldUp = SystemClock.elapsedRealtime() - due
                if (heldUp > HELD_MS) settings.log("The phone paused Chintu for ${heldUp / 1000} s. Allow autostart and unrestricted battery.")
                // An earlier draft may have used up the time.
                awake.acquire(AWAKE_MS)
                suggest(conversation, signature)
            } catch (e: Throwable) {
                // Anything else would be swallowed by the executor, and the alert would say "writing" for good.
                explain(conversation, signature, "Chintu failed: ${e.javaClass.simpleName} ${e.message.orEmpty().take(120)}")
            } finally {
                awake.release()
            }
        }, pause, TimeUnit.MILLISECONDS)
    }

    private fun suggest(conversation: String, signature: String) {
        // A newer message has replaced this one; suggest only for the latest.
        val waiting = PendingReplies.get(conversation)?.takeIf { it.signature == signature } ?: return
        // You may have switched this off, or chosen a hosted model, since the message came.
        if (!settings.suggestReplies) {
            PendingReplies.update(conversation, signature) { it.copy(note = null) }
                ?.let { Notifier.message(this, conversation, it, quiet = true) }
            return
        }
        val started = System.currentTimeMillis()
        fun wanted() = PendingReplies.get(conversation)?.signature == signature
        val timing = waiting.timing?.told(waiting.contact.channel.label)
        settings.writingReply = true
        writing.incrementAndGet()
        val language = PeopleBook(this).replyLanguage(waiting.contact.name, waiting.text)
        val client = LlmClient(this)
        val answer = try {
            client.answer(
                LlmProtocol.replyPrompt(language), LlmProtocol.transcript(waiting.history), LlmProtocol.REPLY_TOKENS,
                LlmClient.REPLY_PATIENCE_MS, ::wanted,
            )
        } catch (e: LlmException) {
            explain(conversation, signature, e.message!!)
            return
        } finally {
            if (writing.decrementAndGet() == 0) settings.writingReply = false
        }
        val reply = LlmProtocol.cleanReply(answer.text)
        if (reply.isEmpty()) return explain(conversation, signature, "The model returned an empty answer.")
        settings.replyTrouble = ""
        val pending = PendingReplies.update(conversation, signature) { it.copy(draft = reply, note = null) } ?: return
        val clock = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val why = answer.why.joinToString("") { " $it" }
        settings.log(
            "Reply to ${pending.contact.name} ready $clock, by ${client.called(answer.by)} in ${seconds(answer.tookMs)} s" +
                " (message ${timing ?: "time not known"}).$why",
        )
        // You opened the chat a while ago and have probably answered: leave the reply on the alert, without a pop-up.
        val answered = pending.seen && System.currentTimeMillis() - started > STALE_MS
        Notifier.message(this, conversation, pending, quiet = answered)
    }

    /** No reply: says why on the alert itself and on Chintu's home screen. */
    private fun explain(conversation: String, signature: String, reason: String) {
        // Null when a newer message has replaced it, or you answered: then nothing went wrong.
        val pending = PendingReplies.update(conversation, signature) { it.copy(note = "No reply written: $reason") } ?: return
        val timing = pending.timing?.let { " (message ${it.told(pending.contact.channel.label)})" }.orEmpty()
        settings.log("No reply suggested$timing: $reason")
        settings.replyTrouble = reason
        Notifier.message(this, conversation, pending, quiet = true)
    }

    private fun seconds(ms: Long) = String.format(Locale.US, "%.1f", ms / 1000.0)

    /** You are back at the phone: try once more for alerts whose reply could not be written, as when it was offline. */
    private fun retry() {
        if (!settings.suggestReplies) return
        PendingReplies.newestFirst()
            .filter { (_, it) -> it.draft == null && !it.seen && it.note != null && it.note != WRITING }
            .take(RETRIES).forEach { (conversation, it) -> begin(conversation, it.signature) }
    }

    private fun begin(conversation: String, signature: String) {
        PendingReplies.update(conversation, signature) { it.copy(note = WRITING) }
            ?.let { Notifier.message(this, conversation, it, quiet = true) } ?: return
        writeSoon(conversation, signature, 0)
    }

    /** Whether the phone ended Chintu in the middle of a reply, and what Android says about it. */
    private fun stoppedWhileWriting(): String? {
        // Still writing in this very process: Android only reconnected the listener.
        if (writing.get() > 0 || !settings.writingReply) return null
        settings.writingReply = false
        val why = if (Build.VERSION.SDK_INT < 30) null else
            getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull()?.reason
        return "the phone stopped Chintu while it was writing" + when (why) {
            ApplicationExitInfo.REASON_LOW_MEMORY -> " (not enough free memory). Choose Groq or Gemini in Setup, or close other apps."
            ApplicationExitInfo.REASON_CRASH_NATIVE -> " (the on-phone model crashed). Choose Groq or Gemini in Setup."
            else -> ". Allow unrestricted battery and autostart in Setup."
        }
    }

    companion object {
        private const val MAX_AGE_MS = 12 * 60 * 60_000L
        private const val PAUSE_MS = 1_000L
        private const val AWAKE_MS = 3 * 60_000L
        private const val SAME_MS = 60_000L
        private const val HELD_MS = 3_000L
        private const val STALE_MS = 15_000L
        private const val WRITERS = 3
        private const val RETRIES = 3
        private const val WRITING = "Writing a reply…"

        @Volatile
        private var running: ReplyListenerService? = null

        /** Replies being written right now. */
        private val writing = AtomicInteger()

        /** Whether Android is handing Chintu notifications right now; the permission alone doesn't say. */
        @Volatile
        var connected = false
            private set

        /** Writes the reply to a waiting message now. */
        fun write(conversation: String) {
            val service = running ?: return
            PendingReplies.get(conversation)?.let { service.begin(conversation, it.signature) }
        }

        /** Access is on but Android isn't connected: ask it to connect. */
        fun reconnect(context: Context) = requestRebind(ComponentName(context, ReplyListenerService::class.java))
    }
}
