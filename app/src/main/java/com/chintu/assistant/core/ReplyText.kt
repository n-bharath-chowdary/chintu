package com.chintu.assistant.core

/** The rules for a dictated reply: nothing is sent until you have heard it and said so. */
object ReplyText {
    private val yes = Regex("^(?:(?:yes|ok|okay|yeah)[\\s,]*)?(?:send(?: it| this| that| the message)?|confirm)$|^(?:yes|confirm)$")
    private val no = Regex("^(?:no|cancel(?: it)?|stop|leave it|forget it|(?:no[\\s,]*)?(?:don't|do not|dont) send(?: it)?)$")
    private val alone = Regex("\\bi\\b")

    private fun plain(said: String) = said.trim().trimEnd('.', '!', ',').trim().lowercase()

    fun isYes(said: String) = yes.matches(plain(said))
    fun isNo(said: String) = no.matches(plain(said))

    /** Speech comes without a capital first letter and with a small "i". */
    fun tidy(said: String): String =
        said.trim().replace(Regex("\\s+"), " ").replace(alone, "I").replaceFirstChar { it.uppercase() }

    /**
     * Which of [names] "reply to ..." meant, and any words that came after the name. A first name is enough
     * when only one waiting sender has it.
     */
    fun match(said: String, names: List<String>): Pair<String, String?>? {
        val wanted = said.trim().lowercase()
        names.firstOrNull { it.lowercase() == wanted }?.let { return it to null }
        names.filter { wanted.startsWith(it.lowercase() + " ") }.maxByOrNull { it.length }
            ?.let { return it to said.trim().substring(it.length).trim() }
        names.filter { it.lowercase().startsWith("$wanted ") }.distinct().singleOrNull()?.let { return it to null }
        val first = wanted.substringBefore(' ')
        val rest = said.trim().substringAfter(' ', "").trim()
        return names.filter { it.lowercase().substringBefore(' ') == first }.distinct().singleOrNull()
            ?.let { it to rest.ifEmpty { null } }
    }
}
