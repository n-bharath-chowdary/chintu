package com.chintu.assistant.reply

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.chintu.assistant.core.Contact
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
    val text: String,
    val at: Long,
    val draft: String? = null,
)

/**
 * Latest unanswered message per conversation. In memory only: reply buttons can't be saved,
 * and message text should not be written to disk.
 */
object PendingReplies {
    private val byConversation = ConcurrentHashMap<String, Pending>()
    private val sent = ConcurrentHashMap<String, Pair<String, Long>>()
    private const val ECHO_WINDOW_MS = 30_000L

    fun put(conversation: String, pending: Pending) = byConversation.put(conversation, pending)
    fun get(conversation: String): Pending? = byConversation[conversation]
    fun newestFirst(): List<Pair<String, Pending>> = byConversation.map { it.key to it.value }.sortedByDescending { it.second.at }
    fun remove(conversation: String): Pending? = byConversation.remove(conversation)

    fun rememberSent(conversation: String, text: String) { sent[conversation] = text to System.currentTimeMillis() }

    /** Some apps re-post our own reply as if it were new. Only just after sending, so a later "ok" still counts. */
    fun isOurEcho(conversation: String, text: String): Boolean {
        val (sentText, at) = sent[conversation] ?: return false
        return sentText == text && System.currentTimeMillis() - at < ECHO_WINDOW_MS
    }
}
