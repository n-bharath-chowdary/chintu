package com.chintu.assistant.core

import java.text.Normalizer

/** What a word or short phrase means, whatever language it was said in. */
internal enum class W {
    FILL, PHONE, SCREEN, NOT, ASK, WHAT, ON, OFF, SET, SHOW, CANCEL, OPEN, SETTINGS, TAKE,
    ALARM, WAKE, SNOOZE, TIMER, REMIND, REMINDER,
    TORCH, WIFI, BLUETOOTH, DATA, HOTSPOT, AIRPLANE, LOCATION, DND, ROTATE, SAVER, NFC, AUTO,
    VOLUME, RING, LOUDER, QUIETER, MUTE, UNMUTE, SILENT, VIBRATE, NORMAL, BRIGHTNESS, BRIGHTER, DIMMER,
    UP, DOWN, MAX, MIN, PERCENT, PHOTO, SELFIE, VIDEO, FRONT, CAMERA, BATTERY, TIME, DATE, STORAGE,
    SONG, NEXT, PREVIOUS, RESUME, AGENDA, PLAY, VERY, RESTART, LOCK, SCREENSHOT,
    AT, IN, AFTER, PAST, TO, NUM, CLOCK, OCLOCK, GANTE, HOUR, MINUTE, SECOND, HALF, SADHE, SAVA, PAUNE,
    QUARTER, KALU, MUKKALU, NOON, MIDNIGHT, AM, PM, MORNING, AFTERNOON, EVENING, NIGHT,
    TODAY, TOMORROW, DAY_AFTER, EVERY, DAILY, WORKDAYS, WEEKENDS, WEEKDAY, MONTH, MONTH_DAY, UNKNOWN,
}

/** A known word (or phrase) covering the words [from] until [to]; [n] is its number, if it is one. */
internal class Hit(val w: W, val n: Double, val from: Int, val to: Int)

/**
 * The words of phone commands in English, Kannada, Telugu, Hindi and Tamil, in their own writing and in English
 * letters. Each entry is a phrase; "gant*" covers gante and gantege.
 */
internal object SpokenWords {
    private class Entry(val w: W, val n: Double, val words: List<Word>)

    /**
     * One word of a phrase; "*" stands for any letters. Compared piece by piece, because Android takes long to build
     * thousands of regular expressions.
     */
    private class Word(text: String) {
        private val parts = text.split('*')

        fun matches(word: String): Boolean {
            if (parts.size == 1) return word == parts[0]
            val last = parts.last()
            if (!word.startsWith(parts[0]) || word.length < parts[0].length + last.length || !word.endsWith(last)) return false
            var at = parts[0].length
            for (part in parts.subList(1, parts.size - 1)) {
                val found = word.indexOf(part, at)
                if (found < 0) return false
                at = found + part.length
            }
            return at <= word.length - last.length
        }
    }

    private val entries = mutableListOf<Entry>()

    private fun add(w: W, phrases: String, n: Double = 0.0) {
        // "minutes?" stands for minute and minutes.
        for (phrase in phrases.split('|').flatMap { if (it.endsWith('?')) listOf(it.dropLast(1), it.dropLast(2)) else listOf(it) }) {
            val clean = same(phrase.trim())
            if (clean.isNotEmpty()) entries += Entry(w, n, clean.split(' ').map(::Word))
        }
    }

    /** Spellings that look or sound alike are made equal, in the lists here and in what was said. */
    private fun same(text: String) = Normalizer.normalize(text, Normalizer.Form.NFC)
        .replace("\u093c", "").replace('\u0901', '\u0902').replace("\u200c", "").replace("\u200d", "")

    fun split(text: String): List<String> {
        val digits = buildString {
            for (c in same(text.lowercase())) append(if (c.isDigit()) Character.digit(c, 10).digitToChar() else c)
        }
        return digits
            .replace(Regex("['’]"), "")
            .replace(Regex("(?<![a-z])([ap])\\.? ?m(?![a-z])\\.?"), " $1m ")
            .replace(Regex("(\\d)[:.](\\d\\d)(?!\\d)"), "$1:$2")
            .replace("%", " percent ")
            .replace(Regex("[^\\p{L}\\p{M}\\d:.]+"), " ")
            .replace(Regex("(?<=\\d)(?=[^\\d:. ])(?!(?:st|nd|rd|th)\\b)|(?<=[^\\d:. ])(?=\\d)"), " ")
            .replace(Regex("(?<!\\d)[:.]|[:.](?!\\d)"), " ")
            .trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.flatMap(::unjoined)
    }

    private val numberWords = mutableSetOf<String>()
    /** "At" joined to a number: ಆರಕ್ಕೆ, ಆರೂವರೆಗೆ, ఆరున్నరకు, ஆறுக்கு. */
    private val joined = listOf("ಕ್ಕೆ" to "ು", "ಕ್ಕೆ" to "", "ಗೆ" to "", "కు" to "", "కి" to "", "க்கு" to "", "akke" to "u", "ge" to "", "kku" to "")

    private fun unjoined(word: String): List<String> {
        if (word in numberWords) return listOf(word)
        val stem = joined.firstNotNullOfOrNull { (end, back) ->
            (word.removeSuffix(end) + back).takeIf { word.endsWith(end) && it in numberWords }
        } ?: return listOf(word)
        return listOf("at", stem)
    }

    init {
        add(W.FILL, "please|kindly|the|a|an|my|me|i|it|its|this|that|of|for|and|want|need|would|like|can|could|you|just|right|now|" +
            "will|be|hey|ok|okay|chintu|mode|button|level|do|make|put|get|give|some|one of|so|very|with|go|going|turn|switch|shut|all|also|then|have|there|here")
        add(W.FILL, "ಮಾಡು|ಮಾಡಿ|ಮಾಡಿರಿ|ಮಾಡ್ಬಿಡು|ಸ್ವಲ್ಪ|ದಯವಿಟ್ಟು|ಅನ್ನು|ನನ್ನ|ನನ್ನನ್ನು|ನನ್ನನ್ನ|ಎಲ್ಲಾ|ಎಲ್ಲ|ನನಗೆ|ನಂಗೆ|ಒಂದು|ಗೆ|ಕ್ಕೆ|ಅನ್ನ|ಈಗ|ಮೋಡ್|ಇದೆ|ಆಗಿದೆ|ಚಿಂಟು|ಚಿಂಟೂ|" +
            "maadu|madu|maadi|madi|swalpa|dayavittu|nanna|nanage|nange|ge|ondhu|annu|eega|ide|kodu|kodi")
        add(W.FILL, "చేయి|చెయ్యి|చెయ్|చేయండి|చెయ్యండి|చేసేయ్|కొంచెం|దయచేసి|నా|నాకు|ఈ|ఒక|ని|ను|కి|కు|నన్ను|లో|అన్ని|ఇప్పుడు|మోడ్|ఉంది|చింటు|చింటూ|" +
            "cheyi|cheyyi|chey|cheyandi|cheyyandi|cheseyi|konchem|dayachesi|naa|naaku|naku|oka|ki|ku|ni|nu|lo|ippudu|undi|ivvu")
        add(W.FILL, "करो|कर|दो|दे|देना|दीजिए|कीजिए|करना|है|हैं|हो|को|का|की|के|में|पर|से|मेरा|मेरी|मेरे|मुझे|थोड़ा|ज़रा|एक|मुझको|सब|सभी|सारे|अभी|मोड|तो|चिंटू|चिंटु|कृपया|" +
            "karo|kar|karna|kar do|kardo|kijiye|dijiye|de|dena|hai|hain|ho|ko|ka|ke|mein|me|par|pe|se|mera|meri|mere|mujhe|thoda|zara|abhi|kripya")
        add(W.FILL, "பண்ணு|பண்ணுங்க|செய்|செய்யுங்க|கொஞ்சம்|தயவுசெய்து|என்|என்னை|எல்லா|எனக்கு|ஒரு|ஐ|இப்போ|மோட்|இருக்கு|சிண்டு|சின்டு|சிந்து|" +
            "pannu|pannunga|panna|sei|seiyunga|konjam|en|enakku|oru|ippo|irukku|kku|la")
        add(W.PHONE, "phone|phones|mobile|device|ಫೋನ್*|ಮೊಬೈಲ್*|ఫోన్*|మొబైల్*|फोन|मोबाइल|போன்*|ஃபோன்*|மொபைல்*")
        add(W.SCREENSHOT, "screenshot|screen shot|ಸ್ಕ್ರೀನ್‌ಶಾಟ್*|ಸ್ಕ್ರೀನ್ ಶಾಟ್*|స్క్రీన్‌షాట్*|స్క్రీన్ షాట్*|स्क्रीनशॉट|ஸ்கிரீன்ஷாட்*")
        add(W.SCREEN, "screen|screens|display|ಸ್ಕ್ರೀನ್*|స్క్రీన్*|स्क्रीन|ஸ்கிரீன்*|திரை*")
        add(W.NOT, "dont|not|never|ಬೇಡ|beda|వద్దు|vaddu|मत|नहीं|mat|nahi|nahin|வேண்டாம்|vendam|cant|wont|didnt|why|if")
        add(W.ASK, "is|are|ಇದೆಯಾ|ಆಗಿದೆಯಾ|ideya|idiya|ఉందా|unda|undha|क्या|kya|இருக்கா|irukka|irukkaa")
        add(W.WHAT, "what|whats|what is|when|whens|when is|ಯಾವಾಗ|yaavaga|ఎప్పుడు|eppudu|कब|kab|எப்போ|eppo|how much|how many|which|tell me|how|left|remaining|check|ಎಷ್ಟು|ಎಷ್ಟಿದೆ|ಎಷ್ಟಾಯ್ತು|ಯಾವ|ಯಾವುದು|ಏನು|ಹೇಳು|ಹೇಳಿ|" +
            "eshtu|yeshtu|yestu|estu|yeshtide|eshtide|eshtaytu|eshtaytu|yaava|yava|yenu|enu|helu|heli|ఎంత|ఎంతైంది|ఎంతయింది|ఏ|ఏమిటి|ఏంటి|చెప్పు|చెప్పండి|entha|enta|enthaindi|enti|emiti|cheppu|cheppandi|" +
            "कितना|कितनी|कितने|क्या हुआ|कौन सी|कौन सा|बताओ|बताइए|बची|बचा|हुआ|हुए|kitna|kitni|kitne|kaunsi|batao|bachi|bacha|hua|hue|" +
            "என்ன|எவ்வளவு|எத்தனை|சொல்லு|சொல்லுங்க|enna|evlo|evvalavu|ethana|ethanai|sollu|sollunga|aachu|ஆச்சு")
        add(W.SETTINGS, "settings?|setting page|ಸೆಟ್ಟಿಂಗ್*|సెట్టింగ్*|सेटिंग*|செட்டிங்*")
        add(W.ON, "on|switch on|turn on|enable|start|activate|switch it on|turn it on|ಆನ್*|ಶುರು*|ಸ್ಟಾರ್ಟ್*|shuru|ఆన్*|స్టార్ట్*|ऑन|चालू|चलाओ|जलाओ|जला|शुरू|chalu|chaalu|chalao|jalao|jala|ஆன்*|போடு|ஸ்டார்ட்*|podu|podunga")
        add(W.OFF, "off|aaf|aff|switch off|turn off|disable|deactivate|switch it off|turn it off|shut off|ಆಫ್*|ಬಂದ್*|ಆರಿಸು|ಆರಿಸಿ|ಬಂದು|bandh|bandh*|aarisu|aarisi|" +
            "ఆఫ్*|ఆపు|ఆపండి|ఆపేయ్|ఆపేయి|కట్టేయ్|aapu|aapandi|aapeyi|aapey|kattey|ऑफ|बंद|बन्द|बुझा|बुझाओ|band|bujhao|bujha|ஆஃப்*|ஆப்*|அணை|அணைக்கவும்|நிறுத்து|நிறுத்துங்க|anai|niruthu|niruthunga")
        add(W.SET, "set|add|create|keep|schedule|new|ಇಡು|ಇಡಿ|ಹಾಕು|ಹಾಕಿ|ಸೆಟ್*|idu|idi|haaku|haki|haaki|haku|పెట్టు|పెట్టండి|పెట్టేయ్|సెట్*|pettu|pettandi|" +
            "लगाओ|लगा|लगाना|लगाइए|रखो|सेट|lagao|laga|lagana|rakho|வை|வைங்க|வையுங்க|செட்*|vai|vei|vainga|veinga|vaiyunga")
        add(W.SHOW, "show|see|list|view|show me|ತೋರಿಸು|ತೋರಿಸಿ|torisu|thorisu|torisi|చూపించు|చూపించండి|chupinchu|choopinchu|दिखाओ|दिखा|दिखाइए|dikhao|dikha|காட்டு|காட்டுங்க|kaattu|kaatu|kattu")
        add(W.CANCEL, "cancel|delete|remove|stop|dismiss|clear|end|ಕ್ಯಾನ್ಸಲ್*|ಡಿಲೀಟ್*|ನಿಲ್ಲಿಸು|ನಿಲ್ಲಿಸಿ|nillisu|nillisi|క్యాన్సిల్*|క్యాన్సల్*|తీసేయ్|తీసేయి|డిలీట్*|teeseyi|" +
            "कैंसल|कैंसिल|हटाओ|हटा|डिलीट|रोको|रोक|hatao|hata|roko|rok|கேன்சல்*|டெலிட்*|நீக்கு|எடுத்துடு|neekku")
        add(W.OPEN, "open|launch|go to|ಓಪನ್*|ತೆರೆ|ఓపెన్*|తెరువు|खोलो|खोल|खोलिए|ओपन|kholo|khol|ஓபன்*|திற")
        add(W.TAKE, "take|click|capture|record|shoot|ತೆಗೆ|ತೆಗಿ|ತೆಗೆಯಿರಿ|ರೆಕಾರ್ಡ್*|tege|tegi|tegedu|tegiri|తీయి|తియ్యి|తీయ్|తీయండి|తీసుకో|రికార్డ్*|teeyi|tiyi|teyi|teeyandi|" +
            "खींचो|खींच|लो|ले|निकालो|बनाओ|रिकॉर्ड|kheecho|kheencho|khicho|khincho|lo|nikalo|banao|எடு|எடுங்க|ரெக்கார்ட்*|eduthu|edu|edunga")

        add(W.ALARM, "alarm|alarms|ಅಲಾರ್ಮ್*|ಅಲಾರಂ*|ಅಲಾರಾಂ*|అలారం*|అలారమ్*|అలార్మ్*|अलार्म|अलारम|அலாரம்*|அலாரத்தை|alaram|alarm*")
        add(W.WAKE, "wake me up|wake me|wake us up|get me up|ಎಬ್ಬಿಸು|ಎಬ್ಬಿಸಿ|ಎಚ್ಚರಿಸು|ಏಳಿಸು|ebbisu|ebbisi|yebbisu|ezhisu|నిద్ర లేపు|లేపు|లేపండి|nidra lepu|lepu|lepandi|" +
            "जगा|जगाना|जगाओ|उठा|उठाना|उठाओ|jagana|jagao|jaga|uthana|uthao|utha|எழுப்பு|எழுப்புங்க|எழுப்பி விடு|ezhuppu|ezhupu|eluppu|ezhuppunga")
        add(W.SNOOZE, "snooze|ಸ್ನೂಜ್*|స్నూజ్*|स्नूज|ஸ்னூஸ்*|five more minutes|5 more minutes|ten more minutes|10 more minutes")
        add(W.TIMER, "timer|timers|countdown|ಟೈಮರ್*|టైమర్*|टाइमर|டைமர்*|timer*")
        add(W.REMIND, "remind me|remind|ನೆನಪಿಸು|ನೆನಪಿಸಿ|ನೆನಪು ಮಾಡು|ನೆನಪು ಮಾಡಿ|ಜ್ಞಾಪಿಸು|ರಿಮೈಂಡ್*|nenapisu|nenapisi|nenapu maadu|nenapu madu|gnapisu|remind maadu|remind madu|" +
            "గుర్తు చేయి|గుర్తు చెయ్యి|గుర్తు చెయ్|గుర్తు చేయండి|గుర్తుచేయి|gurtu cheyi|gurtu cheyyi|gurthu cheyi|gurtu chey|remind cheyi|" +
            "याद दिला दो|याद दिलाना|याद दिलाओ|याद दिला|yaad dilana|yaad dila do|yaad dilao|yaad dila|remind karo|remind karna|" +
            "ஞாபகப்படுத்து|ஞாபகம் படுத்து|நினைவூட்டு|நினைவுபடுத்து|nyabagapaduthu|nyabagam paduthu|gnabagapaduthu|ninaivoottu|remind pannu")
        add(W.REMINDER, "reminders?|ರಿಮೈಂಡರ್*|రిమైండర్*|रिमाइंडर|ரிமைண்டர்*")

        add(W.TORCH, "torch|torches|torch light|torchlight|flashlight|flash light|flash|light|lights|ಟಾರ್ಚ್*|ಲೈಟ್*|ಫ್ಲ್ಯಾಶ್*|టార్చ్*|లైట్*|ఫ్లాష్*|टॉर्च|टार्च|लाइट|फ्लैश*|டார்ச்*|லைட்*|பிளாஷ்*")
        add(W.WIFI, "wifi|wi fi|ವೈಫೈ*|ವೈ ಫೈ*|వైఫై*|వై ఫై*|वाईफाई|वाई फाई|वाइफाइ|वाईफ़ाई|वाइफाई|வைஃபை*|வைபை*|வை பை*|வை ஃபை*")
        add(W.BLUETOOTH, "bluetooth|blue tooth|ಬ್ಲೂಟೂತ್*|ಬ್ಲೂ ಟೂತ್*|బ్లూటూత్*|బ్లూ టూత్*|ब्लूटूथ|ब्लू टूथ|ப்ளூடூத்*|புளூடூத்*|ப்ளூ டூத்*")
        add(W.DATA, "mobile data|cellular data|cellular|data|internet|net|mobile internet|ಮೊಬೈಲ್ ಡೇಟಾ*|ಡೇಟಾ*|ಇಂಟರ್ನೆಟ್*|ನೆಟ್*|మొబైల్ డేటా*|డేటా*|ఇంటర్నెట్*|నెట్*|मोबाइल डाटा|मोबाइल डेटा|डाटा|डेटा|इंटरनेट|नेट|மொபைல் டேட்டா*|டேட்டா*|இன்டர்நெட்*|நெட்*")
        add(W.HOTSPOT, "hotspot|hot spot|tethering|ಹಾಟ್‌ಸ್ಪಾಟ್*|ಹಾಟ್ ಸ್ಪಾಟ್*|హాట్‌స్పాట్*|హాట్ స్పాట్*|हॉटस्पॉट|हॉट स्पॉट|ஹாட்ஸ்பாட்*|ஹாட் ஸ்பாட்*")
        add(W.AIRPLANE, "airplane mode|aeroplane mode|air plane mode|flight mode|airplane|aeroplane|flight|plane mode|ಏರೋಪ್ಲೇನ್*|ಏರ್‌ಪ್ಲೇನ್*|ಫ್ಲೈಟ್*|విమానం*|ఏరోప్లేన్*|ఎయిర్‌ప్లేన్*|ఫ్లైట్*|एरोप्लेन|एयरप्लेन|फ्लाइट|हवाई जहाज|ஏரோபிளேன்*|ஏர்பிளேன்*|ஃபிளைட்*|பிளைட்*")
        add(W.LOCATION, "location|gps|ಲೊಕೇಶನ್*|ಜಿಪಿಎಸ್*|లొకేషన్*|జిపిఎస్*|लोकेशन|जीपीएस|லொகேஷன்*|ஜிபிஎஸ்*")
        add(W.DND, "do not disturb|do not disturb mode|dont disturb|dnd|focus mode|ಡು ನಾಟ್ ಡಿಸ್ಟರ್ಬ್*|ಡಿಎನ್ಡಿ|డు నాట్ డిస్టర్బ్*|డిఎన్డి|डू नॉट डिस्टर्ब|डीएनडी|டூ நாட் டிஸ்டர்ப்*|டிஎன்டி")
        add(W.ROTATE, "auto rotate|autorotate|auto rotation|autorotation|screen rotation|rotation|rotate|ರೊಟೇಟ್*|ಆಟೋ ರೊಟೇಟ್*|ರೊಟೇಶನ್*|రొటేట్*|ఆటో రొటేట్*|రొటేషన్*|रोटेट|ऑटो रोटेट|रोटेशन|ரொட்டேட்*|ஆட்டோ ரொட்டேட்*")
        add(W.SAVER, "battery saver|battery saving|power saver|power saving|low power|ಬ್ಯಾಟರಿ ಸೇವರ್*|ಪವರ್ ಸೇವಿಂಗ್*|బ్యాటరీ సేవర్*|పవర్ సేవింగ్*|बैटरी सेवर|पावर सेविंग|பேட்டரி சேவர்*|பவர் சேவிங்*")
        add(W.NFC, "nfc|ಎನ್ಎಫ್ಸಿ|एनएफसी|ఎన్ఎఫ్సి")
        add(W.AUTO, "auto|automatic|adaptive|ಆಟೋ|ఆటో|ऑटो|ஆட்டோ")

        add(W.VOLUME, "volume|sound|audio|media volume|music volume|awaaz|awaz|avaaz|shabda|sadda|dhwani|sattham|satham|ವಾಲ್ಯೂಮ್*|ವಾಲ್ಯೂಮು|ಸೌಂಡ್*|ಶಬ್ದ*|ಧ್ವನಿ*|వాల్యూమ్*|సౌండ్*|శబ్దం*|वॉल्यूम|वाॅल्यूम|वॉल्युम|साउंड|आवाज़|आवाज|வால்யூம்*|வால்யும்*|சவுண்ட்*|சத்தம்*|சத்தத்தை|ஒலி*")
        add(W.RING, "ring|ringer|ringtone|ringing|ರಿಂಗ್*|ರಿಂಗ್‌ಟೋನ್*|రింగ్*|रिंग|रिंगटोन|ரிங்*")
        add(W.LOUDER, "louder|too quiet|too low|too soft|not loud enough|turn it up|turn up|cant hear|cannot hear|cant hear anything|speak up")
        add(W.QUIETER, "quieter|softer|too loud|too noisy|so loud|turn it down|turn down|lower|very loud")
        add(W.MUTE, "mute|ಮ್ಯೂಟ್*|మ్యూట్*|म्यूट|மியூட்*")
        add(W.UNMUTE, "unmute|un mute|ಅನ್‌ಮ್ಯೂಟ್*|అన్‌మ్యూట్*|अनम्यूट|அன்மியூட்*")
        add(W.SILENT, "silent|silence|ಸೈಲೆಂಟ್*|సైలెంట్*|साइलेंट|சைலன்ட்*|சைலண்ட்*")
        add(W.VIBRATE, "vibrate|vibration|vibrating|ವೈಬ್ರೇಟ್*|ವೈಬ್ರೇಷನ್*|వైబ్రేట్*|వైబ్రేషన్*|वाइब्रेट|वाइब्रेशन|வைப்ரேட்*|வைப்ரேஷன்*")
        add(W.NORMAL, "ring mode|ringing mode|ringer mode|normal mode|general mode|unsilent|off silent|normal|general|sound mode|ನಾರ್ಮಲ್*|ಜನರಲ್*|నార్మల్*|జనరల్*|नॉर्मल|जनरल|நார்மல்*|ஜெனரல்*")
        add(W.BRIGHTNESS, "brightness|bright ness|roshni|belaku|velicham|ಬ್ರೈಟ್ನೆಸ್*|ಬ್ರೈಟ್‌ನೆಸ್*|ಬೆಳಕು*|బ్రైట్నెస్*|బ్రైట్‌నెస్*|వెలుతురు*|ब्राइटनेस|रोशनी|பிரைட்னஸ்*|பிரைட்னெஸ்*|வெளிச்சம்*")
        add(W.BRIGHTER, "brighter|brighten|screen is too dark|screen too dark|screen is too dim|too dim|cant see the screen|cant see my screen")
        add(W.DIMMER, "dim|dimmer|darken|darker|too bright|so bright|very bright|too much light")
        add(W.UP, "increase|raise|higher|up|more|boost|ಜಾಸ್ತಿ*|ಹೆಚ್ಚು|ಹೆಚ್ಚಿಸು|ಹೆಚ್ಚಿಸಿ|ಏರಿಸು|jaasti|jasti|hechchu|hecchu|hechu|hechisu|hecchisu|erisu|పెంచు|పెంచండి|ఎక్కువ*|penchu|penchandi|ekkuva|" +
            "बढ़ाओ|बढ़ा|बढ़ाइए|ज्यादा|ज़्यादा|तेज़|तेज|badhao|badha|zyada|jyada|tez|கூட்டு|கூட்டுங்க|ஏத்து|அதிகம்*|அதிகமாக்கு|ஜாஸ்தி|koottu|kootu|kuttu|athigam|adhigam|jaasthi|yethu")
        add(W.DOWN, "decrease|reduce|lower|down|less|bring down|ಕಡಿಮೆ*|ಕಮ್ಮಿ*|ಇಳಿಸು|kadime|kammi|kadimi|ilisu|తగ్గించు|తగ్గించండి|తక్కువ*|tagginchu|thagginchu|taggincandi|takkuva|thakkuva|" +
            "कम|घटाओ|घटा|धीमा|धीमी|धीरे|kam|ghatao|ghata|dheema|dheemi|dheere|குறை|குறைங்க|கம்மி*|kurai|korai|kuraichi|kuraikka")
        add(W.MAX, "maximum|max|full|fully|highest|loudest|brightest|all the way up|ಫುಲ್|ಪೂರ್ತಿ|purti|poorti|ఫుల్|పూర్తిగా|poortiga|फुल|पूरा|पूरी|poora|poori|pura|ஃபுல்|புல்|முழு|முழுசா|muzhusa|muzhu")
        add(W.MIN, "minimum|min|lowest|all the way down|ಮಿನಿಮಮ್|మినిమమ్|मिनिमम|மினிமம்")
        add(W.PERCENT, "percent|percentage|per cent|ಪರ್ಸೆಂಟ್*|ಶೇಕಡಾ|పర్సెంట్*|శాతం|प्रतिशत|परसेंट|பர்சென்ட்*|சதவீதம்")

        add(W.PHOTO, "photo|photos|picture|pic|snap|foto|photograph|ಫೋಟೋ*|ಫೊಟೊ*|ಚಿತ್ರ|ఫోటో*|ఫొటో*|फोटो|फ़ोटो|तस्वीर|tasveer|போட்டோ*|ஃபோட்டோ*|படம்")
        add(W.SELFIE, "selfie|selfies|ಸೆಲ್ಫಿ*|సెల్ఫీ*|सेल्फी|செல்ஃபி*|செல்பி*")
        add(W.VIDEO, "video|videos|ವಿಡಿಯೋ*|ವೀಡಿಯೊ*|వీడియో*|वीडियो|विडियो|வீடியோ*")
        add(W.FRONT, "front|front facing|ಫ್ರಂಟ್|ఫ్రంట్|फ्रंट|ஃப்ரண்ட்")
        add(W.CAMERA, "camera|ಕ್ಯಾಮೆರಾ*|ಕ್ಯಾಮರಾ*|కెమెరా*|कैमरा|கேமரா*")
        add(W.BATTERY, "battery|charge|charging|ಬ್ಯಾಟರಿ*|ಚಾರ್ಜ್*|బ్యాటరీ*|బ్యాటరి*|ఛార్జ్*|ఛార్జింగ్*|बैटरी|चार्ज|चार्जिंग|பேட்டரி*|பாட்டரி*|சார்ஜ்*")
        add(W.TIME, "time|samaya|samayam|neram|ಟೈಮ್*|ಸಮಯ*|టైమ్*|టైం*|సమయం*|टाइम|समय|வக்த|டைம்*|நேரம்*|waqt|vakt")
        add(W.DATE, "date|day|todays date|vaara|vaaram|ವಾರ|వారం|dinanka|dinaanka|tareekh|tarikh|tariq|tedi|thethi|thedhi|tariku|ದಿನಾಂಕ*|ಡೇಟ್*|ತಾರೀಖು*|ದಿನ|తేదీ*|డేట్*|రోజు|तारीख|डेट|दिन|தேதி*|டேட்*|கிழமை|kizhamai")
        add(W.STORAGE, "storage|space|free space|storage space|ಸ್ಟೋರೇಜ್*|స్టోరేజ్*|स्टोरेज|ஸ்டோரேஜ்*")
        add(W.PLAY, "play")
        add(W.VERY, "ತುಂಬಾ|ತುಂಬ|tumba|thumba|చాలా|chala|chaala|बहुत|bahut|bohot|ரொம்ப|romba")
        add(W.RESTART, "restart|reboot|ರೀಸ್ಟಾರ್ಟ್*|రీస్టార్ట్*|रीस्टार्ट|ரீஸ்டார்ட்*")
        add(W.LOCK, "lock|ಲಾಕ್*|లాక్*|लॉक|லாக்*")
        add(W.UNKNOWN, "light mode|light theme")
        add(W.AGENDA, "meetings?|agenda|calendar|events?|appointments?|ಮೀಟಿಂಗ್*|ಅಜೆಂಡಾ|ಕ್ಯಾಲೆಂಡರ್*|మీటింగ్*|క్యాలెండర్*|मीटिंग|कैलेंडर|மீட்டிங்*|காலண்டர்*")
        add(W.SONG, "song|songs|music|track|haadu|hadu|paata|pata|gaana|gana|gaane|paattu|pattu|ಹಾಡು|ಹಾಡನ್ನು|ಸಾಂಗ್*|ಮ್ಯೂಸಿಕ್*|పాట*|సాంగ్*|మ్యూజిక్*|गाना|गाने|सॉन्ग|म्यूजिक|म्यूज़िक|பாட்டு|பாட்டை|சாங்*|மியூசிக்*")
        add(W.NEXT, "next|skip|mundina|munde|agla|agli|tarvata|tharvatha|adutha|ಮುಂದಿನ|ಮುಂದೆ|ನೆಕ್ಸ್ಟ್|తర్వాత|తర్వాతి|నెక్స్ట్|अगला|अगली|नेक्स्ट|அடுத்த|நெக்ஸ்ட்")
        add(W.PREVIOUS, "previous|last|hindina|pichla|pichhla|mundati|mundhaya|munthaya|ಹಿಂದಿನ|మునుపటి|ముందటి|पिछला|पिछली|முந்தைய|முன்னாடி")
        add(W.RESUME, "resume|continue|unpause|munduvarisu|ಮುಂದುವರಿಸು|కొనసాగించు|जारी रखो|தொடரு")
        add(W.CANCEL, "pause|ಪಾಸ್*|పాజ్*|पॉज|पॉज़|பாஸ்*")

        add(W.AT, "at|by|around")
        add(W.IN, "in|within")
        add(W.AFTER, "after|later|from now|nantara|aadmele|aad mele|aada mele|bitu|bittu|tarvata|tharvatha|taruvata|tarwata|baad|baad mein|ke baad|kazhichu|kalichu|apparam|appuram|" +
            "ನಂತರ|ಆದ ಮೇಲೆ|ಆದಮೇಲೆ|ಬಿಟ್ಟು|ಆಗಿ|తర్వాత|తరువాత|బాద్|बाद|के बाद|में|mein|கழிச்சு|கழித்து|அப்புறம்|பிறகு|ல|nimishadalli|gantelli|nimishallo")
        add(W.PAST, "past")
        add(W.TO, "to|till")
        add(W.OCLOCK, "oclock|o clock|baje|bajey|ಗಂಟೆಗೆ|ಘಂಟೆಗೆ|gantege|gantage|ghantege|గంటలకు|గంటలకి|గంటకు|గంటకి|gantalaku|gantalaki|gantaku|gantaki|बजे|மணிக்கு|manikku|maniku|mani ku")
        add(W.GANTE, "ಗಂಟೆ*|ಘಂಟೆ*|ಗಂಟ*|gante|gantey|gantala|gantalu|ganta|gantalo|గంట*|மணி|mani|மணி நேரம்|மணி நேரத்தில்|மணிநேரம்|மணிநேரத்தில்|mani neram|mani nerathula|மணி நேரத்துல")
        add(W.HOUR, "hours?|hrs?|ghante|ghanta|ghantey|ghanton|घंटे|घंटा|घंटों")
        add(W.MINUTE, "minutes?|mins?|nimisha*|nimsha*|nimishada|nimishadalli|nimishaalu|nimishalu|nimishalo|nimishallo|nimidam*|nimisham*|nimishathula|ನಿಮಿಷ*|ನಿಮಿಶ*|మినిట్*|ನಿಮಿಷದಲ್ಲಿ|నిమిషా*|నిమిషం*|నిమిషాల*|మినిట్స్*|मिनट|मिनिट|मिनटों|minat|நிமிஷ*|நிமிட*|மினிட்*")
        add(W.SECOND, "seconds?|secs?|ಸೆಕೆಂಡ್*|సెకన్*|సెకండ్*|सेकंड|सेकेंड|விநாடி*|செகண்ட்*|kshana")
        add(W.HALF, "half|half an|half a|ardha|aadha|adha|aadhe|arai|ara|ಅರ್ಧ|అర|అర్ధ|आधा|आधे|அரை")
        add(W.HALF, "vare|ವರೆ")
        add(W.QUARTER, "quarter|a quarter")
        add(W.SADHE, "साढ़े|sadhe|saadhe|saade|sade")
        add(W.SAVA, "सवा|sava|savaa|sawa")
        add(W.PAUNE, "पौने|paune|pone")
        add(W.KALU, "ಕಾಲು|kaalu|పావు|paavu|கால்|kaal")
        add(W.MUKKALU, "ಮುಕ್ಕಾಲು|mukkaalu|mukkalu|ముప్పావు|muppavu|முக்கால்|mukkaal")
        add(W.NOON, "noon|midday")
        add(W.MIDNIGHT, "midnight")
        add(W.AM, "am")
        add(W.PM, "pm")
        add(W.MORNING, "morning|in the morning|early morning|beligg*|belagg*|beligge|udayam|udayame|poddunna|podduna|podhunna|subah|subha|savere|kaalai*|kalai*|kaalaila|" +
            "ಬೆಳಿಗ್ಗೆ|ಬೆಳಗ್ಗೆ|ಬೆಳಗಿನ|ಮುಂಜಾನೆ|ఉదయం|ఉదయాన్నే|పొద్దున|పొద్దున్న|పొద్దున్నే|सुबह|सवेरे|காலை*|காலைல|காலையில்")
        add(W.AFTERNOON, "afternoon|in the afternoon|this afternoon|madhyahna|madhyaahna|madhyahnam|dopahar|dopahar ko|mathiyam|madhiyam|ಮಧ್ಯಾಹ್ನ*|మధ్యాహ్నం|दोपहर|மதியம்|மத்தியானம்")
        add(W.EVENING, "evening|in the evening|this evening|sanje|saayantra|sayantra|saayantram|sayantram|saayankalam|shaam|sham|shaam ko|maalai|malai|saayangalam|sayangalam|" +
            "ಸಂಜೆ*|ಸಾಯಂಕಾಲ*|సాయంత్రం|शाम|மாலை*|சாயங்காலம்|சாயந்திரம்")
        add(W.NIGHT, "night|at night|in the night|raatri|ratri|raathri|rathri|raat|raat ko|iravu|raathiri|rathiri|ರಾತ್ರಿ*|రాత్రి*|रात|இரவு|ராத்திரி|நைட்|ನೈಟ್|నైట్")
        add(W.TODAY, "today|todays|tonight|ivattu|aaj ki|innaikku|ivathu|ivattina|ee dina|eeroju|ee roju|ivala|aaj|aaj ka|innaikku|inniki|innikku|indru|ಇವತ್ತು|ಇಂದು|ಇವತ್ತಿನ|ಈ ದಿನ|ఈరోజు|ఈ రోజు|ఇవాళ|आज|இன்னைக்கு|இன்று|இன்னிக்கு")
        add(W.TOMORROW, "tomorrow|tomorrows|tmrw|tomorow|naale|nale|naalege|repu|reppu|kal|naalaikku|nalaikku|nalaiku|naalai|ನಾಳೆ*|రేపు|రేపటి|कल|நாளைக்கு|நாளை")
        add(W.DAY_AFTER, "day after tomorrow|the day after tomorrow|naadiddu|nadiddu|ellundi|parso|parson|naalai marunaal|naalannaikku|ನಾಡಿದ್ದು|ఎల్లుండి|परसों|நாளை மறுநாள்|நாளன்னைக்கு")
        add(W.EVERY, "every|each|prati|prathi|har|ಪ್ರತಿ|ప్రతి|हर|ஒவ்வொரு")
        add(W.DAILY, "daily|every day|everyday|each day|every morning|dina|dinaalu|dinalu|dinavu|prati dina|pratidina|prathi roju|prati roju|roju|rojuu|roz|rozana|har roz|har din|dhinamum|dinamum|thinamum|" +
            "ದಿನಾ|ದಿನಾಲೂ|ಪ್ರತಿ ದಿನ|ಪ್ರತಿದಿನ|ರೋಜೂ|ప్రతి రోజు|ప్రతిరోజూ|ప్రతిరోజు|రోజూ|रोज|रोज़|रोजाना|हर रोज|हर दिन|தினமும்|தினம்")
        add(W.WORKDAYS, "weekdays|weekday|every weekday|working days|on weekdays")
        add(W.WEEKENDS, "weekends|weekend|every weekend")
        val days = listOf(
            "mondays?|mon|ಸೋಮವಾರ*|సోమవారం*|सोमवार|திங்கள்*|திங்கட்கிழமை*|somavara*|somavaram|somvar|somwar|thingal*",
            "tuesdays?|tue|tues|ಮಂಗಳವಾರ*|మంగళవారం*|मंगलवार|செவ்வாய்*|mangalavara*|mangalavaram|mangalvar|sevvai*|chevvai*",
            "wednesdays?|wed|ಬುಧವಾರ*|బుధవారం*|बुधवार|புதன்*|budhavara*|budhavaram|budhvar|pudhan*",
            "thursdays?|thu|thurs|ಗುರುವಾರ*|గురువారం*|गुरुवार|वीरवार|வியாழன்*|வியாழக்கிழமை*|guruvara*|guruvaram|guruvar|viyazhan*",
            "fridays?|fri|ಶುಕ್ರವಾರ*|శుక్రవారం*|शुक्रवार|வெள்ளி*|shukravara*|shukravaram|sukravaram|shukravar|shukrawar|velli*",
            "saturdays?|sat|ಶನಿವಾರ*|శనివారం*|शनिवार|சனி*|shanivara*|sanivaram|shanivaram|shanivar|sani*",
            "sundays?|sun|ಭಾನುವಾರ*|ಆದಿತ್ಯವಾರ*|ఆదివారం*|रविवार|इतवार|ஞாயிறு*|ஞாயிற்றுக்கிழமை*|bhanuvara*|aadivaram|adivaram|ravivar|itwar|nyayiru*|gnayiru*",
        )
        days.forEachIndexed { i, said -> add(W.WEEKDAY, said, i + 1.0) }
        listOf("january|jan", "february|feb", "march", "april|apr", "may", "june|jun", "july|jul", "august|aug", "september|sept|sep",
            "october|oct", "november|nov", "december|dec").forEachIndexed { i, said -> add(W.MONTH, said, i + 1.0) }

        // One to twelve in each language, and the numbers minutes are usually said in.
        val numbers = mapOf(
            1 to "one|ondu|okati|onnu|onru|ಒಂದು|ఒకటి|ఒంటి|एक|ஒன்று|ஒண்ணு|ek|ಒಂದ",
            2 to "two|eradu|rendu|irandu|ಎರಡು|రెండు|दो|இரண்டு|ரெண்டு",
            3 to "three|mooru|muru|moodu|mudu|teen|moonu|moondru|ಮೂರು|మూడు|तीन|மூன்று|மூணு",
            4 to "four|naalku|nalku|naalugu|nalugu|chaar|char|naalu|nalu|ನಾಲ್ಕು|నాలుగు|चार|நான்கு|நாலு",
            5 to "five|aidu|ayidu|aidhu|paanch|panch|anju|ainthu|ಐದು|ఐదు|पांच|ஐந்து|அஞ்சு",
            6 to "six|aaru|aru|aaaru|chhe|cheh|chhah|chah|che|ಆರು|ఆరు|छह|छः|छे|छ|ஆறு",
            7 to "seven|elu|yelu|yedu|eedu|saat|sat baje|ezhu|yezhu|ಏಳು|ఏడు|सात|ஏழு",
            8 to "eight|entu|yentu|enimidi|aath|aat|ettu|ಎಂಟು|ఎనిమిది|आठ|எட்டு",
            9 to "nine|ombattu|ombathu|tommidi|thommidi|nau|ombadhu|onbadhu|ಒಂಬತ್ತು|ಒಂಭತ್ತು|తొమ్మిది|नौ|ஒன்பது",
            10 to "ten|hattu|hathu|padi|das|dus|pathu|paththu|ಹತ್ತು|పది|दस|பத்து",
            11 to "eleven|hannondu|padakondu|gyarah|gyara|padhinonnu|pathinonnu|ಹನ್ನೊಂದು|పదకొండు|ग्यारह|பதினொன்று|பதினொண்ணு",
            12 to "twelve|hanneradu|pannendu|barah|bara|pannendu|ಹನ್ನೆರಡು|పన్నెండు|बारह|பன்னிரண்டு|பன்னெண்டு",
            13 to "thirteen", 14 to "fourteen", 16 to "sixteen", 17 to "seventeen", 18 to "eighteen", 19 to "nineteen",
            15 to "fifteen|hadinaidu|padihenu|padihedu|padihaidu|pandrah|padhinanju|ಹದಿನೈದು|పదిహేను|पंद्रह|पन्द्रह|பதினைந்து|பதினஞ்சு",
            20 to "twenty|ippattu|iravai|bees|irubadhu|irupathu|ಇಪ್ಪತ್ತು|ఇరవై|बीस|இருபது",
            25 to "ippattaidu|iravai aidu|pachees|pacchees|ಇಪ್ಪತ್ತೈದು|ఇరవై ఐదు|पच्चीस|இருபத்தைந்து",
            30 to "thirty|moovattu|muvattu|muppai|mupphai|tees|muppadhu|muppathu|ಮೂವತ್ತು|ముప్పై|तीस|முப்பது",
            40 to "forty|fourty|nalavattu|nalabhai|chalees|naarpadhu|ನಲವತ್ತು|నలభై|चालीस|நாற்பது",
            45 to "nalavattaidu|nalabhai aidu|paintalis|ನಲವತ್ತೈದು|నలభై ఐదు|पैंतालीस|நாற்பத்தைந்து",
            50 to "fifty|aivattu|yabhai|pachaas|aimbadhu|ಐವತ್ತು|యాభై|पचास|ஐம்பது",
            60 to "sixty|aravattu|aravai|saath|arubadhu|ಅರವತ್ತು|అరవై|साठ|அறுபது",
            70 to "seventy|ಎಪ್ಪತ್ತು|డెబ్బై|सत्तर|எழுபது", 75 to "pachattar|पचहत्तर",
            80 to "eighty|ಎಂಬತ್ತು|ఎనభై|अस्सी|எண்பது", 90 to "ninety|ತೊಂಬತ್ತು|తొంభై|नब्बे|தொண்ணூறு",
            100 to "hundred|nooru|sau|vanda|ನೂರು|వంద|सौ|நூறு", 0 to "zero|ಸೊನ್ನೆ|సున్నా|शून्य|जीरो",
        )
        for ((n, said) in numbers) add(W.NUM, said, n.toDouble())
        // "Six and a half" is one word in these languages.
        val halves = mapOf(
            1.5 to "onduvare|ondoovare|okatinnara|dedh|onnarai|ಒಂದೂವರೆ|ఒకటిన్నర|डेढ़|ஒன்றரை|ஒண்ணரை",
            2.5 to "eraduvare|rendunnara|dhai|dhaai|adhai|rendarai|ಎರಡೂವರೆ|రెండున్నర|ढाई|இரண்டரை|ரெண்டரை",
            3.5 to "mooruvare|moodunnara|moonarai|ಮೂರೂವರೆ|మూడున్నర|மூன்றரை|மூணரை",
            4.5 to "naalkuvare|nalugunnara|naalugunnara|naalarai|ನಾಲ್ಕೂವರೆ|నాలుగున్నర|நாலரை|நான்கரை",
            5.5 to "aiduvare|aidunnara|anjarai|ಐದೂವರೆ|ఐదున్నర|ஐந்தரை|அஞ்சரை",
            6.5 to "aaruvare|aarunnara|aararai|ಆರೂವರೆ|ఆరున్నర|ஆறரை",
            7.5 to "eluvare|yeluvare|edunnara|yedunnara|ezharai|ಏಳೂವರೆ|ఏడున్నర|ஏழரை",
            8.5 to "entuvare|enimidinnara|ettarai|ಎಂಟೂವರೆ|ఎనిమిదిన్నర|எட்டரை",
            9.5 to "ombattuvare|tommidinnara|ombadharai|ಒಂಬತ್ತೂವರೆ|తొమ్మిదిన్నర|ஒன்பதரை",
            10.5 to "hattuvare|padinnara|patharai|ಹತ್ತೂವರೆ|పదిన్నర|பத்தரை",
            11.5 to "hannonduvare|padakondunnara|padhinonnarai|ಹನ್ನೊಂದೂವರೆ|పదకొండున్నర|பதினொன்றரை",
            12.5 to "hanneraduvare|pannendunnara|pannendarai|ಹನ್ನೆರಡೂವರೆ|పన్నెండున్నర|பன்னிரண்டரை",
        )
        for ((n, said) in halves) add(W.NUM, said, n)
        for (said in numbers.values + halves.values) numberWords += said.split('|').map(::same)
    }

    /** Longest phrase first; among equals the first listed, so specific words sit above looser ones. */
    private val ordered = entries.sortedByDescending { it.words.size }
    private val number = Regex("\\d{1,4}(?:\\.\\d)?")
    private val ordinal = Regex("(?:[12]?\\d|3[01])(?:st|nd|rd|th)")
    private val clock = Regex("(\\d{1,2}):(\\d\\d)")
    private val timeUnits = setOf(W.OCLOCK, W.GANTE, W.MINUTE, W.HOUR, W.SECOND)

    private fun known(words: List<String>, at: Int): Entry? = ordered.firstOrNull { entry ->
        at + entry.words.size <= words.size && entry.words.indices.all { entry.words[it].matches(words[at + it]) }
    }

    /** Every meaning a stretch of words can have is settled here, so the rules only look at meanings. */
    fun read(words: List<String>): List<Hit> {
        val hits = mutableListOf<Hit>()
        var at = 0
        while (at < words.size) {
            val word = words[at]
            // "do" is also Hindi for two, "edu" also Telugu for seven: numbers only before a unit of time.
            val beforeUnit = (word == "edu" || word == "do") && at + 1 < words.size && known(words, at + 1)?.w in timeUnits
            val seven = word == "edu" && beforeUnit
            val two = word == "do" && beforeUnit
            val time = clock.matchEntire(word)
            val hit = when {
                two -> Hit(W.NUM, 2.0, at, at + 1)
                seven -> Hit(W.NUM, 7.0, at, at + 1)
                time != null -> {
                    val (h, m) = time.destructured
                    if (h.toInt() < 25 && m.toInt() < 60) Hit(W.CLOCK, h.toInt() * 60.0 + m.toInt(), at, at + 1)
                    else Hit(W.UNKNOWN, 0.0, at, at + 1)
                }
                ordinal.matches(word) -> Hit(W.MONTH_DAY, word.dropLast(2).toDouble(), at, at + 1)
                number.matches(word) -> Hit(W.NUM, word.toDouble(), at, at + 1)
                else -> known(words, at)?.let { Hit(it.w, it.n, at, at + it.words.size) } ?: Hit(W.UNKNOWN, 0.0, at, at + 1)
            }
            // "Twenty five".
            val before = hits.lastOrNull()
            if (hit.w == W.NUM && hit.n in 1.0..9.0 && hit.n % 1 == 0.0 && !word[0].isDigit() && before?.w == W.NUM &&
                before.n in listOf(20.0, 30.0, 40.0, 50.0, 60.0, 70.0, 80.0, 90.0) && !words[before.from][0].isDigit()
            ) {
                hits[hits.size - 1] = Hit(W.NUM, before.n + hit.n, before.from, hit.to)
            } else {
                hits += hit
            }
            at = hit.to
        }
        return hits
    }
}
