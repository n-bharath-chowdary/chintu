package com.chintu.assistant.core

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
 * One form for a name or number, so that "+91 98765 43210" equals "9876543210".
 */
object AllowList {
    private val phoneLike = Regex("^\\+?[0-9 ()\\-]{7,}$")

    fun key(name: String): String {
        val trimmed = name.trim()
        return if (phoneLike.matches(trimmed)) "#" + trimmed.filter(Char::isDigit).takeLast(10)
        else trimmed.lowercase().replace(Regex("\\s+"), " ")
    }
}
