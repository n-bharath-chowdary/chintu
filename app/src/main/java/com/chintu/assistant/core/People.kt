package com.chintu.assistant.core

sealed interface PersonMatch {
    data class Found(val name: String) : PersonMatch
    data class Several(val names: List<String>) : PersonMatch
    data object None : PersonMatch
}

/**
 * Finds who a spoken name means. Stricter than matching apps: a wrong call can't be taken back, so
 * only a whole name or a whole word of it counts. "Mom" never reaches "Momin".
 */
object People {
    // Emoji, hearts and punctuation around a saved name are ignored.
    private fun words(name: String) =
        name.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }

    fun match(spoken: String, names: Collection<String>): PersonMatch {
        val wanted = words(spoken)
        if (wanted.isEmpty()) return PersonMatch.None
        val whole = names.filter { words(it) == wanted }
        val hits = whole.ifEmpty { names.filter { words(it).containsAll(wanted) } }.distinct()
        return when (hits.size) {
            0 -> PersonMatch.None
            1 -> PersonMatch.Found(hits[0])
            else -> PersonMatch.Several(hits.sorted())
        }
    }

    const val RELATIONS = "mom|mum|mummy|mommy|mother|amma|dad|daddy|father|nanna|papa|appa|wife|husband|" +
        "brother|sister|anna|akka|thammudu|chelli|son|daughter|uncle|aunt|aunty|grandma|grandpa|" +
        "boss|manager|doctor|best friend|girlfriend|boyfriend|partner|driver|landlord"

    fun isRelation(said: String) = Regex(RELATIONS, RegexOption.IGNORE_CASE).matches(said.trim())

    /** One key for the words that mean the same person. */
    fun key(said: String): String = when (val word = said.trim().lowercase().removePrefix("my ")) {
        "mum", "mummy", "mommy", "mother", "amma" -> "mom"
        "daddy", "father", "nanna", "papa", "appa" -> "dad"
        else -> word
    }

    /** "it's Lakshmi" answers "who is mom?" with "Lakshmi". */
    fun answer(said: String): String = said.trim().trimEnd('.', '!', '?')
        .replaceFirst(Regex("^(?:(?:it's|its|it is|that's|that is|call|(?:his|her|their) name is)\\s+)", RegexOption.IGNORE_CASE), "")
        .trim()

    /** A phone number spoken or typed, or null. */
    fun number(said: String): String? =
        said.filter { it.isDigit() || it == '+' }.takeIf { digits -> digits.count(Char::isDigit) >= 8 && said.none(Char::isLetter) }
}
