package com.chintu.assistant.core

/**
 * Chintu's own short lines in Kannada, Telugu, Hindi and Tamil. Each is shown in English letters and spoken
 * from the language's own writing. A line that isn't listed stays in English. No model, so nothing is sent.
 */
object Phrases {
    data class Line(val shown: String, val spoken: String)

    private class Rule(pattern: String, vararg lines: Pair<Language, Pair<String, String>>) {
        val pattern = Regex(pattern)
        val lines = lines.toMap()
    }

    private val kn = Language.KANNADA
    private val te = Language.TELUGU
    private val hi = Language.HINDI
    private val ta = Language.TAMIL

    private fun rule(
        pattern: String,
        kannada: Pair<String, String>,
        telugu: Pair<String, String>,
        hindi: Pair<String, String>,
        tamil: Pair<String, String>,
    ) = Rule(pattern, kn to kannada, te to telugu, hi to hindi, ta to tamil)

    // {1} and {2} are the names or words carried over from the English line. The first rule that fits wins.
    private val rules = listOf(
        rule(
            "Hi, I'm Chintu\\. What's your name\\?",
            "Namaskara, naanu Chintu. Nimma hesarenu?" to "ನಮಸ್ಕಾರ, ನಾನು ಚಿಂಟು. ನಿಮ್ಮ ಹೆಸರೇನು?",
            "Namaskaram, nenu Chintu. Mee peru enti?" to "నమస్కారం, నేను చింటు. మీ పేరు ఏంటి?",
            "Namaste, main Chintu hoon. Aapka naam kya hai?" to "नमस्ते, मैं चिंटू हूँ। आपका नाम क्या है?",
            "Vanakkam, naan Chintu. Unga peru enna?" to "வணக்கம், நான் சிண்டு. உங்க பேர் என்ன?",
        ),
        rule(
            "Oh, hi (.+)\\. How can I help you\\?",
            "Oh, namaskara {1}. Yenu sahaya maadali?" to "ಓಹ್, ನಮಸ್ಕಾರ {1}. ಏನು ಸಹಾಯ ಮಾಡಲಿ?",
            "Oh, namaskaram {1}. Em sahayam cheyali?" to "ఓ, నమస్కారం {1}. ఏం సహాయం చేయాలి?",
            "Oh, namaste {1}. Kya madad karoon?" to "ओह, नमस्ते {1}। क्या मदद करूँ?",
            "Oh, vanakkam {1}. Enna udhavi venum?" to "ஓ, வணக்கம் {1}. என்ன உதவி வேணும்?",
        ),
        rule(
            "Nice to meet you, (.+)\\.",
            "Nimmanna bheti maadi santosha aaytu, {1}." to "ನಿಮ್ಮನ್ನು ಭೇಟಿ ಮಾಡಿ ಸಂತೋಷ ಆಯ್ತು, {1}.",
            "Mimmalni kalavadam santosham, {1}." to "మిమ్మల్ని కలవడం సంతోషం, {1}.",
            "Aapse milkar khushi hui, {1}." to "आपसे मिलकर खुशी हुई, {1}।",
            "Ungala paarthadhula sandhosham, {1}." to "உங்களைச் சந்தித்ததில் சந்தோஷம், {1}.",
        ),
        rule(
            "Okay, I'll talk to you in (?:Kannada|Telugu|Hindi|Tamil)\\.",
            "Sari, innu Kannada dalli maathaadtini." to "ಸರಿ, ಇನ್ನು ಕನ್ನಡದಲ್ಲಿ ಮಾತಾಡ್ತೀನಿ.",
            "Sare, ika Telugu lo matladatanu." to "సరే, ఇక తెలుగులో మాట్లాడతాను.",
            "Theek hai, ab Hindi mein baat karunga." to "ठीक है, अब हिंदी में बात करूँगा।",
            "Sari, ini Tamil la pesuren." to "சரி, இனி தமிழில் பேசுறேன்.",
        ),
        rule(
            "Opening your mail",
            "Nimma mail open maadtiddini" to "ನಿಮ್ಮ ಮೇಲ್ ಓಪನ್ ಮಾಡ್ತಿದ್ದೀನಿ",
            "Mee mail open chestunnanu" to "మీ మెయిల్ ఓపెన్ చేస్తున్నాను",
            "Aapka mail khol raha hoon" to "आपका मेल खोल रहा हूँ",
            "Unga mail open panren" to "உங்க மெயில் ஓபன் பண்றேன்",
        ),
        rule(
            "Opening your music(?: app)?",
            "Music open maadtiddini" to "ಮ್ಯೂಸಿಕ್ ಓಪನ್ ಮಾಡ್ತಿದ್ದೀನಿ",
            "Music open chestunnanu" to "మ్యూజిక్ ఓపెన్ చేస్తున్నాను",
            "Music khol raha hoon" to "म्यूज़िक खोल रहा हूँ",
            "Music open panren" to "மியூசிக் ஓபன் பண்றேன்",
        ),
        rule(
            "Opening (.+)'s chat",
            "{1} chat open maadtiddini" to "{1} ಚಾಟ್ ಓಪನ್ ಮಾಡ್ತಿದ್ದೀನಿ",
            "{1} chat open chestunnanu" to "{1} చాట్ ఓపెన్ చేస్తున్నాను",
            "{1} ki chat khol raha hoon" to "{1} की चैट खोल रहा हूँ",
            "{1} chat open panren" to "{1} சாட் ஓபன் பண்றேன்",
        ),
        rule(
            "Opening ([^.]+)",
            "{1} open maadtiddini" to "{1} ಓಪನ್ ಮಾಡ್ತಿದ್ದೀನಿ",
            "{1} open chestunnanu" to "{1} ఓపెన్ చేస్తున్నాను",
            "{1} khol raha hoon" to "{1} खोल रहा हूँ",
            "{1} open panren" to "{1} ஓபன் பண்றேன்",
        ),
        rule(
            "Calling (.+)",
            "{1} ge call maadtiddini" to "{1} ಗೆ ಕಾಲ್ ಮಾಡ್ತಿದ್ದೀನಿ",
            "{1} ki call chestunnanu" to "{1} కి కాల్ చేస్తున్నాను",
            "{1} ko call kar raha hoon" to "{1} को कॉल कर रहा हूँ",
            "{1} ku call panren" to "{1} க்கு கால் பண்றேன்",
        ),
        rule(
            "Playing music",
            "Haadu haaktiddini" to "ಹಾಡು ಹಾಕ್ತಿದ್ದೀನಿ",
            "Paata pedutunnanu" to "పాట పెడుతున్నాను",
            "Gaana chala raha hoon" to "गाना चला रहा हूँ",
            "Paattu podren" to "பாட்டு போடுறேன்",
        ),
        rule(
            "Playing (.+)",
            "{1} play maadtiddini" to "{1} ಪ್ಲೇ ಮಾಡ್ತಿದ್ದೀನಿ",
            "{1} play chestunnanu" to "{1} ప్లే చేస్తున్నాను",
            "{1} chala raha hoon" to "{1} चला रहा हूँ",
            "{1} play panren" to "{1} பிளே பண்றேன்",
        ),
        rule(
            "I couldn't find an app called (.+)\\.",
            "{1} anno app sigalilla." to "{1} ಅನ್ನೋ ಆ್ಯಪ್ ಸಿಗಲಿಲ್ಲ.",
            "{1} ane app dorakaledu." to "{1} అనే యాప్ దొరకలేదు.",
            "{1} naam ka app nahi mila." to "{1} नाम का ऐप नहीं मिला।",
            "{1} nu app kidaikkala." to "{1} என்ற ஆப் கிடைக்கல.",
        ),
        rule(
            "Which one: (.+)\\?",
            "Yaavudu: {1}?" to "ಯಾವುದು: {1}?",
            "Edi: {1}?" to "ఏది: {1}?",
            "Kaunsa: {1}?" to "कौन सा: {1}?",
            "Edhu: {1}?" to "எது: {1}?",
        ),
        rule(
            "Who do you mean by (.+)\\? Say the contact's name, or pick it\\.",
            "{1} andre yaaru? Contact hesaru heli, athava aarisi." to "{1} ಅಂದ್ರೆ ಯಾರು? ಕಾಂಟ್ಯಾಕ್ಟ್ ಹೆಸರು ಹೇಳಿ, ಅಥವಾ ಆರಿಸಿ.",
            "{1} ante evaru? Contact peru cheppandi, leda enchukondi." to "{1} అంటే ఎవరు? కాంటాక్ట్ పేరు చెప్పండి, లేదా ఎంచుకోండి.",
            "{1} kaun hai? Contact ka naam boliye, ya chuniye." to "{1} कौन है? कॉन्टैक्ट का नाम बोलिए, या चुनिए।",
            "{1} na yaaru? Contact peru sollunga, illa select pannunga." to "{1} னா யாரு? காண்டாக்ட் பேர் சொல்லுங்க, இல்ல தேர்ந்தெடுங்க.",
        ),
        rule(
            "To (.+?): (.+)\\. Say send or cancel\\.",
            "{1} ge: {2}. Kalisu athava beda anni." to "{1} ಗೆ: {2}. ಕಳಿಸು ಅಥವಾ ಬೇಡ ಅನ್ನಿ.",
            "{1} ki: {2}. Pampu leda vaddu anandi." to "{1} కి: {2}. పంపు లేదా వద్దు అనండి.",
            "{1} ko: {2}. Bhejo ya nahi boliye." to "{1} को: {2}। भेजो या नहीं बोलिए।",
            "{1} ku: {2}. Anuppu illa vendam nu sollunga." to "{1} க்கு: {2}. அனுப்பு இல்ல வேண்டாம் னு சொல்லுங்க.",
        ),
        rule(
            "Sent to (.+)\\.",
            "{1} ge kalisiddini." to "{1} ಗೆ ಕಳಿಸಿದ್ದೀನಿ.",
            "{1} ki pampanu." to "{1} కి పంపాను.",
            "{1} ko bhej diya." to "{1} को भेज दिया।",
            "{1} ku anuppitten." to "{1} க்கு அனுப்பிட்டேன்.",
        ),
        rule(
            "Okay, nothing sent\\.",
            "Sari, yenu kalisilla." to "ಸರಿ, ಏನೂ ಕಳಿಸಿಲ್ಲ.",
            "Sare, emi pampaledu." to "సరే, ఏమీ పంపలేదు.",
            "Theek hai, kuch nahi bheja." to "ठीक है, कुछ नहीं भेजा।",
            "Sari, edhuvum anuppala." to "சரி, எதுவும் அனுப்பல.",
        ),
        rule(
            "What should I say to (.+)\\?",
            "{1} ge yenu helali?" to "{1} ಗೆ ಏನು ಹೇಳಲಿ?",
            "{1} ki emi cheppali?" to "{1} కి ఏమి చెప్పాలి?",
            "{1} ko kya bolun?" to "{1} को क्या बोलूँ?",
            "{1} kitta enna sollanum?" to "{1} கிட்ட என்ன சொல்லணும்?",
        ),
        rule(
            "Okay\\.", "Sari." to "ಸರಿ.", "Sare." to "సరే.", "Theek hai." to "ठीक है।", "Sari." to "சரி.",
        ),
        rule(
            "Forgotten\\.",
            "Maretubitte." to "ಮರೆತುಬಿಟ್ಟೆ.",
            "Marchipoyanu." to "మర్చిపోయాను.",
            "Bhool gaya." to "भूल गया।",
            "Marandhutten." to "மறந்துட்டேன்.",
        ),
        rule(
            "I'll remember that(?: about .+)?\\.",
            "Nenapittukolthini." to "ನೆನಪಿಟ್ಟುಕೊಳ್ತೀನಿ.",
            "Gurtu pettukuntanu." to "గుర్తు పెట్టుకుంటాను.",
            "Yaad rakhunga." to "याद रखूँगा।",
            "Nyabagam vechukkaren." to "ஞாபகம் வெச்சுக்கிறேன்.",
        ),
        rule(
            "No new messages\\.",
            "Hosa messages illa." to "ಹೊಸ ಮೆಸೇಜ್ ಇಲ್ಲ.",
            "Kotha messages levu." to "కొత్త మెసేజ్‌లు లేవు.",
            "Koi naya message nahi hai." to "कोई नया मैसेज नहीं है।",
            "Pudhu message illa." to "புது மெசேஜ் இல்ல.",
        ),
        rule(
            "I didn't catch that\\.(?: Tap the mic to retry\\.)?",
            "Artha aagalilla. Mattomme heli." to "ಅರ್ಥ ಆಗಲಿಲ್ಲ. ಮತ್ತೊಮ್ಮೆ ಹೇಳಿ.",
            "Ardham kaaledu. Malli cheppandi." to "అర్థం కాలేదు. మళ్ళీ చెప్పండి.",
            "Samajh nahi aaya. Phir se boliye." to "समझ नहीं आया। फिर से बोलिए।",
            "Puriyala. Thirumba sollunga." to "புரியல. திரும்ப சொல்லுங்க.",
        ),
        rule(
            "Listening…",
            "Kelta iddini…" to "ಕೇಳ್ತಾ ಇದ್ದೀನಿ…",
            "Vintunnanu…" to "వింటున్నాను…",
            "Sun raha hoon…" to "सुन रहा हूँ…",
            "Kekkuren…" to "கேக்குறேன்…",
        ),
        rule(
            "Thinking…",
            "Yochistiddini…" to "ಯೋಚಿಸ್ತಿದ್ದೀನಿ…",
            "Alochistunnanu…" to "ఆలోచిస్తున్నాను…",
            "Soch raha hoon…" to "सोच रहा हूँ…",
            "Yosikkiren…" to "யோசிக்கிறேன்…",
        ),
        rule(
            "What can I do\\?",
            "Yenu sahaya maadali?" to "ಏನು ಸಹಾಯ ಮಾಡಲಿ?",
            "Em sahayam cheyali?" to "ఏం సహాయం చేయాలి?",
            "Kya madad karoon?" to "क्या मदद करूँ?",
            "Enna udhavi venum?" to "என்ன உதவி வேணும்?",
        ),
        rule(
            "Hi ([^,.]+)",
            "Namaskara {1}" to "ನಮಸ್ಕಾರ {1}",
            "Namaskaram {1}" to "నమస్కారం {1}",
            "Namaste {1}" to "नमस्ते {1}",
            "Vanakkam {1}" to "வணக்கம் {1}",
        ),
    )

    /** [text] in [language], or null to say it as it is. */
    fun of(text: String, language: Language?): Line? {
        if (language == null) return null
        PhoneLines.of(text, language)?.let { return it }
        for (rule in rules) {
            val found = rule.pattern.matchEntire(text) ?: continue
            val (shown, spoken) = rule.lines[language] ?: return null
            fun fill(line: String) =
                line.replace("{1}", found.groupValues.getOrElse(1) { "" }).replace("{2}", found.groupValues.getOrElse(2) { "" })
            return Line(fill(shown), fill(spoken))
        }
        return null
    }

    /** The answer to "how are you" and to "I'm fine". */
    fun smallTalk(kind: Talk, language: Language?): Command.Say {
        val how = kind == Talk.HOW_ARE_YOU
        val (shown, spoken) = when (language) {
            Language.KANNADA -> if (how) "Naanu chennagiddini! Neevu hegiddeera?" to "ನಾನು ಚೆನ್ನಾಗಿದ್ದೀನಿ! ನೀವು ಹೇಗಿದ್ದೀರಾ?"
            else "Tumba santosha! Yenu sahaya maadali?" to "ತುಂಬಾ ಸಂತೋಷ! ಏನು ಸಹಾಯ ಮಾಡಲಿ?"
            Language.TELUGU -> if (how) "Nenu bagunnanu! Meeru ela unnaru?" to "నేను బాగున్నాను! మీరు ఎలా ఉన్నారు?"
            else "Chala santosham! Em sahayam cheyali?" to "చాలా సంతోషం! ఏం సహాయం చేయాలి?"
            Language.HINDI -> if (how) "Main theek hoon! Aap kaise hain?" to "मैं ठीक हूँ! आप कैसे हैं?"
            else "Bahut accha! Kya madad karoon?" to "बहुत अच्छा! क्या मदद करूँ?"
            Language.TAMIL -> if (how) "Naan nalla irukken! Neenga eppadi irukkeenga?" to "நான் நல்லா இருக்கேன்! நீங்க எப்படி இருக்கீங்க?"
            else "Romba sandhosham! Enna udhavi venum?" to "ரொம்ப சந்தோஷம்! என்ன உதவி வேணும்?"
            else -> (if (how) "I'm good, thank you! How are you?" else "Good to hear! How can I help?") to null
        }
        return Command.Say(shown, spoken)
    }
}
