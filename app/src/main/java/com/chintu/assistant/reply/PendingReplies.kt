package com.chintu.assistant.reply

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.chintu.assistant.core.ChatLine
import com.chintu.assistant.core.Contact
import com.chintu.assistant.core.Timing
import com.chintu.assistant.core.Unread
import java.util.concurrent.ConcurrentHashMap

/** The app's own reply button, borrowed from its notification. */
class ReplyHandle(private val intent: PendingIntent, private val inputs: Array<RemoteInput>) {
    /** Throws [PendingIntent.CanceledException] when the messaging app has withdrawn it. */
    fun send(context: Context, text: String) {
        val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
        val fill = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        RemoteInput.addResultsToIntent(inputs, fill, results)
        intent.send(context, 0, fill)
    }

    companion object {
        fun from(notification: Notification): ReplyHandle? {
            val actions = notification.actions.orEmpty().toList() +
                Notification.WearableExtender(notification).actions
            val usable = actions.filter { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
            val action = usable.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY }
                ?: usable.firstOrNull()
                ?: return null
            return ReplyHandle(action.actionIntent ?: return null, action.remoteInputs!!)
        }
    }
}

data class Pending(
    val contact: Contact,
    val handle: ReplyHandle,
    val signature: String,
    /** Everything from them that you haven't answered, oldest first. */
    val lines: List<Unread.Part>,
    val at: Long,
    val draft: String? = null,
    /** The messaging app took its alert away, so you have probably read these there. */
    val seen: Boolean = false,
    /** The chat as the model is given it, to write the reply or try again. */
    val history: List<ChatLine> = emptyList(),
    val timing: Timing? = null,
    /** What is happening with the suggested reply, for the alert: being written, or why there is none. */
    val note: String? = null,
) {
    val text: String get() = Unread.together(lines.map { it.text })
}

/**
 * Unanswered messages per conversation. In memory only: reply buttons can't be saved,
 * and message text should not be written to disk.
 */
object PendingReplies {
    private val byConversation = ConcurrentHashMap<String, Pending>()
    private val sent = ConcurrentHashMap<String, Pair<String, Long>>()
    private const val ECHO_WINDOW_MS = 30_000L
    /** Which conversation an alert's messages went to. Some apps post one alert for each text message. */
    private val alerts = ConcurrentHashMap<String, String>()

    fun conversationOf(alert: String): String? = alerts[alert]
    fun shownIn(alert: String, conversation: String) { alerts[alert] = conversation }

    fun seen(conversation: String) {
        byConversation.computeIfPresent(conversation) { _, pending -> pending.copy(seen = true) }
    }

    /** The messaging app shows it again, as when it takes an alert away only to replace it. */
    fun showing(conversation: String) {
        byConversation.computeIfPresent(conversation) { _, pending -> pending.copy(seen = false) }
    }

    /** Changes what is waiting, unless a newer message has replaced it. */
    fun update(conversation: String, signature: String, change: (Pending) -> Pending): Pending? =
        byConversation.computeIfPresent(conversation) { _, now -> if (now.signature == signature) change(now) else now }
            ?.takeIf { it.signature == signature }

    fun put(conversation: String, pending: Pending) = byConversation.put(conversation, pending)
    fun get(conversation: String): Pending? = byConversation[conversation]
    fun newestFirst(): List<Pair<String, Pending>> = byConversation.map { it.key to it.value }.sortedByDescending { it.second.at }
    fun remove(conversation: String): Pending? = byConversation.remove(conversation)

    fun rememberSent(conversation: String, text: String) { sent[conversation] = text to System.currentTimeMillis() }

    /** When Chintu last sent your reply there; what they sent before that has been answered. */
    fun answeredAt(conversation: String): Long = sent[conversation]?.second ?: 0

    /**
     * Some apps re-post our own reply as if it were theirs. Only for a message from just after sending, so a
     * later "ok" still counts.
     */
    fun isOurEcho(conversation: String, text: String, at: Long): Boolean {
        val (sentText, sentAt) = sent[conversation] ?: return false
        return sentText == text && at - sentAt in -ECHO_WINDOW_MS..ECHO_WINDOW_MS
    }
}
