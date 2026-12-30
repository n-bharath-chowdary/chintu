package com.chintu.assistant.core

/**
 * What Chintu says about the phone's own functions, in Kannada, Telugu, Hindi and Tamil: once in English letters
 * for the screen and once in the language's writing for the voice. {1} is carried over as it is; {1t} is a time,
 * day, length or a switch's name, and is put into the language too.
 */
internal object PhoneLines {
    private class Rule(val pattern: Regex, val lines: Map<Language, Phrases.Line>)

    private val order = listOf(Language.KANNADA, Language.TELUGU, Language.HINDI, Language.TAMIL)
    private val rules = mutableListOf<Rule>()

    /** Kannada, Telugu, Hindi, Tamil: shown, spoken for each. */
    private fun rule(pattern: String, vararg said: String) {
        require(said.size == 8) { pattern }
        rules += Rule(Regex(pattern), order.withIndex().associate { (i, language) -> language to Phrases.Line(said[2 * i], said[2 * i + 1]) })
    }

    private val SWITCH = Gadget.entries.joinToString("|") { it.label }

    init {
        rule("Alarm set for (.+)\\.",
            "{1t} ge alarm ittiddini.", "{1t} ಕ್ಕೆ ಅಲಾರ್ಮ್ ಇಟ್ಟಿದ್ದೀನಿ.", "{1t} ki alarm pettanu.", "{1t} కి అలారం పెట్టాను.",
            "{1t} ka alarm laga diya.", "{1t} का अलार्म लगा दिया।", "{1t} ku alarm vechutten.", "{1t} க்கு அலாரம் வெச்சுட்டேன்.")
        rule("I asked your clock app for an alarm (.+), but I can't see it set\\. Say show alarms to check\\.",
            "{1t} ge alarm idoke clock app ge helde, aadre set aagirodu kaanistilla. Show alarms anta heli nodi.", "{1t} ಕ್ಕೆ ಅಲಾರ್ಮ್ ಇಡೋಕೆ ಕ್ಲಾಕ್ ಆ್ಯಪ್‌ಗೆ ಹೇಳಿದೆ, ಆದ್ರೆ ಸೆಟ್ ಆಗಿರೋದು ಕಾಣಿಸ್ತಿಲ್ಲ. ಅಲಾರ್ಮ್ ತೋರಿಸು ಅಂತ ಹೇಳಿ ನೋಡಿ.",
            "{1t} ki alarm pettamani clock app ki cheppanu, kaani set ayinattu kanipinchatledu. Show alarms ani cheppi chudandi.", "{1t} కి అలారం పెట్టమని క్లాక్ యాప్‌కి చెప్పాను, కానీ సెట్ అయినట్టు కనిపించట్లేదు. అలారం చూపించు అని చెప్పి చూడండి.",
            "{1t} ka alarm lagane ko clock app se kaha, par laga hua nahi dikh raha. Show alarms bolkar dekhiye.", "{1t} का अलार्म लगाने को क्लॉक ऐप से कहा, पर लगा हुआ नहीं दिख रहा। अलार्म दिखाओ बोलकर देखिए।",
            "{1t} ku alarm vekka clock app kitta sonnen, aana set aanadhu theriyala. Show alarms nu solli paarunga.", "{1t} க்கு அலாரம் வைக்க கிளாக் ஆப் கிட்ட சொன்னேன், ஆனா செட் ஆனது தெரியல. அலாரம் காட்டு னு சொல்லிப் பாருங்க.")
        rule("I asked your clock app for an alarm (.+)\\.",
            "{1t} ge alarm idoke clock app ge heliddini.", "{1t} ಕ್ಕೆ ಅಲಾರ್ಮ್ ಇಡೋಕೆ ಕ್ಲಾಕ್ ಆ್ಯಪ್‌ಗೆ ಹೇಳಿದ್ದೀನಿ.", "{1t} ki alarm pettamani clock app ki cheppanu.", "{1t} కి అలారం పెట్టమని క్లాక్ యాప్‌కి చెప్పాను.",
            "{1t} ka alarm lagane ko clock app se keh diya.", "{1t} का अलार्म लगाने को क्लॉक ऐप से कह दिया।", "{1t} ku alarm vekka clock app kitta sollitten.", "{1t} க்கு அலாரம் வைக்க கிளாக் ஆப் கிட்ட சொல்லிட்டேன்.")
        rule("What time\\?", "Eshtu gantege?", "ಎಷ್ಟು ಗಂಟೆಗೆ?", "Enni gantalaku?", "ఎన్ని గంటలకు?", "Kitne baje?", "कितने बजे?", "Ethana manikku?", "எத்தனை மணிக்கு?")
        rule("How long\\?", "Eshtu hottu?", "ಎಷ್ಟು ಹೊತ್ತು?", "Entha sepu?", "ఎంత సేపు?", "Kitni der ka?", "कितनी देर का?", "Evlo neram?", "எவ்வளவு நேரம்?")
        rule("When\\?", "Yaavaga?", "ಯಾವಾಗ?", "Eppudu?", "ఎప్పుడు?", "Kab?", "कब?", "Eppo?", "எப்போ?")
        rule("Here are your alarms\\.", "Nimma alarms illive.", "ನಿಮ್ಮ ಅಲಾರ್ಮ್‌ಗಳು ಇಲ್ಲಿವೆ.", "Mee alarms ivi.", "మీ అలారాలు ఇవి.", "Aapke alarm ye rahe.", "आपके अलार्म ये रहे।", "Unga alarms idho.", "உங்க அலாரம் இதோ.")
        rule("Here are your timers\\. You can stop them there\\.",
            "Nimma timers illive. Alli nillisabahudu.", "ನಿಮ್ಮ ಟೈಮರ್‌ಗಳು ಇಲ್ಲಿವೆ. ಅಲ್ಲಿ ನಿಲ್ಲಿಸಬಹುದು.", "Mee timers ivi. Akkada aapandi.", "మీ టైమర్లు ఇవి. అక్కడ ఆపండి.",
            "Aapke timer ye rahe. Wahan rok sakte hain.", "आपके टाइमर ये रहे। वहाँ रोक सकते हैं।", "Unga timers idho. Anga niruthalaam.", "உங்க டைமர் இதோ. அங்க நிறுத்தலாம்.")
        rule("That alarm is off now\\.", "Aa alarm off aagide.", "ಆ ಅಲಾರ್ಮ್ ಆಫ್ ಆಗಿದೆ.", "Aa alarm off ayyindi.", "ఆ అలారం ఆఫ్ అయ్యింది.", "Wo alarm band ho gaya.", "वो अलार्म बंद हो गया।", "Andha alarm off aayiduchu.", "அந்த அலாரம் ஆஃப் ஆயிடுச்சு.")
        rule("I asked your clock app to stop the alarm\\.",
            "Alarm nillisoke clock app ge heliddini.", "ಅಲಾರ್ಮ್ ನಿಲ್ಲಿಸೋಕೆ ಕ್ಲಾಕ್ ಆ್ಯಪ್‌ಗೆ ಹೇಳಿದ್ದೀನಿ.", "Alarm aapamani clock app ki cheppanu.", "అలారం ఆపమని క్లాక్ యాప్‌కి చెప్పాను.",
            "Alarm band karne ko clock app se keh diya.", "अलार्म बंद करने को क्लॉक ऐप से कह दिया।", "Alarm niruththa clock app kitta sollitten.", "அலாரம் நிறுத்த கிளாக் ஆப் கிட்ட சொல்லிட்டேன்.")
        rule("I asked your clock app to snooze\\.",
            "Snooze maadoke clock app ge heliddini.", "ಸ್ನೂಜ್ ಮಾಡೋಕೆ ಕ್ಲಾಕ್ ಆ್ಯಪ್‌ಗೆ ಹೇಳಿದ್ದೀನಿ.", "Snooze cheyamani clock app ki cheppanu.", "స్నూజ్ చేయమని క్లాక్ యాప్‌కి చెప్పాను.",
            "Snooze karne ko clock app se keh diya.", "स्नूज़ करने को क्लॉक ऐप से कह दिया।", "Snooze panna clock app kitta sollitten.", "ஸ்னூஸ் பண்ண கிளாக் ஆப் கிட்ட சொல்லிட்டேன்.")
        rule("Starting a timer for (.+)\\.", "{1t} timer shuru maadtiddini.", "{1t} ಟೈಮರ್ ಶುರು ಮಾಡ್ತಿದ್ದೀನಿ.", "{1t} timer start chestunnanu.", "{1t} టైమర్ స్టార్ట్ చేస్తున్నాను.",
            "{1t} ka timer shuru kar raha hoon.", "{1t} का टाइमर शुरू कर रहा हूँ।", "{1t} timer start panren.", "{1t} டைமர் ஸ்டார்ட் பண்றேன்.")
        rule("No clock app here can do that\\.", "Illi yaava clock app gu adu aagalla.", "ಇಲ್ಲಿ ಯಾವ ಕ್ಲಾಕ್ ಆ್ಯಪ್‌ಗೂ ಅದು ಆಗಲ್ಲ.", "Ikkada e clock app adi cheyaledu.", "ఇక్కడ ఏ క్లాక్ యాప్ అది చేయలేదు.",
            "Yahan koi clock app ye nahi kar sakta.", "यहाँ कोई क्लॉक ऐप ये नहीं कर सकता।", "Inga endha clock app um adha seiya mudiyaadhu.", "இங்க எந்த கிளாக் ஆப்பும் அதைச் செய்ய முடியாது.")
        rule("The clock app only takes alarms up to a day ahead\\. Shall I remind you (.+) instead\\?",
            "Clock app ondu dinada olagina alarm maatra tagolutte. Badalige {1t} ge nenapisla?", "ಕ್ಲಾಕ್ ಆ್ಯಪ್ ಒಂದು ದಿನದ ಒಳಗಿನ ಅಲಾರ್ಮ್ ಮಾತ್ರ ತಗೊಳುತ್ತೆ. ಬದಲಿಗೆ {1t} ಕ್ಕೆ ನೆನಪಿಸ್ಲಾ?",
            "Clock app oka roju lopu alarms matrame teesukuntundi. Badulu {1t} ki gurtu cheyana?", "క్లాక్ యాప్ ఒక రోజు లోపు అలారాలు మాత్రమే తీసుకుంటుంది. బదులు {1t} కి గుర్తు చేయనా?",
            "Clock app ek din ke andar ka alarm hi leta hai. Iske badle {1t} yaad dila doon?", "क्लॉक ऐप एक दिन के अंदर का अलार्म ही लेता है। इसके बदले {1t} याद दिला दूँ?",
            "Clock app oru naalukulla irukkira alarm mattum dhaan edukkum. Badhila {1t} ku nyabagapaduthatta?", "கிளாக் ஆப் ஒரு நாளுக்குள்ள இருக்கிற அலாரம் மட்டும் தான் எடுக்கும். பதிலா {1t} க்கு ஞாபகப்படுத்தட்டா?")
        rule("No alarm is set\\.", "Yaava alarm illa.", "ಯಾವ ಅಲಾರ್ಮ್ ಇಲ್ಲ.", "E alarm ledu.", "ఏ అలారం లేదు.", "Koi alarm nahi laga hai.", "कोई अलार्म नहीं लगा है।", "Endha alarm um illa.", "எந்த அலாரமும் இல்ல.")
        rule("Your next alarm is (.+)\\.", "Mundina alarm {1t}.", "ಮುಂದಿನ ಅಲಾರ್ಮ್ {1t}.", "Tarvata alarm {1t}.", "తర్వాత అలారం {1t}.", "Agla alarm {1t}.", "अगला अलार्म {1t}।", "Adutha alarm {1t}.", "அடுத்த அலாரம் {1t}.")

        rule("What should I remind you about\\?", "Yenu nenapisli?", "ಏನು ನೆನಪಿಸ್ಲಿ?", "Emi gurtu cheyali?", "ఏమి గుర్తు చేయాలి?", "Kya yaad dilaoon?", "क्या याद दिलाऊँ?", "Enna nyabagapaduthanum?", "என்ன ஞாபகப்படுத்தணும்?")
        rule("Okay, I'll remind you (every day at .+?|on .+? at .+?|every .+? at .+?|today at .+?|tomorrow at .+?): (.+)\\.",
            "Sari, {1t} ge nenapistini: {2}.", "ಸರಿ, {1t} ಕ್ಕೆ ನೆನಪಿಸ್ತೀನಿ: {2}.", "Sare, {1t} ki gurtu chestanu: {2}.", "సరే, {1t} కి గుర్తు చేస్తాను: {2}.",
            "Theek hai, {1t} yaad dilaunga: {2}.", "ठीक है, {1t} याद दिलाऊँगा: {2}।", "Sari, {1t} ku nyabagapaduthuren: {2}.", "சரி, {1t} க்கு ஞாபகப்படுத்துறேன்: {2}.")
        rule("No reminders\\.", "Yaava reminder illa.", "ಯಾವ ರಿಮೈಂಡರ್ ಇಲ್ಲ.", "Reminders levu.", "రిమైండర్లు లేవు.", "Koi reminder nahi hai.", "कोई रिमाइंडर नहीं है।", "Reminder edhuvum illa.", "ரிமைண்டர் எதுவும் இல்ல.")
        rule("One reminder: (.+)\\.", "Ondu reminder: {1t}.", "ಒಂದು ರಿಮೈಂಡರ್: {1t}.", "Oka reminder: {1t}.", "ఒక రిమైండర్: {1t}.", "Ek reminder: {1t}.", "एक रिमाइंडर: {1t}।", "Oru reminder: {1t}.", "ஒரு ரிமைண்டர்: {1t}.")
        rule("(\\d+) reminders: (.+)\\.", "{1} reminders: {2t}.", "{1} ರಿಮೈಂಡರ್: {2t}.", "{1} reminders: {2t}.", "{1} రిమైండర్లు: {2t}.", "{1} reminder: {2t}.", "{1} रिमाइंडर: {2t}।", "{1} reminders: {2t}.", "{1} ரிமைண்டர்: {2t}.")
        rule("Delete the reminder (.+), yes or no\\?", "{1} reminder delete maadla? Haudu athava beda anni?", "{1} ರಿಮೈಂಡರ್ ಡಿಲೀಟ್ ಮಾಡ್ಲಾ? ಹೌದು ಅಥವಾ ಬೇಡ ಅನ್ನಿ.",
            "{1} reminder delete cheyana? Avunu leda vaddu anandi?", "{1} రిమైండర్ డిలీట్ చేయనా? అవును లేదా వద్దు అనండి.",
            "{1} reminder delete karoon? Haan ya nahi boliye?", "{1} रिमाइंडर डिलीट करूँ? हाँ या नहीं बोलिए।", "{1} reminder delete pannatta? Aama illa vendam sollunga?", "{1} ரிமைண்டர் டெலிட் பண்ணட்டா? ஆமா இல்ல வேண்டாம் சொல்லுங்க.")
        rule("Delete all (\\d+) reminders, yes or no\\?", "Ella {1} reminders delete maadla? Haudu athava beda anni?", "ಎಲ್ಲಾ {1} ರಿಮೈಂಡರ್ ಡಿಲೀಟ್ ಮಾಡ್ಲಾ? ಹೌದು ಅಥವಾ ಬೇಡ ಅನ್ನಿ.",
            "Anni {1} reminders delete cheyana? Avunu leda vaddu anandi?", "అన్ని {1} రిమైండర్లు డిలీట్ చేయనా? అవును లేదా వద్దు అనండి.",
            "Saare {1} reminder delete karoon? Haan ya nahi boliye?", "सारे {1} रिमाइंडर डिलीट करूँ? हाँ या नहीं बोलिए।", "Ella {1} reminders um delete pannatta? Aama illa vendam sollunga?", "எல்லா {1} ரிமைண்டரும் டெலிட் பண்ணட்டா? ஆமா இல்ல வேண்டாம் சொல்லுங்க.")
        rule("Deleted\\.", "Delete aaytu.", "ಡಿಲೀಟ್ ಆಯ್ತು.", "Delete chesanu.", "డిలీట్ చేశాను.", "Delete kar diya.", "डिलीट कर दिया।", "Delete panniten.", "டெலிட் பண்ணிட்டேன்.")
        rule("Okay, kept\\.", "Sari, haage ittiddini.", "ಸರಿ, ಹಾಗೇ ಇಟ್ಟಿದ್ದೀನಿ.", "Sare, alage unchanu.", "సరే, అలాగే ఉంచాను.", "Theek hai, rehne diya.", "ठीक है, रहने दिया।", "Sari, appadiye vechutten.", "சரி, அப்படியே வெச்சுட்டேன்.")
        rule("I found no reminder about (.+)\\.", "{1} bagge reminder illa.", "{1} ಬಗ್ಗೆ ರಿಮೈಂಡರ್ ಇಲ್ಲ.", "{1} gurinchi reminder ledu.", "{1} గురించి రిమైండర్ లేదు.",
            "{1} ka koi reminder nahi mila.", "{1} का कोई रिमाइंडर नहीं मिला।", "{1} pathi reminder illa.", "{1} பத்தி ரிமைண்டர் இல்ல.")

        rule("($SWITCH) is already on\\.", "{1t} aagale on ide.", "{1t} ಆಗಲೇ ಆನ್ ಇದೆ.", "{1t} ippatike on lo undi.", "{1t} ఇప్పటికే ఆన్‌లో ఉంది.", "{1t} pehle se on hai.", "{1t} पहले से ऑन है।", "{1t} munnadiye on la irukku.", "{1t} முன்னாடியே ஆன்ல இருக்கு.")
        rule("($SWITCH) is already off\\.", "{1t} aagale off ide.", "{1t} ಆಗಲೇ ಆಫ್ ಇದೆ.", "{1t} ippatike off lo undi.", "{1t} ఇప్పటికే ఆఫ్‌లో ఉంది.", "{1t} pehle se off hai.", "{1t} पहले से ऑफ है।", "{1t} munnadiye off la irukku.", "{1t} முன்னாடியே ஆஃப்ல இருக்கு.")
        rule("Do not disturb is still on, because something else turned it on\\.",
            "Do not disturb innu on ide, bere yaavudo adanna on maadide.", "ಡು ನಾಟ್ ಡಿಸ್ಟರ್ಬ್ ಇನ್ನೂ ಆನ್ ಇದೆ, ಬೇರೆ ಯಾವುದೋ ಅದನ್ನ ಆನ್ ಮಾಡಿದೆ.", "Do not disturb inka on lo undi, inkedo daanni on chesindi.", "డు నాట్ డిస్టర్బ్ ఇంకా ఆన్‌లో ఉంది, ఇంకేదో దాన్ని ఆన్ చేసింది.",
            "Do not disturb abhi bhi on hai, kisi aur ne ise on kiya hai.", "डू नॉट डिस्टर्ब अभी भी ऑन है, किसी और ने इसे ऑन किया है।", "Do not disturb innum on la irukku, vera edho adha on pannirukku.", "டூ நாட் டிஸ்டர்ப் இன்னும் ஆன்ல இருக்கு, வேற ஏதோ அதை ஆன் பண்ணியிருக்கு.")
        rule("($SWITCH) is on\\.", "{1t} on ide.", "{1t} ಆನ್ ಇದೆ.", "{1t} on lo undi.", "{1t} ఆన్‌లో ఉంది.", "{1t} on hai.", "{1t} ऑन है।", "{1t} on la irukku.", "{1t} ஆன்ல இருக்கு.")
        rule("($SWITCH) is off\\.", "{1t} off ide.", "{1t} ಆಫ್ ಇದೆ.", "{1t} off lo undi.", "{1t} ఆఫ్‌లో ఉంది.", "{1t} off hai.", "{1t} ऑफ है।", "{1t} off la irukku.", "{1t} ஆஃப்ல இருக்கு.")
        rule("Tap the (.+) switch to turn it on\\. Android wants your tap for this one\\.",
            "{1t} on maadoke aa switch tap maadi. Idakke nimma tap beku anta Android helutte.", "{1t} ಆನ್ ಮಾಡೋಕೆ ಆ ಸ್ವಿಚ್ ಟ್ಯಾಪ್ ಮಾಡಿ. ಇದಕ್ಕೆ ನಿಮ್ಮ ಟ್ಯಾಪ್ ಬೇಕು ಅಂತ ಆಂಡ್ರಾಯ್ಡ್ ಹೇಳುತ್ತೆ.",
            "{1t} on cheyadaniki aa switch tap cheyandi. Deeniki mee tap kaavali antundi Android.", "{1t} ఆన్ చేయడానికి ఆ స్విచ్ ట్యాప్ చేయండి. దీనికి మీ ట్యాప్ కావాలి అంటుంది ఆండ్రాయిడ్.",
            "{1t} on karne ke liye wo switch tap kijiye. Iske liye Android ko aapka tap chahiye.", "{1t} ऑन करने के लिए वो स्विच टैप कीजिए। इसके लिए एंड्रॉइड को आपका टैप चाहिए।",
            "{1t} on panna andha switch ah tap pannunga. Idhukku unga tap venum nu Android solludhu.", "{1t} ஆன் பண்ண அந்த ஸ்விட்சை டேப் பண்ணுங்க. இதுக்கு உங்க டேப் வேணும் னு ஆண்ட்ராய்ட் சொல்லுது.")
        rule("Tap the (.+) switch to turn it off\\. Android wants your tap for this one\\.",
            "{1t} off maadoke aa switch tap maadi. Idakke nimma tap beku anta Android helutte.", "{1t} ಆಫ್ ಮಾಡೋಕೆ ಆ ಸ್ವಿಚ್ ಟ್ಯಾಪ್ ಮಾಡಿ. ಇದಕ್ಕೆ ನಿಮ್ಮ ಟ್ಯಾಪ್ ಬೇಕು ಅಂತ ಆಂಡ್ರಾಯ್ಡ್ ಹೇಳುತ್ತೆ.",
            "{1t} off cheyadaniki aa switch tap cheyandi. Deeniki mee tap kaavali antundi Android.", "{1t} ఆఫ్ చేయడానికి ఆ స్విచ్ ట్యాప్ చేయండి. దీనికి మీ ట్యాప్ కావాలి అంటుంది ఆండ్రాయిడ్.",
            "{1t} off karne ke liye wo switch tap kijiye. Iske liye Android ko aapka tap chahiye.", "{1t} ऑफ करने के लिए वो स्विच टैप कीजिए। इसके लिए एंड्रॉइड को आपका टैप चाहिए।",
            "{1t} off panna andha switch ah tap pannunga. Idhukku unga tap venum nu Android solludhu.", "{1t} ஆஃப் பண்ண அந்த ஸ்விட்சை டேப் பண்ணுங்க. இதுக்கு உங்க டேப் வேணும் னு ஆண்ட்ராய்ட் சொல்லுது.")
        rule("Tap Allow to turn Bluetooth on\\. Android wants your tap for this one\\.", "Bluetooth on maadoke Allow tap maadi. Idakke nimma tap beku anta Android helutte.", "ಬ್ಲೂಟೂತ್ ಆನ್ ಮಾಡೋಕೆ ಅಲೋ ಟ್ಯಾಪ್ ಮಾಡಿ. ಇದಕ್ಕೆ ನಿಮ್ಮ ಟ್ಯಾಪ್ ಬೇಕು ಅಂತ ಆಂಡ್ರಾಯ್ಡ್ ಹೇಳುತ್ತೆ.",
            "Bluetooth on cheyadaniki Allow tap cheyandi. Deeniki mee tap kaavali antundi Android.", "బ్లూటూత్ ఆన్ చేయడానికి అలో ట్యాప్ చేయండి. దీనికి మీ ట్యాప్ కావాలి అంటుంది ఆండ్రాయిడ్.",
            "Bluetooth on karne ke liye Allow tap kijiye. Iske liye Android ko aapka tap chahiye.", "ब्लूटूथ ऑन करने के लिए अलाउ टैप कीजिए। इसके लिए एंड्रॉइड को आपका टैप चाहिए।",
            "Bluetooth on panna Allow tap pannunga. Idhukku unga tap venum nu Android solludhu.", "ப்ளூடூத் ஆன் பண்ண அலோ டேப் பண்ணுங்க. இதுக்கு உங்க டேப் வேணும் னு ஆண்ட்ராய்ட் சொல்லுது.")
        rule("Tap Allow to turn Bluetooth off\\. Android wants your tap for this one\\.", "Bluetooth off maadoke Allow tap maadi. Idakke nimma tap beku anta Android helutte.", "ಬ್ಲೂಟೂತ್ ಆಫ್ ಮಾಡೋಕೆ ಅಲೋ ಟ್ಯಾಪ್ ಮಾಡಿ. ಇದಕ್ಕೆ ನಿಮ್ಮ ಟ್ಯಾಪ್ ಬೇಕು ಅಂತ ಆಂಡ್ರಾಯ್ಡ್ ಹೇಳುತ್ತೆ.",
            "Bluetooth off cheyadaniki Allow tap cheyandi. Deeniki mee tap kaavali antundi Android.", "బ్లూటూత్ ఆఫ్ చేయడానికి అలో ట్యాప్ చేయండి. దీనికి మీ ట్యాప్ కావాలి అంటుంది ఆండ్రాయిడ్.",
            "Bluetooth off karne ke liye Allow tap kijiye. Iske liye Android ko aapka tap chahiye.", "ब्लूटूथ ऑफ करने के लिए अलाउ टैप कीजिए। इसके लिए एंड्रॉइड को आपका टैप चाहिए।",
            "Bluetooth off panna Allow tap pannunga. Idhukku unga tap venum nu Android solludhu.", "ப்ளூடூத் ஆஃப் பண்ண அலோ டேப் பண்ணுங்க. இதுக்கு உங்க டேப் வேணும் னு ஆண்ட்ராய்ட் சொல்லுது.")
        rule("To ask you about Bluetooth with one tap, Android wants you to allow nearby devices for Chintu once\\.", "Bluetooth ge ondu tap nalli kelbeku andre, Chintu ge nearby devices ondu sala allow maadi.", "ಬ್ಲೂಟೂತ್‌ಗೆ ಒಂದು ಟ್ಯಾಪ್‌ನಲ್ಲಿ ಕೇಳ್ಬೇಕು ಅಂದ್ರೆ, ಚಿಂಟುಗೆ ನಿಯರ್‌ಬೈ ಡಿವೈಸಸ್ ಒಂದು ಸಲ ಅಲೋ ಮಾಡಿ.",
            "Bluetooth kosam oka tap tho adagalante, Chintu ki nearby devices okkasari allow cheyandi.", "బ్లూటూత్ కోసం ఒక ట్యాప్‌తో అడగాలంటే, చింటుకి నియర్‌బై డివైసెస్ ఒక్కసారి అలో చేయండి.",
            "Bluetooth ek tap mein badalne ke liye Chintu ko ek baar nearby devices allow kijiye.", "ब्लूटूथ एक टैप में बदलने के लिए चिंटू को एक बार नियरबाई डिवाइसेज़ अलाउ कीजिए।",
            "Bluetooth ah oru tap la maatha, Chintu ku nearby devices oru thadava allow pannunga.", "ப்ளூடூத்தை ஒரு டேப்ல மாத்த, சிண்டுக்கு நியர்பை டிவைசஸ் ஒரு தடவ அலோ பண்ணுங்க.")
        rule("Here's the (.+) switch\\.", "{1t} switch illide.", "{1t} ಸ್ವಿಚ್ ಇಲ್ಲಿದೆ.", "{1t} switch idi.", "{1t} స్విచ్ ఇది.", "{1t} ka switch ye raha.", "{1t} का स्विच ये रहा।", "{1t} switch idho.", "{1t} ஸ்விட்ச் இதோ.")
        rule("I couldn't change (.+)\\. Here's its switch\\.", "{1t} badalisoke aagalilla. Adara switch illide.", "{1t} ಬದಲಿಸೋಕೆ ಆಗಲಿಲ್ಲ. ಅದರ ಸ್ವಿಚ್ ಇಲ್ಲಿದೆ.", "{1t} marchaleka poyanu. Daani switch idi.", "{1t} మార్చలేకపోయాను. దాని స్విచ్ ఇది.",
            "{1t} nahi badal paya. Uska switch ye raha.", "{1t} नहीं बदल पाया। उसका स्विच ये रहा।", "{1t} maatha mudiyala. Adhoda switch idho.", "{1t} மாத்த முடியல. அதோட ஸ்விட்ச் இதோ.")
        rule("Android doesn't tell me if (.+) is on\\. Here's its switch\\.", "{1t} on ideya anta Android helalla. Adara switch illide.", "{1t} ಆನ್ ಇದೆಯಾ ಅಂತ ಆಂಡ್ರಾಯ್ಡ್ ಹೇಳಲ್ಲ. ಅದರ ಸ್ವಿಚ್ ಇಲ್ಲಿದೆ.",
            "{1t} on lo undo ledo Android cheppadu. Daani switch idi.", "{1t} ఆన్‌లో ఉందో లేదో ఆండ్రాయిడ్ చెప్పదు. దాని స్విచ్ ఇది.", "{1t} on hai ya nahi, Android nahi batata. Uska switch ye raha.", "{1t} ऑन है या नहीं, एंड्रॉइड नहीं बताता। उसका स्विच ये रहा।",
            "{1t} on la irukka nu Android solladhu. Adhoda switch idho.", "{1t} ஆன்ல இருக்கா னு ஆண்ட்ராய்ட் சொல்லாது. அதோட ஸ்விட்ச் இதோ.")
        rule("This phone has no torch\\.", "Ee phone nalli torch illa.", "ಈ ಫೋನ್‌ನಲ್ಲಿ ಟಾರ್ಚ್ ಇಲ್ಲ.", "Ee phone lo torch ledu.", "ఈ ఫోన్‌లో టార్చ్ లేదు.", "Is phone mein torch nahi hai.", "इस फोन में टॉर्च नहीं है।", "Indha phone la torch illa.", "இந்த ஃபோன்ல டார்ச் இல்ல.")
        rule("The torch won't change right now\\. The camera may be using it\\.", "Torch eega badalaagtilla. Camera adanna balastirabahudu.", "ಟಾರ್ಚ್ ಈಗ ಬದಲಾಗ್ತಿಲ್ಲ. ಕ್ಯಾಮೆರಾ ಅದನ್ನ ಬಳಸ್ತಿರಬಹುದು.",
            "Torch ippudu maaratledu. Camera daanni vaadutundochu.", "టార్చ్ ఇప్పుడు మారట్లేదు. కెమెరా దాన్ని వాడుతుండొచ్చు.", "Torch abhi nahi badal rahi. Shayad camera use kar raha hai.", "टॉर्च अभी नहीं बदल रही। शायद कैमरा इस्तेमाल कर रहा है।",
            "Torch ippo maaramaatengudhu. Camera adha use pannalaam.", "டார்ச் இப்போ மாறமாட்டேங்குது. கேமரா அதை யூஸ் பண்ணலாம்.")

        rule("Volume (\\d+)%\\.", "Volume {1}%.", "ವಾಲ್ಯೂಮ್ {1} ಪರ್ಸೆಂಟ್.", "Volume {1}%.", "వాల్యూమ్ {1} శాతం.", "Volume {1}%.", "वॉल्यूम {1} प्रतिशत।", "Volume {1}%.", "வால்யூம் {1} சதவீதம்.")
        rule("Ring volume (\\d+)%\\.", "Ring volume {1}%.", "ರಿಂಗ್ ವಾಲ್ಯೂಮ್ {1} ಪರ್ಸೆಂಟ್.", "Ring volume {1}%.", "రింగ్ వాల్యూమ్ {1} శాతం.", "Ring volume {1}%.", "रिंग वॉल्यूम {1} प्रतिशत।", "Ring volume {1}%.", "ரிங் வால்யூம் {1} சதவீதம்.")
        rule("Alarm volume (\\d+)%\\.", "Alarm volume {1}%.", "ಅಲಾರ್ಮ್ ವಾಲ್ಯೂಮ್ {1} ಪರ್ಸೆಂಟ್.", "Alarm volume {1}%.", "అలారం వాల్యూమ్ {1} శాతం.", "Alarm volume {1}%.", "अलार्म वॉल्यूम {1} प्रतिशत।", "Alarm volume {1}%.", "அலாரம் வால்யூம் {1} சதவீதம்.")
        rule("The phone won't let me change that sound\\.", "Aa sound badalisoke phone bidtilla.", "ಆ ಸೌಂಡ್ ಬದಲಿಸೋಕೆ ಫೋನ್ ಬಿಡ್ತಿಲ್ಲ.", "Aa sound marchadaniki phone oppukovatledu.", "ఆ సౌండ్ మార్చడానికి ఫోన్ ఒప్పుకోవట్లేదు.",
            "Phone wo awaaz badalne nahi de raha.", "फोन वो आवाज़ बदलने नहीं दे रहा।", "Andha sound ah maatha phone vidala.", "அந்த சவுண்டை மாத்த ஃபோன் விடல.")
        rule("Muted\\.", "Mute aagide.", "ಮ್ಯೂಟ್ ಆಗಿದೆ.", "Mute chesanu.", "మ్యూట్ చేశాను.", "Mute kar diya.", "म्यूट कर दिया।", "Mute panniten.", "மியூட் பண்ணிட்டேன்.")
        rule("Sound is back on\\.", "Sound matte bandide.", "ಸೌಂಡ್ ಮತ್ತೆ ಬಂದಿದೆ.", "Sound malli vachindi.", "సౌండ్ మళ్ళీ వచ్చింది.", "Awaaz wapas aa gayi.", "आवाज़ वापस आ गई।", "Sound thirumba vandhuduchu.", "சவுண்ட் திரும்ப வந்துடுச்சு.")
        rule("The phone is on silent\\.", "Phone silent nalli ide.", "ಫೋನ್ ಸೈಲೆಂಟ್‌ನಲ್ಲಿ ಇದೆ.", "Phone silent lo undi.", "ఫోన్ సైలెంట్‌లో ఉంది.", "Phone silent par hai.", "फोन साइलेंट पर है।", "Phone silent la irukku.", "ஃபோன் சைலன்ட்ல இருக்கு.")
        rule("The phone is on vibrate\\.", "Phone vibrate nalli ide.", "ಫೋನ್ ವೈಬ್ರೇಟ್‌ನಲ್ಲಿ ಇದೆ.", "Phone vibrate lo undi.", "ఫోన్ వైబ్రేట్‌లో ఉంది.", "Phone vibrate par hai.", "फोन वाइब्रेट पर है।", "Phone vibrate la irukku.", "ஃபோன் வைப்ரேட்ல இருக்கு.")
        rule("The phone will ring\\.", "Phone ring aagutte.", "ಫೋನ್ ರಿಂಗ್ ಆಗುತ್ತೆ.", "Phone ring avutundi.", "ఫోన్ రింగ్ అవుతుంది.", "Phone ab bajega.", "फोन अब बजेगा।", "Phone ini ring aagum.", "ஃபோன் இனி ரிங் ஆகும்.")
        rule("Brightness (\\d+)%\\.", "Brightness {1}%.", "ಬ್ರೈಟ್ನೆಸ್ {1} ಪರ್ಸೆಂಟ್.", "Brightness {1}%.", "బ్రైట్నెస్ {1} శాతం.", "Brightness {1}%.", "ब्राइटनेस {1} प्रतिशत।", "Brightness {1}%.", "பிரைட்னஸ் {1} சதவீதம்.")

        rule("Opening ([^.]+) settings", "{1t} settings open maadtiddini", "{1t} ಸೆಟ್ಟಿಂಗ್ಸ್ ಓಪನ್ ಮಾಡ್ತಿದ್ದೀನಿ", "{1t} settings open chestunnanu", "{1t} సెట్టింగ్స్ ఓపెన్ చేస్తున్నాను",
            "{1t} settings khol raha hoon", "{1t} सेटिंग्स खोल रहा हूँ", "{1t} settings open panren", "{1t} செட்டிங்ஸ் ஓபன் பண்றேன்")
        rule("Opening ([\\w-]+(?:\\.[\\w-]+)+)", "{1} open maadtiddini", "{1} ಓಪನ್ ಮಾಡ್ತಿದ್ದೀನಿ", "{1} open chestunnanu", "{1} ఓపెన్ చేస్తున్నాను", "{1} khol raha hoon", "{1} खोल रहा हूँ", "{1} open panren", "{1} ஓபன் பண்றேன்")
        rule("This phone has no page for that\\. Opening Settings\\.", "Ee phone nalli adakke page illa. Settings open maadtiddini.", "ಈ ಫೋನ್‌ನಲ್ಲಿ ಅದಕ್ಕೆ ಪೇಜ್ ಇಲ್ಲ. ಸೆಟ್ಟಿಂಗ್ಸ್ ಓಪನ್ ಮಾಡ್ತಿದ್ದೀನಿ.",
            "Ee phone lo daaniki page ledu. Settings open chestunnanu.", "ఈ ఫోన్‌లో దానికి పేజీ లేదు. సెట్టింగ్స్ ఓపెన్ చేస్తున్నాను.", "Is phone mein uska page nahi hai. Settings khol raha hoon.", "इस फोन में उसका पेज नहीं है। सेटिंग्स खोल रहा हूँ।",
            "Indha phone la adhukku page illa. Settings open panren.", "இந்த ஃபோன்ல அதுக்கு பேஜ் இல்ல. செட்டிங்ஸ் ஓபன் பண்றேன்.")
        rule("Here's App info for (.+)\\. Uninstall, Force stop and Permissions are there for you to tap\\.",
            "{1} App info illide. Uninstall, Force stop, Permissions alli tap maadi.", "{1} ಆ್ಯಪ್ ಇನ್ಫೋ ಇಲ್ಲಿದೆ. ಅನ್‌ಇನ್‌ಸ್ಟಾಲ್, ಫೋರ್ಸ್ ಸ್ಟಾಪ್, ಪರ್ಮಿಷನ್ಸ್ ಅಲ್ಲಿ ಟ್ಯಾಪ್ ಮಾಡಿ.",
            "{1} App info idi. Uninstall, Force stop, Permissions akkada tap cheyandi.", "{1} యాప్ ఇన్ఫో ఇది. అన్‌ఇన్‌స్టాల్, ఫోర్స్ స్టాప్, పర్మిషన్స్ అక్కడ ట్యాప్ చేయండి.",
            "{1} ka App info ye raha. Uninstall, Force stop aur Permissions wahan tap kijiye.", "{1} का ऐप इन्फो ये रहा। अनइंस्टॉल, फोर्स स्टॉप और परमिशन वहाँ टैप कीजिए।",
            "{1} App info idho. Uninstall, Force stop, Permissions anga tap pannunga.", "{1} ஆப் இன்ஃபோ இதோ. அன்இன்ஸ்டால், ஃபோர்ஸ் ஸ்டாப், பெர்மிஷன்ஸ் அங்க டேப் பண்ணுங்க.")
        rule("The camera is open\\. Tap the shutter\\.", "Camera open ide. Shutter tap maadi.", "ಕ್ಯಾಮೆರಾ ಓಪನ್ ಇದೆ. ಶಟರ್ ಟ್ಯಾಪ್ ಮಾಡಿ.", "Camera open ayyindi. Shutter tap cheyandi.", "కెమెరా ఓపెన్ అయ్యింది. షటర్ ట్యాప్ చేయండి.",
            "Camera khul gaya. Shutter tap kijiye.", "कैमरा खुल गया। शटर टैप कीजिए।", "Camera open aayiduchu. Shutter tap pannunga.", "கேமரா ஓபன் ஆயிடுச்சு. ஷட்டர் டேப் பண்ணுங்க.")
        rule("The camera is open\\. Switch to the front one if it isn't already, and tap the shutter\\.", "Camera open ide. Front camera illadiddare badalisi, shutter tap maadi.", "ಕ್ಯಾಮೆರಾ ಓಪನ್ ಇದೆ. ಫ್ರಂಟ್ ಕ್ಯಾಮೆರಾ ಇಲ್ಲದಿದ್ದರೆ ಬದಲಿಸಿ, ಶಟರ್ ಟ್ಯಾಪ್ ಮಾಡಿ.",
            "Camera open ayyindi. Front camera kaakapothe marchi, shutter tap cheyandi.", "కెమెరా ఓపెన్ అయ్యింది. ఫ్రంట్ కెమెరా కాకపోతే మార్చి, షటర్ ట్యాప్ చేయండి.", "Camera khul gaya. Front camera na ho to badal lijiye, phir shutter tap kijiye.", "कैमरा खुल गया। फ्रंट कैमरा न हो तो बदल लीजिए, फिर शटर टैप कीजिए।",
            "Camera open aayiduchu. Front camera illana maathi, shutter tap pannunga.", "கேமரா ஓபன் ஆயிடுச்சு. ஃப்ரண்ட் கேமரா இல்லனா மாத்தி, ஷட்டர் டேப் பண்ணுங்க.")
        rule("The video camera is open\\. Tap record\\.", "Video camera open ide. Record tap maadi.", "ವಿಡಿಯೋ ಕ್ಯಾಮೆರಾ ಓಪನ್ ಇದೆ. ರೆಕಾರ್ಡ್ ಟ್ಯಾಪ್ ಮಾಡಿ.", "Video camera open ayyindi. Record tap cheyandi.", "వీడియో కెమెరా ఓపెన్ అయ్యింది. రికార్డ్ ట్యాప్ చేయండి.",
            "Video camera khul gaya. Record tap kijiye.", "वीडियो कैमरा खुल गया। रिकॉर्ड टैप कीजिए।", "Video camera open aayiduchu. Record tap pannunga.", "வீடியோ கேமரா ஓபன் ஆயிடுச்சு. ரெக்கார்ட் டேப் பண்ணுங்க.")
        rule("Opening directions to (.+)", "{1} ge daari torisitiddini", "{1} ಗೆ ದಾರಿ ತೋರಿಸ್ತಿದ್ದೀನಿ", "{1} ki daari chupistunnanu", "{1} కి దారి చూపిస్తున్నాను", "{1} ka raasta dikha raha hoon", "{1} का रास्ता दिखा रहा हूँ", "{1} ku vazhi kaatturen", "{1} க்கு வழி காட்டுறேன்")
        rule("Searching for (.+)", "{1} huduktiddini", "{1} ಹುಡುಕ್ತಿದ್ದೀನಿ", "{1} vethukutunnanu", "{1} వెతుకుతున్నాను", "{1} dhoondh raha hoon", "{1} ढूँढ रहा हूँ", "{1} thediren", "{1} தேடுறேன்")
        rule("No app here can open that\\.", "Adanna open maado app illi illa.", "ಅದನ್ನ ಓಪನ್ ಮಾಡೋ ಆ್ಯಪ್ ಇಲ್ಲಿ ಇಲ್ಲ.", "Daanni open chese app ikkada ledu.", "దాన్ని ఓపెన్ చేసే యాప్ ఇక్కడ లేదు.", "Use kholne wala app yahan nahi hai.", "उसे खोलने वाला ऐप यहाँ नहीं है।", "Adha open panra app inga illa.", "அதை ஓபன் பண்ற ஆப் இங்க இல்ல.")

        rule("Battery is at (\\d+)%\\.", "Battery {1}% ide.", "ಬ್ಯಾಟರಿ {1} ಪರ್ಸೆಂಟ್ ಇದೆ.", "Battery {1}% undi.", "బ్యాటరీ {1} శాతం ఉంది.", "Battery {1}% hai.", "बैटरी {1} प्रतिशत है।", "Battery {1}% irukku.", "பேட்டரி {1} சதவீதம் இருக்கு.")
        rule("Battery is at (\\d+)% and charging\\.", "Battery {1}% ide, charge aagtide.", "ಬ್ಯಾಟರಿ {1} ಪರ್ಸೆಂಟ್ ಇದೆ, ಚಾರ್ಜ್ ಆಗ್ತಿದೆ.", "Battery {1}% undi, charge avutondi.", "బ్యాటరీ {1} శాతం ఉంది, ఛార్జ్ అవుతోంది.",
            "Battery {1}% hai, charge ho rahi hai.", "बैटरी {1} प्रतिशत है, चार्ज हो रही है।", "Battery {1}% irukku, charge aagudhu.", "பேட்டரி {1} சதவீதம் இருக்கு, சார்ஜ் ஆகுது.")
        rule("It's (\\d.+ [AP]M)\\.", "Eega {1t}.", "ಈಗ {1t}.", "Ippudu {1t}.", "ఇప్పుడు {1t}.", "Abhi {1t}.", "अभी {1t}।", "Ippo {1t}.", "இப்போ {1t}.")
        rule("Today is (.+)\\.", "Ivattu {1t}.", "ಇವತ್ತು {1t}.", "Ee roju {1t}.", "ఈ రోజు {1t}.", "Aaj {1t} hai.", "आज {1t} है।", "Innaikku {1t}.", "இன்னைக்கு {1t}.")
        rule("(\\S+ GB) free out of (\\S+ GB)\\.", "{2} alli {1} khaali ide.", "{2} ಅಲ್ಲಿ {1} ಖಾಲಿ ಇದೆ.", "{2} lo {1} khaali undi.", "{2} లో {1} ఖాళీ ఉంది.", "{2} mein se {1} khaali hai.", "{2} में से {1} खाली है।", "{2} la {1} kaali ya irukku.", "{2} ல {1} காலியா இருக்கு.")
        rule("Here's what I can do\\. Tap one to try it\\.", "Naanu yenella maadballe anta illide. Ondu tap maadi try maadi.", "ನಾನು ಏನೆಲ್ಲಾ ಮಾಡಬಲ್ಲೆ ಅಂತ ಇಲ್ಲಿದೆ. ಒಂದು ಟ್ಯಾಪ್ ಮಾಡಿ ಟ್ರೈ ಮಾಡಿ.",
            "Nenu em cheyagalano ikkada undi. Okati tap chesi try cheyandi.", "నేను ఏం చేయగలనో ఇక్కడ ఉంది. ఒకటి ట్యాప్ చేసి ట్రై చేయండి.", "Main ye sab kar sakta hoon. Koi ek tap karke dekhiye.", "मैं ये सब कर सकता हूँ। कोई एक टैप करके देखिए।",
            "Naan enna ellam seiven nu inga irukku. Onnu tap panni paarunga.", "நான் என்ன எல்லாம் செய்வேன் னு இங்க இருக்கு. ஒண்ணு டேப் பண்ணிப் பாருங்க.")
        rule("Added to your calendar, (.+?): (.+)\\.", "Calendar ge serisiddini, {1t}: {2}.", "ಕ್ಯಾಲೆಂಡರ್‌ಗೆ ಸೇರಿಸಿದ್ದೀನಿ, {1t}: {2}.", "Calendar lo cherchanu, {1t}: {2}.", "క్యాలెండర్‌లో చేర్చాను, {1t}: {2}.",
            "Calendar mein daal diya, {1t}: {2}.", "कैलेंडर में डाल दिया, {1t}: {2}।", "Calendar la serthutten, {1t}: {2}.", "காலண்டர்ல சேர்த்துட்டேன், {1t}: {2}.")
        rule("Check it and tap save\\.", "Nodi save tap maadi.", "ನೋಡಿ ಸೇವ್ ಟ್ಯಾಪ್ ಮಾಡಿ.", "Chusi save tap cheyandi.", "చూసి సేవ్ ట్యాప్ చేయండి.", "Dekhkar save tap kijiye.", "देखकर सेव टैप कीजिए।", "Paathu save tap pannunga.", "பார்த்து சேவ் டேப் பண்ணுங்க.")

        rule("Here's your home screen\\.", "Home screen illide.", "ಹೋಮ್ ಸ್ಕ್ರೀನ್ ಇಲ್ಲಿದೆ.", "Home screen idi.", "హోమ్ స్క్రీన్ ఇది.", "Home screen ye raha.", "होम स्क्रीन ये रहा।", "Home screen idho.", "ஹோம் ஸ்கிரீன் இதோ.")
        rule("Android lets no ordinary app switch the phone off or restart it\\. Hold the power button\\.",
            "Phone off athava restart maadoke Android yaava app gu bidalla. Power button otti hididukolli.", "ಫೋನ್ ಆಫ್ ಅಥವಾ ರೀಸ್ಟಾರ್ಟ್ ಮಾಡೋಕೆ ಆಂಡ್ರಾಯ್ಡ್ ಯಾವ ಆ್ಯಪ್‌ಗೂ ಬಿಡಲ್ಲ. ಪವರ್ ಬಟನ್ ಒತ್ತಿ ಹಿಡಿದುಕೊಳ್ಳಿ.",
            "Phone off leda restart cheyadaniki Android e app ki anumatinchadu. Power button nokki pattukondi.", "ఫోన్ ఆఫ్ లేదా రీస్టార్ట్ చేయడానికి ఆండ్రాయిడ్ ఏ యాప్‌కి అనుమతించదు. పవర్ బటన్ నొక్కి పట్టుకోండి.",
            "Phone band ya restart karne ki ijazat Android kisi app ko nahi deta. Power button dabakar rakhiye.", "फोन बंद या रीस्टार्ट करने की इजाज़त एंड्रॉइड किसी ऐप को नहीं देता। पावर बटन दबाकर रखिए।",
            "Phone off illa restart panna Android endha app ayum vidaadhu. Power button ah azhuthi pidinga.", "ஃபோன் ஆஃப் இல்ல ரீஸ்டார்ட் பண்ண ஆண்ட்ராய்ட் எந்த ஆப்பையும் விடாது. பவர் பட்டனை அழுத்திப் பிடிங்க.")
        rule("Android keeps screenshots to itself\\. Press power and volume down together\\.",
            "Screenshot tegiyoke Android app ge bidalla. Power mattu volume down ottige otti.", "ಸ್ಕ್ರೀನ್‌ಶಾಟ್ ತೆಗೆಯೋಕೆ ಆಂಡ್ರಾಯ್ಡ್ ಆ್ಯಪ್‌ಗೆ ಬಿಡಲ್ಲ. ಪವರ್ ಮತ್ತು ವಾಲ್ಯೂಮ್ ಡೌನ್ ಒಟ್ಟಿಗೆ ಒತ್ತಿ.",
            "Screenshot teeyadaniki Android app ni anumatinchadu. Power, volume down kalipi nokkandi.", "స్క్రీన్‌షాట్ తీయడానికి ఆండ్రాయిడ్ యాప్‌ని అనుమతించదు. పవర్, వాల్యూమ్ డౌన్ కలిపి నొక్కండి.",
            "Screenshot lene ki ijazat Android app ko nahi deta. Power aur volume down saath dabaiye.", "स्क्रीनशॉट लेने की इजाज़त एंड्रॉइड ऐप को नहीं देता। पावर और वॉल्यूम डाउन साथ दबाइए।",
            "Screenshot edukka Android app ah vidaadhu. Power um volume down um sethu azhuthunga.", "ஸ்கிரீன்ஷாட் எடுக்க ஆண்ட்ராய்ட் ஆப்பை விடாது. பவரும் வால்யூம் டவுனும் சேர்த்து அழுத்துங்க.")
        rule("Android lets no ordinary app lock the screen\\. Press the power button\\.",
            "Screen lock maadoke Android yaava app gu bidalla. Power button otti.", "ಸ್ಕ್ರೀನ್ ಲಾಕ್ ಮಾಡೋಕೆ ಆಂಡ್ರಾಯ್ಡ್ ಯಾವ ಆ್ಯಪ್‌ಗೂ ಬಿಡಲ್ಲ. ಪವರ್ ಬಟನ್ ಒತ್ತಿ.",
            "Screen lock cheyadaniki Android e app ki anumatinchadu. Power button nokkandi.", "స్క్రీన్ లాక్ చేయడానికి ఆండ్రాయిడ్ ఏ యాప్‌కి అనుమతించదు. పవర్ బటన్ నొక్కండి.",
            "Screen lock karne ki ijazat Android kisi app ko nahi deta. Power button dabaiye.", "स्क्रीन लॉक करने की इजाज़त एंड्रॉइड किसी ऐप को नहीं देता। पावर बटन दबाइए।",
            "Screen lock panna Android endha app ayum vidaadhu. Power button ah azhuthunga.", "ஸ்கிரீன் லாக் பண்ண ஆண்ட்ராய்ட் எந்த ஆப்பையும் விடாது. பவர் பட்டனை அழுத்துங்க.")
        rule("One switch at a time, please\\. Which one first\\?", "Ondondaagi maadona. Modalu yaavudu?", "ಒಂದೊಂದಾಗಿ ಮಾಡೋಣ. ಮೊದಲು ಯಾವುದು?", "Okkokkati cheddam. Mundu edi?", "ఒక్కొక్కటి చేద్దాం. ముందు ఏది?",
            "Ek ek karke karte hain. Pehle kaunsa?", "एक एक करके करते हैं। पहले कौन सा?", "Onnu onna pannalaam. Mudhalla edhu?", "ஒண்ணு ஒண்ணா பண்ணலாம். முதல்ல எது?")
        rule("I can remind you once, every day or on certain weekdays, but not every hour\\.",
            "Ondu sala, prati dina, athava kelavu dinagalalli nenapisaballe. Prati gante ge aagalla.", "ಒಂದು ಸಲ, ಪ್ರತಿ ದಿನ, ಅಥವಾ ಕೆಲವು ದಿನಗಳಲ್ಲಿ ನೆನಪಿಸಬಲ್ಲೆ. ಪ್ರತಿ ಗಂಟೆಗೆ ಆಗಲ್ಲ.",
            "Okkasari, prati roju, leda konni rojullo gurtu cheyagalanu. Prati gantaki cheyalenu.", "ఒక్కసారి, ప్రతి రోజు, లేదా కొన్ని రోజుల్లో గుర్తు చేయగలను. ప్రతి గంటకి చేయలేను.",
            "Ek baar, har roz ya kuch khaas dinon par yaad dila sakta hoon. Har ghante nahi.", "एक बार, हर रोज़ या कुछ खास दिनों पर याद दिला सकता हूँ। हर घंटे नहीं।",
            "Oru thadava, dhinamum, illa sila naal la nyabagapaduthuven. Ovvoru mani neramum mudiyaadhu.", "ஒரு தடவ, தினமும், இல்ல சில நாள்ல ஞாபகப்படுத்துவேன். ஒவ்வொரு மணி நேரமும் முடியாது.")
        rule("Paused", "Nillisiddini", "ನಿಲ್ಲಿಸಿದ್ದೀನಿ", "Aapanu", "ఆపాను", "Rok diya", "रोक दिया", "Niruthitten", "நிறுத்திட்டேன்")
        rule("Resuming", "Munduvarisutiddini", "ಮುಂದುವರಿಸ್ತಿದ್ದೀನಿ", "Konasagistunnanu", "కొనసాగిస్తున్నాను", "Phir se chala raha hoon", "फिर से चला रहा हूँ", "Thodaruren", "தொடருறேன்")
        rule("Next", "Mundinadu", "ಮುಂದಿನದು", "Tarvatadi", "తర్వాతది", "Agla", "अगला", "Adutthadhu", "அடுத்தது")
        rule("Previous", "Hindinadu", "ಹಿಂದಿನದು", "Mundatidi", "ముందటిది", "Pichla", "पिछला", "Mundhinadhu", "முந்தினது")

        rule("To set your phone's brightness and rotation, Android needs you to switch on \"Allow modifying system settings\" for Chintu once\\. Then come back\\.",
            "Brightness mattu rotation badalisoke, ondu sala Chintu ge \"Allow modifying system settings\" on maadi. Aamele vaapas banni.", "ಬ್ರೈಟ್ನೆಸ್ ಮತ್ತು ರೊಟೇಶನ್ ಬದಲಿಸೋಕೆ, ಒಂದು ಸಲ ಚಿಂಟುಗೆ ಅಲೋ ಮಾಡಿಫೈಯಿಂಗ್ ಸಿಸ್ಟಮ್ ಸೆಟ್ಟಿಂಗ್ಸ್ ಆನ್ ಮಾಡಿ. ಆಮೇಲೆ ವಾಪಸ್ ಬನ್ನಿ.",
            "Brightness, rotation marchadaniki, okkasari Chintu ki \"Allow modifying system settings\" on cheyandi. Tarvata venakki randi.", "బ్రైట్నెస్, రొటేషన్ మార్చడానికి, ఒక్కసారి చింటుకి అలో మాడిఫైయింగ్ సిస్టమ్ సెట్టింగ్స్ ఆన్ చేయండి. తర్వాత వెనక్కి రండి.",
            "Brightness aur rotation badalne ke liye ek baar Chintu ka \"Allow modifying system settings\" on kijiye. Phir wapas aaiye.", "ब्राइटनेस और रोटेशन बदलने के लिए एक बार चिंटू का अलाउ मॉडिफाइंग सिस्टम सेटिंग्स ऑन कीजिए। फिर वापस आइए।",
            "Brightness, rotation maatha, oru thadava Chintu ku \"Allow modifying system settings\" on pannunga. Appuram thirumbi vaanga.", "பிரைட்னஸ், ரொட்டேஷன் மாத்த, ஒரு தடவ சிண்டுக்கு அலோ மாடிஃபையிங் சிஸ்டம் செட்டிங்ஸ் ஆன் பண்ணுங்க. அப்புறம் திரும்பி வாங்க.")
        rule("To use silent and Do not disturb, Android needs you to switch Chintu on in this list once\\. Then come back\\.",
            "Silent mattu Do not disturb ge, ee list nalli ondu sala Chintu na on maadi. Aamele vaapas banni.", "ಸೈಲೆಂಟ್ ಮತ್ತು ಡು ನಾಟ್ ಡಿಸ್ಟರ್ಬ್‌ಗೆ, ಈ ಲಿಸ್ಟ್‌ನಲ್ಲಿ ಒಂದು ಸಲ ಚಿಂಟುನ ಆನ್ ಮಾಡಿ. ಆಮೇಲೆ ವಾಪಸ್ ಬನ್ನಿ.",
            "Silent, Do not disturb kosam, ee list lo okkasari Chintu ni on cheyandi. Tarvata venakki randi.", "సైలెంట్, డు నాట్ డిస్టర్బ్ కోసం, ఈ లిస్ట్‌లో ఒక్కసారి చింటుని ఆన్ చేయండి. తర్వాత వెనక్కి రండి.",
            "Silent aur Do not disturb ke liye is list mein ek baar Chintu ko on kijiye. Phir wapas aaiye.", "साइलेंट और डू नॉट डिस्टर्ब के लिए इस लिस्ट में एक बार चिंटू को ऑन कीजिए। फिर वापस आइए।",
            "Silent, Do not disturb ku, indha list la oru thadava Chintu va on pannunga. Appuram thirumbi vaanga.", "சைலன்ட், டூ நாட் டிஸ்டர்ப்க்கு, இந்த லிஸ்ட்ல ஒரு தடவ சிண்டுவ ஆன் பண்ணுங்க. அப்புறம் திரும்பி வாங்க.")
        rule("Reminders show as notifications, so Android asks if Chintu may show them\\.",
            "Reminders notification aagi baratte, adakke Android anumati kelutte.", "ರಿಮೈಂಡರ್ ನೋಟಿಫಿಕೇಶನ್ ಆಗಿ ಬರುತ್ತೆ, ಅದಕ್ಕೆ ಆಂಡ್ರಾಯ್ಡ್ ಅನುಮತಿ ಕೇಳುತ್ತೆ.", "Reminders notification ga vastayi, anduke Android anumati adugutundi.", "రిమైండర్లు నోటిఫికేషన్‌గా వస్తాయి, అందుకే ఆండ్రాయిడ్ అనుమతి అడుగుతుంది.",
            "Reminder notification mein aate hain, isliye Android ijazat maangta hai.", "रिमाइंडर नोटिफिकेशन में आते हैं, इसलिए एंड्रॉइड इजाज़त माँगता है।", "Reminders notification ah varum, adhukku Android anumadhi kekkum.", "ரிமைண்டர் நோட்டிஃபிகேஷனா வரும், அதுக்கு ஆண்ட்ராய்ட் அனுமதி கேக்கும்.")
        rule("To remind you on the minute, Android needs you to allow exact alarms for Chintu once\\. Then come back\\.",
            "Sariyaada samayakke nenapisoke, ondu sala Chintu ge exact alarms allow maadi. Aamele vaapas banni.", "ಸರಿಯಾದ ಸಮಯಕ್ಕೆ ನೆನಪಿಸೋಕೆ, ಒಂದು ಸಲ ಚಿಂಟುಗೆ ಎಕ್ಸಾಕ್ಟ್ ಅಲಾರ್ಮ್ಸ್ ಅಲೋ ಮಾಡಿ. ಆಮೇಲೆ ವಾಪಸ್ ಬನ್ನಿ.",
            "Sariggaa time ki gurtu cheyadaniki, okkasari Chintu ki exact alarms allow cheyandi. Tarvata venakki randi.", "సరిగ్గా టైమ్‌కి గుర్తు చేయడానికి, ఒక్కసారి చింటుకి ఎక్జాక్ట్ అలారమ్స్ అలో చేయండి. తర్వాత వెనక్కి రండి.",
            "Theek samay par yaad dilane ke liye ek baar Chintu ko exact alarms allow kijiye. Phir wapas aaiye.", "ठीक समय पर याद दिलाने के लिए एक बार चिंटू को एग्ज़ैक्ट अलार्म अलाउ कीजिए। फिर वापस आइए।",
            "Sariyana nerathukku nyabagapadutha, oru thadava Chintu ku exact alarms allow pannunga. Appuram thirumbi vaanga.", "சரியான நேரத்துக்கு ஞாபகப்படுத்த, ஒரு தடவ சிண்டுக்கு எக்ஸாக்ட் அலாரம் அலோ பண்ணுங்க. அப்புறம் திரும்பி வாங்க.")
        rule("To put this in your calendar by itself, Android asks for calendar access\\.",
            "Idanna nimma calendar ge serisoke, Android calendar anumati kelutte.", "ಇದನ್ನ ನಿಮ್ಮ ಕ್ಯಾಲೆಂಡರ್‌ಗೆ ಸೇರಿಸೋಕೆ, ಆಂಡ್ರಾಯ್ಡ್ ಕ್ಯಾಲೆಂಡರ್ ಅನುಮತಿ ಕೇಳುತ್ತೆ.", "Deenni mee calendar lo cherchadaniki, Android calendar anumati adugutundi.", "దీన్ని మీ క్యాలెండర్‌లో చేర్చడానికి, ఆండ్రాయిడ్ క్యాలెండర్ అనుమతి అడుగుతుంది.",
            "Ise aapke calendar mein daalne ke liye Android calendar ki ijazat maangta hai.", "इसे आपके कैलेंडर में डालने के लिए एंड्रॉइड कैलेंडर की इजाज़त माँगता है।", "Idha unga calendar la serkka, Android calendar anumadhi kekkum.", "இதை உங்க காலண்டர்ல சேர்க்க, ஆண்ட்ராய்ட் காலண்டர் அனுமதி கேக்கும்.")
        rule("Okay\\. I can't do that without it\\. You can allow it later in Chintu's Setup\\.",
            "Sari. Adu illade idu aagalla. Aamele Chintu Setup nalli allow maadabahudu.", "ಸರಿ. ಅದು ಇಲ್ಲದೆ ಇದು ಆಗಲ್ಲ. ಆಮೇಲೆ ಚಿಂಟು ಸೆಟಪ್‌ನಲ್ಲಿ ಅಲೋ ಮಾಡಬಹುದು.", "Sare. Adi lekunda idi cheyalenu. Tarvata Chintu Setup lo allow cheyochu.", "సరే. అది లేకుండా ఇది చేయలేను. తర్వాత చింటు సెటప్‌లో అలో చేయొచ్చు.",
            "Theek hai. Uske bina ye nahi ho sakta. Baad mein Chintu ke Setup mein allow kar sakte hain.", "ठीक है। उसके बिना ये नहीं हो सकता। बाद में चिंटू के सेटअप में अलाउ कर सकते हैं।", "Sari. Adhu illama idha seiya mudiyaadhu. Appuram Chintu Setup la allow pannalaam.", "சரி. அது இல்லாம இதைச் செய்ய முடியாது. அப்புறம் சிண்டு செட்டப்ல அலோ பண்ணலாம்.")
    }

    /** "At 6 o'clock" is one word in these languages. */
    private val endings = mapOf(
        "gante ge" to "gantege", "ಗಂಟೆ ಕ್ಕೆ" to "ಗಂಟೆಗೆ", "gantalu ki" to "gantalaki", "గంటలు కి" to "గంటలకి",
        "mani ku" to "manikku", "மணி க்கு" to "மணிக்கு",
    )

    fun of(text: String, language: Language): Phrases.Line? {
        for (rule in rules) {
            val found = rule.pattern.matchEntire(text) ?: continue
            val line = rule.lines[language] ?: return null
            fun fill(template: String, spoken: Boolean) = Regex("\\{(\\d)(t?)\\}").replace(template) {
                val said = found.groupValues.getOrElse(it.groupValues[1].toInt()) { "" }
                if (it.groupValues[2].isEmpty()) said else local(said, language, spoken)
            }.let { joined -> endings.entries.fold(joined) { all, (apart, together) -> all.replace(apart, together) } }
            return Phrases.Line(fill(line.shown, false), fill(line.spoken, true))
        }
        return null
    }

    /** One English word or phrase and, for each language, shown and spoken. */
    private val words: List<Pair<Regex, List<String>>> = listOf(
        "every day" to "prati dina|ಪ್ರತಿ ದಿನ|prati roju|ప్రతి రోజు|har roz|हर रोज़|dhinamum|தினமும்",
        "on weekdays" to "Somavaradinda Shukravaaradavarege|ಸೋಮವಾರದಿಂದ ಶುಕ್ರವಾರದವರೆಗೆ|Somavaram nundi Shukravaram varaku|సోమవారం నుండి శుక్రవారం వరకు|Somvar se Shukravar|सोमवार से शुक्रवार|Thingal mudhal Velli varai|திங்கள் முதல் வெள்ளி வரை",
        "today" to "ivattu|ಇವತ್ತು|ee roju|ఈ రోజు|aaj|आज|innaikku|இன்னைக்கு",
        "tomorrow" to "naale|ನಾಳೆ|repu|రేపు|kal|कल|naalaikku|நாளைக்கு",
        "every" to "prati|ಪ್ರತಿ|prati|ప్రతి|har|हर|ovvoru|ஒவ்வொரு",
        "Monday" to "Somavara|ಸೋಮವಾರ|Somavaram|సోమవారం|Somvar|सोमवार|Thingal|திங்கள்",
        "Tuesday" to "Mangalavara|ಮಂಗಳವಾರ|Mangalavaram|మంగళవారం|Mangalvar|मंगलवार|Sevvai|செவ்வாய்",
        "Wednesday" to "Budhavara|ಬುಧವಾರ|Budhavaram|బుధవారం|Budhvar|बुधवार|Budhan|புதன்",
        "Thursday" to "Guruvara|ಗುರುವಾರ|Guruvaram|గురువారం|Guruvar|गुरुवार|Viyazhan|வியாழன்",
        "Friday" to "Shukravara|ಶುಕ್ರವಾರ|Shukravaram|శుక్రవారం|Shukravar|शुक्रवार|Velli|வெள்ளி",
        "Saturday" to "Shanivara|ಶನಿವಾರ|Shanivaram|శనివారం|Shanivar|शनिवार|Sani|சனி",
        "Sunday" to "Bhanuvara|ಭಾನುವಾರ|Aadivaram|ఆదివారం|Ravivar|रविवार|Nyayiru|ஞாயிறு",
        "January" to "January|ಜನವರಿ|January|జనవరి|January|जनवरी|January|ஜனவரி",
        "February" to "February|ಫೆಬ್ರವರಿ|February|ఫిబ్రవరి|February|फ़रवरी|February|பிப்ரவரி",
        "March" to "March|ಮಾರ್ಚ್|March|మార్చి|March|मार्च|March|மார்ச்",
        "April" to "April|ಏಪ್ರಿಲ್|April|ఏప్రిల్|April|अप्रैल|April|ஏப்ரல்",
        "May" to "May|ಮೇ|May|మే|May|मई|May|மே",
        "June" to "June|ಜೂನ್|June|జూన్|June|जून|June|ஜூன்",
        "July" to "July|ಜುಲೈ|July|జూలై|July|जुलाई|July|ஜூலை",
        "August" to "August|ಆಗಸ್ಟ್|August|ఆగస్టు|August|अगस्त|August|ஆகஸ்ட்",
        "September" to "September|ಸೆಪ್ಟೆಂಬರ್|September|సెప్టెంబర్|September|सितंबर|September|செப்டம்பர்",
        "October" to "October|ಅಕ್ಟೋಬರ್|October|అక్టోబర్|October|अक्टूबर|October|அக்டோபர்",
        "November" to "November|ನವೆಂಬರ್|November|నవంబర్|November|नवंबर|November|நவம்பர்",
        "December" to "December|ಡಿಸೆಂಬರ್|December|డిసెంబర్|December|दिसंबर|December|டிசம்பர்",
        "hours?" to "gante|ಗಂಟೆ|gantala|గంటల|ghante|घंटे|mani neram|மணி நேரம்",
        "minutes?" to "nimisha|ನಿಮಿಷ|nimishala|నిమిషాల|minute|मिनट|nimisham|நிமிஷம்",
        "seconds?" to "second|ಸೆಕೆಂಡ್|secondla|సెకండ్ల|second|सेकंड|second|செகண்ட்",
        "Auto brightness" to "Auto brightness|ಆಟೋ ಬ್ರೈಟ್ನೆಸ್|Auto brightness|ఆటో బ్రైట్నెస్|Auto brightness|ऑटो ब्राइटनेस|Auto brightness|ஆட்டோ பிரைட்னஸ்",
        "Torch" to "Torch|ಟಾರ್ಚ್|Torch|టార్చ్|Torch|टॉर्च|Torch|டார்ச்",
        "Wi-Fi" to "Wi-Fi|ವೈಫೈ|Wi-Fi|వైఫై|Wi-Fi|वाईफाई|Wi-Fi|வைஃபை",
        "Bluetooth" to "Bluetooth|ಬ್ಲೂಟೂತ್|Bluetooth|బ్లూటూత్|Bluetooth|ब्लूटूथ|Bluetooth|ப்ளூடூத்",
        "Mobile data" to "Mobile data|ಮೊಬೈಲ್ ಡೇಟಾ|Mobile data|మొబైల్ డేటా|Mobile data|मोबाइल डेटा|Mobile data|மொபைல் டேட்டா",
        "[Hh]otspot" to "Hotspot|ಹಾಟ್‌ಸ್ಪಾಟ್|Hotspot|హాట్‌స్పాట్|Hotspot|हॉटस्पॉट|Hotspot|ஹாட்ஸ்பாட்",
        "[Aa]irplane mode" to "Airplane mode|ಏರ್‌ಪ್ಲೇನ್ ಮೋಡ್|Airplane mode|ఎయిర్‌ప్లేన్ మోడ్|Airplane mode|एयरप्लेन मोड|Airplane mode|ஏர்பிளேன் மோட்",
        "[Ll]ocation" to "Location|ಲೊಕೇಶನ್|Location|లొకేషన్|Location|लोकेशन|Location|லொகேஷன்",
        "Do not disturb" to "Do not disturb|ಡು ನಾಟ್ ಡಿಸ್ಟರ್ಬ್|Do not disturb|డు నాట్ డిస్టర్బ్|Do not disturb|डू नॉट डिस्टर्ब|Do not disturb|டூ நாட் டிஸ்டர்ப்",
        "Auto-rotate" to "Auto-rotate|ಆಟೋ ರೊಟೇಟ್|Auto-rotate|ఆటో రొటేట్|Auto-rotate|ऑटो रोटेट|Auto-rotate|ஆட்டோ ரொட்டேட்",
        "[Bb]attery saver" to "Battery saver|ಬ್ಯಾಟರಿ ಸೇವರ್|Battery saver|బ్యాటరీ సేవర్|Battery saver|बैटरी सेवर|Battery saver|பேட்டரி சேவர்",
    ).map { (english, said) -> Regex("\\b$english\\b") to said.split('|') }

    private val clock = Regex("(?:at )?\\b(\\d{1,2}):(\\d\\d) ([AP])M\\b")

    /** Parts of the day and "o'clock", which stand where English has AM and PM. */
    private val parts = mapOf(
        "morning" to "beligge|ಬೆಳಿಗ್ಗೆ|udayam|ఉదయం|subah|सुबह|kaalai|காலை",
        "afternoon" to "madhyahna|ಮಧ್ಯಾಹ್ನ|madhyahnam|మధ్యాహ్నం|dopahar|दोपहर|mathiyam|மதியம்",
        "evening" to "sanje|ಸಂಜೆ|saayantram|సాయంత్రం|shaam|शाम|maalai|மாலை",
        "night" to "raatri|ರಾತ್ರಿ|raatri|రాత్రి|raat|रात|iravu|இரவு",
        "oclock" to "gante|ಗಂಟೆ|gantalu|గంటలు|baje|बजे|mani|மணி",
    ).mapValues { it.value.split('|') }

    private fun local(said: String, language: Language, spoken: Boolean): String {
        val at = order.indexOf(language) * 2 + if (spoken) 1 else 0
        var text = clock.replace(said) {
            val (hour, minute, half) = it.destructured
            val h = hour.toInt() % 12 + if (half == "P") 12 else 0
            val part = when (h) {
                in 4..11 -> "morning"
                in 12..15 -> "afternoon"
                in 16..18 -> "evening"
                else -> "night"
            }
            "${parts[part]!![at]} $hour${if (minute == "00") "" else ":$minute"} ${parts["oclock"]!![at]}"
        }
        text = text.replace(Regex("\\bon (?=[A-Z\\d])"), "")
        for ((english, lines) in words) text = english.replace(text, lines[at])
        return text
    }
}
