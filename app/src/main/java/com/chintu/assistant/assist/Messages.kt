package com.chintu.assistant.assist

import android.app.PendingIntent
import android.content.Context
import com.chintu.assistant.core.Addressed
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
            val pending = it.second
            val sent = if (pending.lines.size > 1) "sent ${pending.lines.size} messages" else "says"
            "${pending.contact.name} $sent: ${pending.text}"
        }
        val noted = PeopleBook(context).brief(newest.second.contact.name)?.let { " You noted: $it." }.orEmpty()
        // Asked generally, also say who else is waiting.
        val others = if (from != null || conversation != null) emptyList() else
            found.drop(chosen.size).map { it.second.contact.name }.distinct().take(3)
        val also = if (others.isEmpty()) "" else " Also waiting: ${others.joinToString(", ")}."
        return "$words$noted$also Say reply to answer."
    }

    fun reply(text: String? = null, to: String? = null, conversation: String? = null): String {
        val all = PendingReplies.newestFirst()
        var words = text
        val target = when {
            conversation != null -> all.firstOrNull { it.first == conversation }
            to != null -> {
                val names = all.map { it.second.contact.name }
                val (name, rest) = ReplyText.match(aliased(to), names)
                    ?: when (val meant = Addressed.person(to, people())) {
                        is Addressed.To -> meant.name!! to meant.text
                        is Addressed.Several -> return which(meant)
                        null -> return "There's no message from $to to reply to."
                    }
                words = listOfNotNull(rest, text).joinToString(" ").ifEmpty { null }
                all.firstOrNull { it.second.contact.name == name }
            }
            else -> all.firstOrNull { it.first == lastRead } ?: all.firstOrNull()
        } ?: return "There's no message to reply to."
        val name = target.second.contact.name
        Contacts.drop()
        shown = target.first
        // "Reply" again after this means the same person.
        lastRead = target.first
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
        if (now.draft != null && ReplyText.isYes(said)) return send(now.conversation, now.draft)
        // "Send Ravi okay, good": only "okay, good" is the message.
        when (val meant = meant(said, replyingTo = name)) {
            is Addressed.To -> {
                if (meant.name != null && meant.name != name) return reply(meant.text, conversation = newest(meant.name))
                // Only the name: hear the reply again. It still takes a plain "send".
                val words = meant.text ?: now.draft ?: return reply(conversation = now.conversation)
                return confirm(now.conversation, name, words)
            }
            is Addressed.Several -> return which(meant)
            null -> {}
        }
        if (now.draft == null) return confirm(now.conversation, name, said)
        // Another command drops the reply; other words replace it.
        // A plain "hello" is not a command: it can be the new wording of the reply.
        val parsed = CommandParser.parse(said)
        // "Reply I'll be late" is new wording for the person being answered, whoever was read last.
        if (parsed is Command.ReplyMessage && parsed.to == null) return reply(parsed.text, conversation = now.conversation)
        if (parsed !is Command.Unknown && parsed !is Command.Say && parsed !is Command.SmallTalk && parsed != Command.Greet) {
            waiting = null
            return null
        }
        return confirm(now.conversation, name, said)
    }

    /**
     * "Send Ravi okay, good" with nothing being asked, for someone whose message is waiting. It is read back and
     * waits for "send". Null when it is about anything else.
     */
    fun addressed(said: String): String? {
        return when (val meant = meant(said)) {
            is Addressed.To -> if (meant.name == null) reply(meant.text) else reply(meant.text, conversation = newest(meant.name))
            is Addressed.Several -> which(meant)
            null -> null
        }
    }

    private fun meant(said: String, replyingTo: String? = null): Addressed.Result? {
        // "Message Ravi in Telugu" sets their language.
        if (CommandParser.parse(said) is Command.SetLanguage) return null
        return people().takeIf { it.isNotEmpty() }?.let { Addressed.read(said, it, replyingTo) }
    }

    private fun newest(name: String) = PendingReplies.newestFirst().firstOrNull { it.second.contact.name == name }?.first

    private fun which(several: Addressed.Several): String {
        // A reply that was waiting must not go out on the next "send": you were asking for someone else.
        waiting = null
        listenNext = true
        return "I have messages from ${several.names.take(4).joinToString(" and ")}. Say it again with the full name."
    }

    /** Everyone with a message waiting, also by what you call them. */
    private fun people(): List<Addressed.Person> {
        val names = PendingReplies.newestFirst().map { it.second.contact.name }.distinct()
        val aliases = Settings(context).aliases
        return names.map { Addressed.Person(it) } + aliases.filterValues { it in names }.flatMap { (alias, name) ->
            val same = People.RELATIONS.split('|').filter { People.key(it) == alias }
            (same + alias).distinct().map { Addressed.Person(name, it) }
        }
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
