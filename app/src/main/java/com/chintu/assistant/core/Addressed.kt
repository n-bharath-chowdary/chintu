package com.chintu.assistant.core

/**
 * Takes "send Ravi okay, good" apart into who it is for and the message itself, so the order to Chintu is never
 * part of what is sent. English, and Kannada, Telugu, Hindi and Tamil in their own writing or in English letters.
 * Fixed rules, no model. Whatever comes out is still read back and waits for "send".
 */
object Addressed {
    /** Someone with a message waiting. [saidAs] is another way you may name them: "mom" for Lakshmi. */
    data class Person(val name: String, val saidAs: String = name)

    sealed interface Result
    /** [name] null means "him" or "her". [text] null means only the person was named. */
    data class To(val name: String?, val text: String?) : Result
    /** The name fits more than one of them. */
    data class Several(val names: List<String>) : Result

    private class Word(val start: Int, val end: Int, val bare: String, val key: String, val possessive: Boolean)
    /** The people a stretch of words may name, and the word after them. */
    private class Named(val names: List<String>, val next: Int, val distance: Int)

    private fun keys(words: String) = words.split(' ').map(Sound::key).toSet()

    private val lead = keys("hey hi ok okay no yes chintu ಚಿಂಟು చింటు चिंटू சிண்டு please just now then so")
    private val send = keys("send text message msg ಸೆಂಡ್ సెండ్ सेंड சென்ட் செண்ட்")
    private val tell = keys("tell")
    private val noun = keys("message msg text reply")
    private val article = setOf("a", Sound.key("the"))
    private val to = keys("to ಟು టు टू டு")
    private val replyVerb = keys("reply respond write say")
    private val him = keys("him her")

    // Whom it is for, joined to the name or as the next word: "Ravige", "Ravi ko", "ரவிக்கு".
    private val dative = keys("avarige nige lige ige ge ki ku ko ukku vukku kku kitta")
    private val toHim = keys("avanige avalige avarige ataniki ameki usko unko avanukku avalukku avarukku")
    private val sendVerb = keys(
        "kalisu kalsu kaluhisu kalisi kaluhisi pampu pampinchu pampandi pampinchandi bhejo bhejna bhejiye " +
            "anuppu anuppunga send ಸೆಂಡ್ సెండ్ सेंड சென்ட் செண்ட்",
    )
    private val sayVerb = keys("helu heli cheppu cheppandi bolo boliye bolna kaho kehna sollu sollunga")
    private val loan = keys("send message mesej मैसेज msg text reply riplai रिप्लाई ಸೆಂಡ್ సెండ్ सेंड சென்ட் செண்ட்")
    private val doIt = keys("maadu maadi cheyi chey cheyandi karo karna kijiye pannu pannunga pettu ivvu kodu")
    // "bhej do", "kar do": the second word.
    private val give = keys("do dena दो देना")
    private val half = keys("bhej bol keh भेज बोल कह")
    private val say = keys("bol keh बोल कह")
    private val saysBefore = keys("ki anta antha ani")
    private val saysAfter = keys("anta antha endu ani nu endru enru")

    private const val EDGE = " ,:;.-–—\"“”"

    private fun words(said: String) = Regex("\\S+").findAll(said).map {
        val bare = it.value.trim(',', '.', '!', '?', ':', ';', '"')
        Word(it.range.first, it.range.last + 1, bare, Sound.key(bare), Regex(".+['’]s", RegexOption.IGNORE_CASE).matches(bare))
    }.toList()

    /**
     * [people] are those with a message waiting. With [replyingTo], Chintu is already asking about that person,
     * so their name may be further off, and "tell Sita ..." about anyone else is part of the message.
     */
    fun read(said: String, people: List<Person>, replyingTo: String? = null): Result? {
        val words = words(said)
        var start = 0
        while (start < words.size && words[start].key in lead) start++
        return Reader(said, words, start, people, replyingTo).run { english() ?: indian() }
    }

    /** "Ravi" or "Ravi on my way", with the verb already taken off. */
    fun person(said: String, people: List<Person>): Result? {
        val words = words(said)
        return Reader(said, words, 0, people, null).run { named(0)?.let { result(it, text(it.next, words.size)) } }
    }

    private class Reader(
        val said: String, val words: List<Word>, val start: Int, val people: List<Person>, val replyingTo: String?,
    ) {
        private fun key(at: Int) = words.getOrNull(at)?.key.orEmpty()

        fun text(from: Int, until: Int): String? =
            if (from >= until) null
            else said.substring(words[from].start, words[until - 1].end).trimStart(*EDGE.toCharArray())
                .trimEnd(' ', ',', ':', ';', '-').ifEmpty { null }

        fun result(who: Named, text: String?): Result {
            val names = who.names.distinct()
            return if (names.size == 1) To(names[0], text) else Several(names)
        }

        /** The person named from word [at]. With [marked], the name must carry "to": "Ravige", "Ravi ko". */
        fun named(at: Int, marked: Boolean = false): Named? {
            val found = mutableListOf<Triple<Int, Named, String>>()
            for (person in people.distinct()) {
                val loose = person.name == replyingTo
                val parts = person.saidAs.split(Regex("[^\\p{L}\\p{M}\\p{N}\\u200c\\u200d]+")).filter { Sound.key(it).isNotEmpty() }
                // The whole name, its beginning, or any one word of it.
                val forms = (parts.indices.map { parts.take(it + 1) } + parts.filter { Sound.key(it).length > 2 }.map(::listOf)).distinct()
                for (form in forms) {
                    val best = fit(at, form, loose, marked) ?: continue
                    found += Triple(form.size, best, person.name)
                }
            }
            // The most of a name that fits, then the closest.
            val best = found.maxWithOrNull(compareBy({ it.first }, { -it.second.distance })) ?: return null
            val ties = found.filter { it.first == best.first && it.second.distance == best.second.distance }
            val names = ties.map { it.third }.distinct()
            return Named(if (replyingTo in names) listOf(replyingTo!!) else names, best.second.next, best.second.distance)
        }

        private fun fit(at: Int, form: List<String>, loose: Boolean, marked: Boolean): Named? {
            val whole = Sound.key(form.joinToString(""))
            // The same number of words, or a name the recogniser split in two.
            for (count in listOf(form.size, form.size + 1)) {
                val last = at + count - 1
                if (last >= words.size) return null
                val heard = (at..last).map(::key)
                if (heard.any { it.isEmpty() }) return null
                val lastWord = words[last]
                fun next(distance: Int?, after: Int) =
                    distance?.takeIf { count == form.size || it == 0 }?.let { Named(emptyList(), after, it) }
                val joined = Sound.key((at..last).joinToString("") { words[it].bare })
                if (!lastWord.possessive) {
                    val plain = Sound.distance(joined, whole, loose)
                    if (!marked) next(plain, last + 1)?.let { return it }
                    else if (key(last + 1) in dative) next(plain, last + 2)?.let { return it }
                }
                if (marked) {
                    dative.filter { joined.length > it.length + 1 && joined.endsWith(it) }
                        .mapNotNull { next(Sound.distance(joined.removeSuffix(it), whole, loose), last + 1) }
                        .minByOrNull { it.distance }?.let { return it }
                }
            }
            return null
        }

        fun english(): Result? {
            var at = start
            val sending = key(at) in send
            val telling = key(at) in tell
            // "Send Ravi that file" keeps its "that"; "tell Ravi that I'm late" doesn't.
            val that = key(at) !in sendVerb
            when {
                sending -> {
                    at++
                    // "send a message to Ravi"
                    val from = if (key(at) in article) at + 1 else at
                    if (key(from) in noun && key(from + 1) in to) at = from + 1
                }
                telling -> at++
                key(at) in replyVerb && key(at + 1) in to -> at++
                else -> return null
            }
            if (key(at) in to) at++
            if (key(at) == Sound.key("my")) at++
            if (key(at) in him && (at + 1 < words.size || replyingTo != null)) return To(null, text(says(at + 1, that), words.size))
            named(at)?.let { who ->
                if (!telling || replyingTo == null || replyingTo in who.names) {
                    return result(who, text(says(who.next, that), words.size))
                }
            }
            // "send okay good to Ravi"
            if (!sending) return null
            for (place in words.size - 2 downTo start + 2) {
                if (key(place) !in to) continue
                val who = named(place + 1)?.takeIf { it.next == words.size } ?: continue
                return result(who, text(start + 1, place))
            }
            return null
        }

        /** Past "saying", and "that" after "tell Ravi". */
        private fun says(at: Int, that: Boolean) = when {
            at + 1 >= words.size -> at
            key(at) == Sound.key("saying") || that && key(at) == Sound.key("that") -> at + 1
            else -> at
        }

        /** How many words the verb takes from [at], and whether it is "tell". */
        private fun verb(at: Int): Pair<Int, Boolean>? = when {
            key(at) in loan && key(at + 1) == Sound.key("kar") && key(at + 2) in give -> 3 to false
            key(at) in loan && key(at + 1) in doIt -> 2 to false
            key(at) in half && key(at + 1) in give -> 2 to (key(at) in say)
            key(at) in sendVerb -> 1 to false
            key(at) in sayVerb -> 1 to true
            else -> null
        }

        /** The verb the sentence ends with, as its first word. */
        private fun lastVerb(from: Int): Int? =
            (maxOf(from, words.size - 3) until words.size).firstOrNull { verb(it)?.first == words.size - it }

        private fun quoted(from: Int, until: Int) =
            text(from, if (until - 1 > from && key(until - 1) in saysAfter) until - 1 else until)
                // Tamil joins it to the last word: பேசலாம்னு.
                ?.replace(Regex("்னு$"), "்")

        fun indian(): Result? {
            fun mine(who: Named, verb: Int) = replyingTo == null || replyingTo in who.names || verb(verb)?.second == false
            val himFirst = Named(emptyList(), start + 1, 0).takeIf { key(start) in toHim }
            val first = himFirst ?: named(start, marked = true)
            if (first != null) {
                fun found(text: String?) = if (first === himFirst) To(null, text) else result(first, text)
                val opening = verb(first.next)
                val closing = lastVerb(first.next)
                val rest = first.next + (opening?.first ?: 0)
                // "Ravi ko bolo ki main aa raha hoon", then "Ravi ko main aa raha hoon bolo".
                if (opening != null && (first === himFirst || mine(first, first.next))) {
                    return found(text(if (key(rest) in saysBefore) rest + 1 else rest, words.size))
                }
                if (closing != null && (first === himFirst || mine(first, closing))) return found(quoted(first.next, closing))
            }
            // "Main aa raha hoon Ravi ko bhejo"
            val end = lastVerb(start) ?: return null
            for (place in maxOf(start + 1, end - 4) until end) {
                val who = named(place, marked = true)?.takeIf { it.next == end && mine(it, end) } ?: continue
                return result(who, quoted(start, place))
            }
            return null
        }
    }
}
