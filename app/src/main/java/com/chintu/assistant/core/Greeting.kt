package com.chintu.assistant.core

/** What Chintu says when you greet it, and how it learns your name. Fixed lines, no model. */
object Greeting {
    const val ASK_NAME = "Hi, I'm Chintu. What's your name?"

    /** The line as shown, and in the language's own writing for the voice. */
    fun hello(name: String, language: Language?): Command.Say {
        val (shown, spoken) = when (language) {
            Language.HINDI -> "Namaste %s, main kaise madad karoon?" to "नमस्ते %s, मैं कैसे मदद करूँ?"
            Language.TELUGU -> "Namaskaram %s, nenu ela sahayam cheyagalanu?" to "నమస్కారం %s, నేను ఎలా సహాయం చేయగలను?"
            Language.KANNADA -> "Namaskara %s, naanu hege sahaya maadali?" to "ನಮಸ್ಕಾರ %s, ನಾನು ಹೇಗೆ ಸಹಾಯ ಮಾಡಲಿ?"
            Language.TAMIL -> "Vanakkam %s, naan eppadi udhava mudiyum?" to "வணக்கம் %s, நான் எப்படி உதவ முடியும்?"
            Language.MALAYALAM -> "Namaskaram %s, njan engane sahayikkanam?" to "നമസ്കാരം %s, ഞാൻ എങ്ങനെ സഹായിക്കണം?"
            Language.MARATHI -> "Namaskar %s, mi kashi madat karu?" to "नमस्कार %s, मी कशी मदत करू?"
            Language.BENGALI -> "Nomoshkar %s, ami kibhabe sahajjo korte pari?" to "নমস্কার %s, আমি কীভাবে সাহায্য করতে পারি?"
            Language.GUJARATI -> "Namaste %s, hu kevi rite madad karu?" to "નમસ્તે %s, હું કેવી રીતે મદદ કરું?"
            Language.PUNJABI -> "Sat Sri Akal %s, main kiven madad karan?" to "ਸਤ ਸ੍ਰੀ ਅਕਾਲ %s, ਮੈਂ ਕਿਵੇਂ ਮਦਦ ਕਰਾਂ?"
            else -> "Hello %s, how can I help you today?" to null
        }
        return Command.Say(shown.format(name), spoken?.format(name))
    }

    private val lead = Regex("^(?:(?:oh|um|uh)[\\s,]+)?(?:(?:my name is|my name's|i am|i'm|it is|it's|this is|call me)\\s+)?", RegexOption.IGNORE_CASE)
    // "My name is" in Kannada, Telugu, Hindi and Tamil.
    private val ownLead = Regex("^(?:ನನ್ನ ಹೆಸರು|నా పేరు|मेरा नाम|என் (?:பேர்|பெயர்))\\s+")
    private val ownTail = Regex("\\s+(?:है|हैं)$")
    private val notAName = setOf(
        "yes", "no", "nothing", "skip", "stop", "cancel", "ok", "okay", "what", "who", "how", "why", "when", "where",
        "tell", "can", "is", "are", "do", "give", "show", "not", "never", "later",
    )

    /** The name in an answer to "What's your name?", or null when it doesn't look like one. */
    fun name(said: String): String? {
        val words = said.trim().trimEnd('.', '!', ',', '।').trim().replaceFirst(lead, "").replaceFirst(ownLead, "").replace(ownTail, "").split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size !in 1..3 || words[0].lowercase() in notAName) return null
        val name = words.joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
        val letters = name.all { it.isLetter() || it == ' ' || it == '.' || Character.getType(it) in MARKS }
        return name.takeIf { letters && it.length <= 30 }
    }

    private val MARKS = setOf(Character.NON_SPACING_MARK.toInt(), Character.COMBINING_SPACING_MARK.toInt())
}
