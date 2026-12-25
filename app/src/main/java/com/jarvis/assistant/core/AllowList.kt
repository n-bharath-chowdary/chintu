package com.jarvis.assistant.core

enum class Channel(val label: String) { WHATSAPP("WhatsApp"), SMS("SMS") }

data class Contact(val channel: Channel, val name: String) {
    fun encode() = "${channel.name}\t$name"

    companion object {
        fun decode(s: String): Contact? {
            val parts = s.split('\t', limit = 2)
            val channel = Channel.entries.firstOrNull { it.name == parts[0] } ?: return null
            return parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { Contact(channel, it) }
        }
    }
}

/**
 * Exact-match allow-list. No partial matching: "Mom" must not allow "Mom Fashions".
 * Phone numbers are compared by digits so "+91 98765 43210" equals "9876543210".
 */
object AllowList {
    private val phoneLike = Regex("^\\+?[0-9 ()\\-]{7,}$")

    fun key(name: String): String {
        val trimmed = name.trim()
        return if (phoneLike.matches(trimmed)) "#" + trimmed.filter(Char::isDigit).takeLast(10)
        else trimmed.lowercase().replace(Regex("\\s+"), " ")
    }

    fun isAllowed(sender: Contact, allowed: Collection<Contact>): Boolean {
        // "~Name" is a self-chosen WhatsApp profile name of an unsaved number, so anyone can claim it.
        if (sender.name.trim().startsWith("~")) return false
        val wanted = key(sender.name)
        if (wanted.isEmpty() || wanted == "#") return false
        return allowed.any { it.channel == sender.channel && key(it.name) == wanted }
    }
}
