package com.chintu.assistant.core

/** Cuts an email down to what the sender actually wrote, to send fewer tokens and less data. */
object MailText {
    const val MAX_BODY = 2000

    /** Google's app passwords are 16 letters; anything else is someone's real password. */
    fun isAppPassword(text: String) = text.length == 16 && text.all { it in 'a'..'z' || it in 'A'..'Z' }
    private val quoteStart = Regex("^(On .{5,200} wrote:|-{2,}\\s*(Original|Forwarded) [Mm]essage\\s*-{2,}|From: .+@.+)\\s*$")

    fun trim(body: String): String {
        val kept = mutableListOf<String>()
        for (line in body.replace("\r", "").split('\n')) {
            if (line == "-- " || line == "--" || quoteStart.matches(line.trim())) break
            if (!line.trimStart().startsWith(">")) kept += line.trimEnd()
        }
        return kept.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim().take(MAX_BODY)
    }

    fun fromHtml(html: String): String =
        html.replace(Regex("(?is)<(style|script|head|blockquote)\\b.*?</\\1>"), " ")
            .replace(Regex("(?i)<(br|/p|/div|/li|/tr)\\b[^>]*>"), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
            .replace(Regex("[ \t]+"), " ")
            .replace(Regex("\n\\s*\n+"), "\n\n")
            .trim()

    fun forModel(from: String, subject: String, body: String): String =
        "From: $from\nSubject: $subject\n\n${trim(body)}"
}
