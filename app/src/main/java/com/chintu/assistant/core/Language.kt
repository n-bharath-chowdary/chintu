package com.chintu.assistant.core

import java.lang.Character.UnicodeScript
import java.util.Locale

/**
 * A language Chintu can reply in. Replies are written in English letters; [script] is what the voice reads
 * when the model also gives the sentence in the language's own writing. Which language a message is in is
 * worked out with plain rules here, not by a model.
 */
enum class Language(
    val label: String,
    val tag: String,
    private val script: UnicodeScript,
    private val also: String = "",
    /** Everyday words as people type them in English letters. */
    private val words: String = "",
) {
    ENGLISH("English", "en-IN", UnicodeScript.LATIN),
    HINDI(
        "Hindi", "hi-IN", UnicodeScript.DEVANAGARI, "hinglish",
        "hai hain kya nahi nahin kaise kaisa kyun kyu aap tum tumhe mujhe mera meri hoon raha rahi rahe gaya gayi " +
            "accha achha theek thik bhai yaar abhi kahan kidhar karo karna karunga aaya aao aana chalo khana matlab " +
            "bahut thoda kuch hoga aaj kal",
    ),
    TELUGU(
        "Telugu", "te-IN", UnicodeScript.TELUGU, "tenglish|tinglish",
        "nuvvu meeru nenu naaku naku ela unnav unnava unnaru unnavu ledu enti emiti cheppu cheppandi repu ra ivala " +
            "eroju ekkada akkada ikkada vastunna vastunnava vasthunna chesav chesavu chestunnav tinnava kada avunu " +
            "kaadu bagunnava bagunnanu ayindi ayyindi sare kani inka konchem chala enduku eppudu nannu intiki",
    ),
    KANNADA(
        "Kannada", "kn-IN", UnicodeScript.KANNADA, "kanglish",
        "naanu nanu neenu ninu neevu hege hegide hegiddiya iddiya iddira idini iddini illa beda yaake yake yenu enu " +
            "maadu madu maadtidiya maadtiya gottu gothilla swalpa banni hogu hogona barthini bartini barthiya oota " +
            "aayta aytha ayta maga guru naale nale ba baa ivattu ninne elli alli illi yaavaga yavaga sari nimge " +
            "nanage namge",
    ),
    TAMIL(
        "Tamil", "ta-IN", UnicodeScript.TAMIL, "tanglish",
        "naan enna epdi eppadi irukka irukken irukkinga vaa sapten saptiya saaptiya illai venum venda poda machan " +
            "nalaikku inniki seri enga panra pannu sollu unakku enakku romba",
    ),
    MALAYALAM(
        "Malayalam", "ml-IN", UnicodeScript.MALAYALAM, "manglish",
        "njan ninte enthu entha sugamano evide aanu alle venda kazhicho parayu ningal enikku ninakku varumo " +
            "poyi aayi innu nale cheyyu",
    ),
    MARATHI(
        "Marathi", "mr-IN", UnicodeScript.DEVANAGARI, "",
        "kasa kashi aahe aahes kuthe kay mala tula udya jevlas zala zali nako tumhi amhi aaj kadhi",
    ),
    BENGALI(
        "Bengali", "bn-IN", UnicodeScript.BENGALI, "bangla|banglish",
        "ami tumi kemon acho achen bhalo khobor kothay kobe kheyecho achi hobe korbo korcho ekhon kalke",
    ),
    GUJARATI(
        "Gujarati", "gu-IN", UnicodeScript.GUJARATI, "",
        "kem cho chhe chho tame shu majama nathi kyare aavo thayu mane tane kaale",
    ),
    PUNJABI(
        "Punjabi", "pa-IN", UnicodeScript.GURMUKHI, "",
        "tusi tusin kiddan kithe paaji veere tuhada tuhanu menu mainu hunda karda oye hanji nahin changa",
    ),
    URDU("Urdu", "ur-IN", UnicodeScript.ARABIC),
    ODIA("Odia", "or-IN", UnicodeScript.ORIYA, "oriya"),
    ASSAMESE("Assamese", "as-IN", UnicodeScript.BENGALI),
    SPANISH("Spanish", "es-ES", UnicodeScript.LATIN),
    FRENCH("French", "fr-FR", UnicodeScript.LATIN),
    GERMAN("German", "de-DE", UnicodeScript.LATIN),
    PORTUGUESE("Portuguese", "pt-BR", UnicodeScript.LATIN),
    INDONESIAN("Indonesian", "id-ID", UnicodeScript.LATIN),
    ARABIC("Arabic", "ar-SA", UnicodeScript.ARABIC),
    RUSSIAN("Russian", "ru-RU", UnicodeScript.CYRILLIC),
    CHINESE("Chinese", "zh-CN", UnicodeScript.HAN, "mandarin"),
    JAPANESE("Japanese", "ja-JP", UnicodeScript.HIRAGANA),
    KOREAN("Korean", "ko-KR", UnicodeScript.HANGUL);

    val locale: Locale get() = Locale.forLanguageTag(tag)

    /** The language's name as its speakers write it. */
    val ownName: String get() = locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }
    private val markers by lazy { words.split(' ').filter { it.isNotEmpty() }.toSet() }

    /** How a prompt says which language to write. */
    val inWords: String
        get() = if (script == UnicodeScript.LATIN) "in $label" else
            "in $label written in English letters (romanized, the way people text), never in $label script"

    /** True when the language is normally written in another alphabet. */
    val hasOwnScript get() = script != UnicodeScript.LATIN

    companion object {
        /** The words that name a language when you speak, for a pattern. */
        val NAMES: String = entries.joinToString("|") {
            it.label.lowercase() + if (it.also.isEmpty()) "" else "|${it.also}"
        }

        fun named(said: String): Language? {
            val word = said.trim().lowercase()
            return entries.firstOrNull { word == it.label.lowercase() || word in it.also.split('|') }
        }

        /** The language whose own writing [text] uses, or null for English letters. */
        fun ofScript(text: String): Language? {
            var at = 0
            while (at < text.length) {
                val point = text.codePointAt(at)
                at += Character.charCount(point)
                if (!Character.isLetter(point)) continue
                var script = UnicodeScript.of(point)
                if (script == UnicodeScript.KATAKANA) script = UnicodeScript.HIRAGANA
                if (script != UnicodeScript.LATIN) entries.firstOrNull { it.script == script }?.let { return it }
            }
            return null
        }

        private val ENGLISH_WORDS = setOf(
            "the", "is", "are", "you", "what", "where", "when", "how", "why", "can", "will", "have", "has", "this",
            "that", "please", "thanks", "tomorrow", "today", "coming", "did", "does", "your", "my", "not", "we",
        )

        /** The language of a message, or null when it is too short or mixed to say. */
        fun detect(text: String): Language? {
            ofScript(text)?.let { return it }
            val said = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.toSet()
            val scores = entries.map { it to said.count(it.markers::contains) }.sortedByDescending { it.second }
            val (best, score) = scores[0]
            if (score >= 2 && score > scores[1].second) return best
            return ENGLISH.takeIf { score == 0 && said.count(ENGLISH_WORDS::contains) >= 2 }
        }

        /**
         * The language to draft a reply in: what you set for that person, else what this message is written in,
         * else what they wrote before, else yours. Null leaves it to the model to match the message.
         */
        fun forReply(told: Language?, message: String, heard: Language?, mine: Language?): Language? {
            if (told != null) return told
            val now = detect(message)
            // Hindi and Marathi share an alphabet; what they usually write settles it.
            if (now != null && heard != null && ofScript(message) != null && now.script == heard.script) return heard
            return now ?: heard ?: mine
        }
    }
}
