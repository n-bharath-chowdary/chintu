package com.chintu.assistant.core

/** What "remember ..." means. Plain rules, so nothing depends on the model getting it right. */
sealed interface Fact {
    data class MusicApp(val app: String) : Fact
    /** "Lakshmi is my mom": saying "mom" later means Lakshmi. */
    data class Alias(val alias: String, val target: String) : Fact
    data class Note(val text: String) : Fact

    companion object {
        private val musicFirst = Regex("^(.+?) is (?:my |the )?(?:favou?rite |default )?music (?:app|player)\\b.*$", RegexOption.IGNORE_CASE)
        private val musicLast = Regex("^my (?:favou?rite |default )?music (?:app|player) is (.+)$", RegexOption.IGNORE_CASE)
        private val alias = Regex("^(.+?) is my (.+)$", RegexOption.IGNORE_CASE)

        fun read(text: String): Fact {
            val said = text.trim().trimEnd('.', '!')
            (musicFirst.matchEntire(said) ?: musicLast.matchEntire(said))?.let {
                return MusicApp(it.groupValues[1].substringBefore(" and ").substringBefore(",").trim())
            }
            alias.matchEntire(said)?.let { return Alias(it.groupValues[2].trim().lowercase(), it.groupValues[1].trim()) }
            return Note(said)
        }
    }
}
