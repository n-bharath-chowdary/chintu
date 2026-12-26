package com.chintu.assistant.assist

import android.app.PendingIntent
import android.content.Context
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.People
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
            val name = ReplyText.match(aliased(from), found.map { it.second.contact.name })?.first
            found = found.filter { it.second.contact.name == name }
        }
        val chosen = found.take(if (all) 3 else 1)
        val newest = chosen.firstOrNull()
            ?: return from?.let { PeopleBook(context).lastHeard(it) ?: "No new messages from $it." } ?: "No new messages."
        Contacts.drop()
        lastRead = newest.first
        shown = newest.first
        listenNext = true
        val words = chosen.reversed().joinToString(" ") {
            val text = it.second.text.trim()
            "${it.second.contact.name} says: $text" + if (text.lastOrNull() in listOf('.', '?', '!')) "" else "."
        }
        val noted = PeopleBook(context).brief(newest.second.contact.name)?.let { " You noted: $it." }.orEmpty()
        return "$words$noted Say reply to answer."
    }

    fun reply(text: String? = null, to: String? = null, conversation: String? = null): String {
        val all = PendingReplies.newestFirst()
        var words = text
        val target = when {
            conversation != null -> all.firstOrNull { it.first == conversation }
            to != null -> ReplyText.match(aliased(to), all.map { it.second.contact.name })?.let { (name, rest) ->
                words = listOfNotNull(rest, text).joinToString(" ").ifEmpty { null }
                all.firstOrNull { it.second.contact.name == name }
            }
            else -> all.firstOrNull { it.first == lastRead } ?: all.firstOrNull()
        } ?: return "There's no message" + (to?.let { " from $it" } ?: "") + " to reply to."
        val name = target.second.contact.name
        Contacts.drop()
        shown = target.first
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
        // A plain "hello" is not a command: it can be the new wording of the reply.
        val parsed = CommandParser.parse(said)
        if (parsed !is Command.Unknown && parsed !is Command.Say && parsed !is Command.SmallTalk && parsed != Command.Greet) {
            waiting = null
            return null
        }
        return confirm(now.conversation, name, said)
    }

    /** "mom" or "my boss tomorrow" with the contact's saved name in place of what you call them. */
    private fun aliased(said: String): String {
        val words = said.trim().removePrefix("my ").split(' ')
        val name = Settings(context).aliases[People.key(words[0])] ?: return said
        return (listOf(name) + words.drop(1)).joinToString(" ")
    }

    private fun confirm(conversation: String, name: String, said: String): String {
        val draft = ReplyText.tidy(said)
        waiting = Waiting(conversation, draft)
        listenNext = true
        return "To $name: $draft. Say send or cancel."
    }

    /** A reply you tapped: the tap is your "send". */
    fun send(conversation: String, text: String): String {
        waiting = null
        val pending = PendingReplies.get(conversation) ?: return "That message is gone. Reply in the app."
        return try {
            pending.handle.send(context, text)
            PendingReplies.rememberSent(conversation, text)
            PeopleBook(context).said(pending.contact.name, "me", text)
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
        private var shown: String? = null

        /** Once after a message is read or answered: the chat to offer replies for. */
        fun takeShown() = shown.also { shown = null }

        /** True once after something that expects a spoken answer. */
        fun takeListen() = listenNext.also { listenNext = false }
    }
}
