package com.chintu.assistant.core

/**
 * A rough spelling of how a word sounds, so a name the recogniser wrote as "Ravee" or "ರವಿ" still finds "Ravi".
 * Only for comparing words: never shown or sent.
 */
object Sound {
    // The Indian scripts' Unicode blocks share one layout, so one table by position in the block serves them all.
    private const val FIRST = 0x0900
    private const val LAST = 0x0D7F
    private const val BLOCK = 0x80
    private const val VIRAMA = 0x4D
    private val vowels = mapOf(
        0x05 to "a", 0x06 to "a", 0x07 to "i", 0x08 to "i", 0x09 to "u", 0x0A to "u", 0x0B to "ru",
        0x0E to "e", 0x0F to "e", 0x10 to "ai", 0x11 to "o", 0x12 to "o", 0x13 to "o", 0x14 to "au",
    )
    private val consonants = (0x15..0x39).zip(
        ("k kh g gh n ch ch j jh n t th d dh n t th d dh n n p ph b bh m y r r l l l v sh sh s h").split(' '),
    ).toMap()
    private val signs = mapOf(
        0x3E to "a", 0x3F to "i", 0x40 to "i", 0x41 to "u", 0x42 to "u", 0x43 to "ru", 0x45 to "e", 0x46 to "e",
        0x47 to "e", 0x48 to "ai", 0x49 to "o", 0x4A to "o", 0x4B to "o", 0x4C to "au",
    )
    private const val TAMIL = 5

    private fun latin(word: String): String {
        val out = StringBuilder()
        // The last letter was a consonant with no vowel sign yet, so an "a" follows it.
        var open = false
        var north = false
        for (c in word.lowercase()) {
            if (c.code !in FIRST..LAST) {
                if (c in "\u200c\u200d") continue
                if (open) out.append('a')
                open = false
                out.append(c)
                continue
            }
            val script = (c.code - FIRST) / BLOCK
            val at = (c.code - FIRST) % BLOCK
            north = script < 4
            val consonant = consonants[at]
            when {
                consonant != null -> {
                    if (open) out.append('a')
                    // Tamil writes "s" and "ch" with one letter.
                    out.append(if (script == TAMIL && consonant == "ch") "s" else consonant)
                    open = true
                }
                at in signs -> {
                    out.append(signs[at])
                    open = false
                }
                at == VIRAMA -> open = false
                else -> {
                    val sound = vowels[at] ?: if (at == 0x01 || at == 0x02) "n" else continue
                    if (open) out.append('a')
                    out.append(sound)
                    open = false
                }
            }
        }
        // Hindi and its neighbours don't say the last "a": राहुल is "Rahul".
        if (open && !north) out.append('a')
        return out.toString()
    }

    private val same = listOf(
        "sh" to "s", "th" to "t", "dh" to "d", "bh" to "b", "ph" to "f", "kh" to "k", "gh" to "g", "jh" to "j",
        "zh" to "l", "ch" to "#", "ck" to "k", "c" to "k", "#" to "c", "q" to "k", "x" to "ks",
        "ee" to "i", "oo" to "u", "w" to "v", "y" to "i", "z" to "j",
        // Tamil doesn't write these apart.
        "g" to "k", "d" to "t", "b" to "p", "mp" to "np",
    )

    fun key(word: String): String {
        var key = latin(word).filter { it.isLetter() }
        for ((from, to) in same) key = key.replace(from, to)
        return key.replace(Regex("(.)\\1+"), "$1")
    }

    private fun bones(key: String) = key.filterNot { it in "aeiou" }

    /** 0 for the same sound, 1 for a likely misspelling, null for another word. [loose] also forgives a consonant. */
    fun distance(heard: String, name: String, loose: Boolean): Int? {
        if (heard.isEmpty() || name.isEmpty()) return null
        if (heard == name) return 0
        // "Ram" and "Rama", "Kiran" and "Kirana".
        if (minOf(heard.length, name.length) >= 3 && heard.removeSuffix("a") == name.removeSuffix("a")) return 1
        if (minOf(heard.length, name.length) < 5 || heard[0] != name[0]) return null
        if (!loose && bones(heard) != bones(name)) return null
        return 1.takeIf { edits(heard, name) <= 1 }
    }

    private fun edits(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val next = IntArray(b.length + 1)
            next[0] = i + 1
            for (j in b.indices) {
                next[j + 1] = minOf(row[j + 1] + 1, next[j] + 1, row[j] + if (a[i] == b[j]) 0 else 1)
            }
            row = next
        }
        return row[b.length]
    }
}
