package com.chintu.assistant.core

/**
 * A messaging app's alert that carries only a title and a text, not the chat itself. WhatsApp posts some real
 * messages this way. Fixed rules decide whether it is one person's message.
 */
object PlainAlert {
    sealed interface Result
    data class Message(val name: String, val text: String) : Result
    /** Not a message to answer. [why] is for the Activity list: it never holds the alert's words. */
    data class Skip(val why: String, val fix: String? = null) : Result

    private val counted = Regex("\\s*\\(\\d+ [^)]*\\)$")
    private val hidden = Regex("(?:\\d+ )?new messages?", RegexOption.IGNORE_CASE)
    private val behind = Regex("you may have new messages.*", RegexOption.IGNORE_CASE)
    private val senderFirst = Regex("^[^:]{1,40}: .+")

    /** [chatId] is the app's own id for the chat, when it gives one; WhatsApp's groups end in "@g.us". */
    fun read(app: String, title: String, text: String, canReply: Boolean, chatId: String?): Result {
        val name = title.trim().replace(counted, "").trim()
        val words = text.trim()
        return when {
            behind.matches(words) || behind.matches(name) -> Skip(
                "$app couldn't fetch messages in the background",
                "$app couldn't fetch your messages in the background. In the phone's App info for $app, set battery " +
                    "to unrestricted and allow autostart.",
            )
            hidden.matches(words) -> Skip(
                "$app hides the message text",
                "$app hides the message text in its notifications, so Chintu can't read it. Turn on \"Show content in " +
                    "notifications\" under $app's App lock setting, and take the chat out of Locked chats.",
            )
            !canReply -> Skip("it has no reply button")
            name.isEmpty() || words.isEmpty() -> Skip("it has no text")
            name.equals(app, ignoreCase = true) -> Skip("it doesn't say who wrote")
            chatId?.endsWith("@g.us") == true -> Skip("group chat")
            // Without the chat's id, "Asha: hi" or "Asha @ Family" looks like a group, and is left alone.
            chatId?.contains('@') != true && (senderFirst.matches(words) || " @ " in name || ": " in name) ->
                Skip("it may be a group chat")
            else -> Message(name, words)
        }
    }
}
