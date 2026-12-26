package com.chintu.assistant.core

/**
 * Greetings and everyday commands said in Kannada, Telugu, Hindi or Tamil, in their own writing (what the
 * phone's recogniser returns for those languages) or in English letters. Plain rules, no model.
 */
object IndianSpeech {
    private const val HELLO = "(?:hi|hello|hey|ಹಾಯ್|ಹಲೋ|ಹೆಲೋ|ಹೇ|ನಮಸ್ಕಾರ|హాయ్|హలో|హే|నమస్తే|నమస్కారం|" +
        "हाय|हेलो|हैलो|हलो|हे|नमस्ते|नमस्कार|ஹாய்|ஹலோ|ஹே|வணக்கம்|namaste|namaskara|namaskaram|vanakkam)"
    private const val NAME = "(?:chintu|ಚಿಂಟು|ಚಿಂಟೂ|చింటు|చింటూ|चिंटू|चिंटु|சிண்டு|சின்டு|சிந்து)"
    private val called = Regex("^(?:$HELLO(?: $NAME)?|$NAME)(?: |$)")

    private fun talk(pattern: String, language: Language?, kind: Talk) = Triple(Regex(pattern), language, kind)

    private val smallTalk = listOf(
        talk("(?:ನೀನು |ನೀವು )?(?:ಹೇಗಿ\\S*|ಹೇಗೆ ಇದ್ದೀ\\S*)", Language.KANNADA, Talk.HOW_ARE_YOU),
        talk("(?:neenu |neevu )?(?:hegidd?i\\S*|hegidd?ee\\S*|hege idd?i\\S*)", Language.KANNADA, Talk.HOW_ARE_YOU),
        talk("(?:ನಾನು |ನಾ )?ಚೆನ್ನಾಗಿ\\S*", Language.KANNADA, Talk.FINE),
        talk("(?:naanu |nanu |na )?chenn?agi\\S*", Language.KANNADA, Talk.FINE),
        talk("(?:నువ్వు |మీరు )?ఎలా (?:ఉన్న|వున్న)\\S*", Language.TELUGU, Talk.HOW_ARE_YOU),
        talk("(?:nuvvu |meeru )?ela unn?a\\S*", Language.TELUGU, Talk.HOW_ARE_YOU),
        talk("(?:నేను )?బాగున్నా\\S*", Language.TELUGU, Talk.FINE),
        talk("(?:nenu )?bagunna\\S*", Language.TELUGU, Talk.FINE),
        talk("(?:तुम |आप )?(?:कैसे|कैसा|कैसी) (?:हो|है|हैं)", Language.HINDI, Talk.HOW_ARE_YOU),
        talk("(?:tum |aap )?(?:kaise|kaisa|kaisi) (?:ho|hai|hain)", Language.HINDI, Talk.HOW_ARE_YOU),
        talk("(?:मैं )?(?:ठीक|अच्छा|अच्छी|बढ़िया) (?:हूँ|हूं)", Language.HINDI, Talk.FINE),
        talk("(?:நீ |நீங்க )?எப்படி ?இருக்\\S*", Language.TAMIL, Talk.HOW_ARE_YOU),
        talk("(?:nee |neenga )?(?:eppadi|epdi) irukk?\\S*", Language.TAMIL, Talk.HOW_ARE_YOU),
        talk("(?:நான் )?(?:நல்லா|நலமா) (?:இருக்\\S*)", Language.TAMIL, Talk.FINE),
        talk("how are you(?: doing)?|how(?:'s| is) it going", null, Talk.HOW_ARE_YOU),
    )

    /** Spoken names of common apps, as the recogniser may write them. */
    private val apps = mapOf(
        "WhatsApp" to "ವಾಟ್ಸಾಪ್|ವಾಟ್ಸ್ ಆಪ್|వాట్సాప్|व्हाट्सएप|व्हाट्सऐप|वाट्सएप|வாட்ஸ்அப்|வாட்ஸ்ஆப்",
        "YouTube" to "ಯೂಟ್ಯೂಬ್|యూట్యూబ్|यूट्यूब|யூடியூப்",
        "Instagram" to "ಇನ್ಸ್ಟಾಗ್ರಾಮ್|ఇన్స్టాగ్రామ్|इंस्टाग्राम|இன்ஸ்டாகிராம்",
        "Facebook" to "ಫೇಸ್ಬುಕ್|ఫేస్బుక్|फेसबुक|பேஸ்புக்",
        "Camera" to "ಕ್ಯಾಮೆರಾ|ಕ್ಯಾಮರಾ|కెమెరా|कैमरा|கேமரா",
        "Settings" to "ಸೆಟ್ಟಿಂಗ್ಸ್|సెట్టింగ్స్|सेटिंग्स|செட்டிங்ஸ்",
        "Maps" to "ಮ್ಯಾಪ್|ಮ್ಯಾಪ್ಸ್|మ్యాప్స్|मैप्स|மேப்ஸ்",
    ).flatMap { (app, said) -> said.split('|').map { it to app } }.toMap()

    private val relations = mapOf(
        "mom" to "ಅಮ್ಮ|అమ్మ|माँ|मां|मम्मी|அம்மா|amma|maa|mummy",
        "dad" to "ಅಪ್ಪ|నాన్న|पापा|पिताजी|அப்பா|appa|nanna|papa",
    ).flatMap { (relation, said) -> said.split('|').map { it to relation } }.toMap()

    private fun all(vararg patterns: String) = patterns.map(::Regex)

    private val openApp = all(
        "(.+?) (?:ಓಪನ್(?: ಮಾಡಿ| ಮಾಡು)?|ತೆರೆ|ತೆಗಿ|open maadu|open madu|open maadi)",
        "(.+?) (?:ఓపెన్(?: చేయి| చెయ్యి| చెయ్| చేయండి)?|తెరువు|తెరవండి|open cheyi|open cheyyi|open chey|open cheyandi)",
        "(.+?) (?:खोलो|खोल दो|खोलिए|ओपन(?: करो| कर दो)?|kholo|khol do|open karo|open kar do)",
        "(.+?) (?:ஓபன்(?: பண்ணு| செய்| பண்ணுங்க)?|திற|open pannu|open pannunga)",
    )
    private val call = all(
        "(.+?)(?:ನಿಗೆ|ಳಿಗೆ|ಅವರಿಗೆ| ಅವರಿಗೆ|ಗೆ| ಗೆ)? (?:ಕಾಲ್|ಫೋನ್|ಕರೆ) (?:ಮಾಡು|ಮಾಡಿ)",
        "(.+?)(?: ge|ge) (?:call|phone) (?:maadu|madu|maadi)",
        "(.+?)(?:కి| కి|కు| కు)? (?:కాల్|ఫోన్) (?:చేయి|చెయ్యి|చెయ్|చేయండి|చెయ్యండి)",
        "(.+?)(?: ki|ki) (?:call|phone) (?:cheyi|cheyyi|chey|cheyandi)",
        "(.+?) (?:को )?(?:कॉल|काल|फोन|फ़ोन) (?:करो|कर दो|लगाओ|लगा दो|कीजिए)",
        "(.+?) ko (?:call|phone) (?:karo|kar do|lagao)",
        "(.+?)(?:வுக்கு|க்கு| க்கு|கு)? (?:கால்|போன்|ஃபோன்) (?:பண்ணு|பண்ணுங்க|செய்)",
        "(.+?)(?: ku|ukku|kku) (?:call|phone) (?:pannu|pannunga)",
    )
    private val playSong = all(
        "(?:(.+?) )?(?:ಹಾಡು|ಸಾಂಗ್|ಮ್ಯೂಸಿಕ್) (?:ಹಾಕು|ಪ್ಲೇ ಮಾಡು)",
        "(.+?) ಪ್ಲೇ ಮಾಡು",
        "(?:(.+?) )?(?:పాట|సాంగ్|మ్యూజిక్) (?:పెట్టు|ప్లే చేయి|ప్లే చెయ్యి)",
        "(.+?) (?:ప్లే చేయి|ప్లే చెయ్యి)",
        "(?:(.+?) )?(?:गाना|गाने|सॉन्ग|म्यूजिक) (?:चलाओ|बजाओ|लगाओ|प्ले करो)",
        "(.+?) (?:बजाओ|प्ले करो)",
        "(?:(.+?) )?(?:பாட்டு|சாங்|மியூசிக்) (?:போடு|பிளே பண்ணு)",
        "(.+?) பிளே பண்ணு",
    )

    /** Phrases that mean exactly an English command the parser already knows. */
    private val same = listOf(
        "read my messages" to all(
            "(?:ನನ್ನ )?(?:ಮೆಸೇಜ್|ಸಂದೇಶ)\\S* (?:ಓದು|ಓದಿ)",
            "(?:నా )?(?:మెసేజ్|సందేశ)\\S* (?:చదువు|చదవండి)",
            "(?:मेरे |मेरा )?(?:मैसेज|मेसेज|संदेश) (?:पढ़ो|पढो|सुनाओ)",
            "(?:என் )?(?:மெசேஜ்|செய்தி)\\S* (?:படி|படிங்க)",
        ),
        "reply" to all(
            "ರಿಪ್ಲೈ ಮಾಡು", "రిప్లై (?:ఇవ్వు|చేయి|చెయ్యి)", "रिप्लाई करो|जवाब दो", "ரிப்ளை பண்ணு",
        ),
        "read the screen" to all(
            "ಸ್ಕ್ರೀನ್ ಓದು", "స్క్రీన్ చదువు", "स्क्रीन (?:पढ़ो|पढो)", "ஸ்கிரீன் படி",
        ),
    )

    private val songWords = setOf("ಹಾಡು", "పాట", "गाना", "பாட்டு")

    /** Without punctuation or the invisible joiners some keyboards add. */
    private fun plain(text: String) = text.replace("\u200c", "").replace("\u200d", "")
        .replace(Regex("[,.!?।]+"), " ").replace(Regex("\\s+"), " ").trim().lowercase()

    private fun name(said: String): String {
        val word = said.trim().removePrefix("my ")
        return relations[word] ?: apps[word] ?: word
    }

    fun parse(input: String): Command? {
        val said = plain(input)
        val greeting = called.find(said)
        val rest = greeting?.let { said.substring(it.range.last + 1).trim() } ?: said
        if (rest.isEmpty()) {
            // Greetings in English letters are already known to the parser.
            val script = Language.ofScript(said) ?: return null
            return Command.SmallTalk(Talk.HELLO, script)
        }
        smallTalk.firstOrNull { it.first.matches(rest) }?.let { return Command.SmallTalk(it.third, it.second) }
        same.firstOrNull { (_, patterns) -> patterns.any { it.matches(rest) } }
            ?.let { return CommandParser.parse(it.first) }
        fun found(patterns: List<Regex>) = patterns.firstNotNullOfOrNull { it.matchEntire(rest) }?.groupValues?.get(1)
        found(call)?.let { return Command.Call(name(it)) }
        found(openApp)?.let { return Command.OpenApp(name(it)) }
        found(playSong)?.let { query -> return Command.PlayMusic(query.takeUnless { it.isEmpty() || it in songWords }, null) }
        return null
    }
}
