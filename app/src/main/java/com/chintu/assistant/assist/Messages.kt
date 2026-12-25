package com.chintu.assistant.assist

import android.app.PendingIntent
import android.content.Context
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.ReplyText
import com.chintu.assistant.data.Settings
import com.chintu.assistant.reply.Notifier
import com.chintu.assistant.reply.PendingReplies

/**
 * Reading and answering the waiting chat messages by voice. This is the only way Chintu sends a chat message
 * besides your tap on a notification, and it always waits for "send".
 */
class Messages(private val context: Context) {
    private data class Waiting(val conversation: String, val draft: String?, val since: Long = System.currentTimeMillis())

    fun read(from: String? = null, all: Boolean = false, conversation: String? = null): String {
        var found = PendingReplies.newestFirst()
        if (conversation != null) found = found.filter { it.first == conversation }
        if (from != null) {
            val name = ReplyText.match(from, found.map { it.second.contact.name })?.first
            found = found.filter { it.second.contact.name == name }
        }
        val chosen = found.take(if (all) 3 else 1)
        val newest = chosen.firstOrNull() ?: return "No new messages" + (from?.let { " from $it" } ?: "") + "."
        lastRead = newest.first
        listenNext = true
        val words = chosen.reversed().joinToString(" ") { "${it.second.contact.name} says: ${it.second.text}." }
        return "$words Say reply to answer."
    }

    fun reply(text: String? = null, to: String? = null, conversation: String? = null): String {
        val all = PendingReplies.newestFirst()
        var words = text
        val target = when {
            conversation != null -> all.firstOrNull { it.first == conversation }
            to != null -> ReplyText.match(to, all.map { it.second.contact.name })?.let { (name, rest) ->
                words = listOfNotNull(rest, text).joinToString(" ").ifEmpty { null }
                all.firstOrNull { it.second.contact.name == name }
            }
            else -> all.firstOrNull { it.first == lastRead } ?: all.firstOrNull()
        } ?: return "There's no message" + (to?.let { " from $it" } ?: "") + " to reply to."
        val name = target.second.contact.name
        return words?.let { confirm(target.first, name, it) } ?: run {
            waiting = Waiting(target.first, null)
            listenNext = true
            "What should I say to $name?"
        }
    }

    /** The next words, while Chintu is waiting for a message or for "send". Null when it isn't. */
    fun answer(said: String): String? {
        val now = waiting?.takeIf { System.currentTimeMillis() - it.since < WAIT_MS } ?: return null
        if (ReplyText.isNo(said)) {
            waiting = null
            return "Okay, nothing sent."
        }
        val name = PendingReplies.get(now.conversation)?.contact?.name ?: run {
            waiting = null
            return "That message is gone. Reply in the app."
        }
        if (now.draft == null) return confirm(now.conversation, name, said)
        if (ReplyText.isYes(said)) return send(now.conversation, now.draft)
        // Another command drops the reply; other words replace it.
        if (CommandParser.parse(said) !is Command.Unknown) {
            waiting = null
            return null
        }
        return confirm(now.conversation, name, said)
    }

    private fun confirm(conversation: String, name: String, said: String): String {
        val draft = ReplyText.tidy(said)
        waiting = Waiting(conversation, draft)
        listenNext = true
        return "To $name: $draft. Say send or cancel."
    }

    private fun send(conversation: String, text: String): String {
        waiting = null
        val pending = PendingReplies.get(conversation) ?: return "That message is gone. Reply in the app."
        return try {
            pending.handle.send(context, text)
            PendingReplies.rememberSent(conversation, text)
            PendingReplies.remove(conversation)
            Notifier.cancel(context, conversation)
            Settings(context).log("Sent your reply to ${pending.contact.name} (${pending.contact.channel.label}).")
            "Sent to ${pending.contact.name}."
        } catch (e: PendingIntent.CanceledException) {
            Settings(context).log("Send failed: ${pending.contact.channel.label} withdrew the reply button.")
            "I couldn't send it. Open ${pending.contact.channel.label} and reply there."
        }
    }

    companion object {
        private const val WAIT_MS = 120_000L
        private var waiting: Waiting? = null
        private var lastRead: String? = null
        private var listenNext = false

        /** True once after something that expects a spoken answer. */
        fun takeListen() = listenNext.also { listenNext = false }
    }
}
