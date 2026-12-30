package com.chintu.assistant.core

/** Requests that carry a name: a place, a search, a website, an app's or a settings page. */
internal object PhoneAsk {
    private val I = RegexOption.IGNORE_CASE
    private val polite = Regex("^(?:(?:hey|ok|okay)[\\s,]+)?(?:chintu[\\s,]+)?(?:(?:can|could|would) you\\s+)?(?:please\\s+)?", I)
    private val tail = Regex("(?:\\s+(?:please|for me|now))+$", I)

    private fun all(vararg patterns: String) = patterns.map { Regex(it, I) }

    private val directions = all(
        "(?:(?:show|give|get|tell)(?: me)? )?(?:the )?(?:directions?|route|way)(?: me)? to (.+)",
        "(?:navigate|drive|take me|guide me|start navigation)(?: me)? to (.+)",
        "how (?:do|can|to)(?: i| we)?(?: get to| go to| reach) (.+)",
        "(.+?)(?: ge|ge|ಗೆ| ಗೆ) (?:daari|dari|route|ದಾರಿ|ರೂಟ್|ಮಾರ್ಗ) (?:torisu|thorisu|helu|ತೋರಿಸು|ತೋರಿಸಿ|ಹೇಳು|ಹೇಳಿ)",
        "(.+?)(?: ki| ku|కి| కి|కు| కు) (?:daari|dari|route|దారి|రూట్) (?:chupinchu|choopinchu|cheppu|చూపించు|చూపించండి|చెప్పు)",
        "(.+?) (?:ka|ke|का|के) (?:raasta|rasta|route|रास्ता|रूट) (?:dikhao|batao|दिखाओ|बताओ)",
        "(.+?)(?: ku| kku|ukku|க்கு| க்கு|வுக்கு|ுக்கு) (?:vazhi|vali|route|வழி|ரூட்) (?:kaattu|kaatu|sollu|காட்டு|சொல்லு|காட்டுங்க)",
    )
    private val places = all("where(?: is|'s) (?:the )?(?:nearest|closest) (.+)", "(?:find|show)(?: me)?(?: the| a)? (?:nearest|closest|nearby) (.+)", "(.+) near(?:by| me| here)")

    private const val WHERE = "(youtube|play ?store|google|maps|chrome|the web|the internet|web|internet)"
    private const val TUBE = "youtube|ಯೂಟ್ಯೂಬ್|యూట్యూబ్|यूट्यूब|யூடியூப்"
    private val searches = all(
        "(?:search|look)(?: up)?(?: for)? (.+?) (?:on|in) $WHERE",
        "(?:search|open) $WHERE (?:and search )?for (.+)",
        "open (youtube|play ?store|google|maps) and (?:search(?: for)?|find|look up) (.+)",
        "(?:search|find) (youtube) (.+)",
    )
    private const val GOOGLE = "maps|pay|photos|drive|play|chrome|meet|lens|keep|docs|sheets|slides|calendar|translate|news|home|assistant|one|tv|app|search"
    private val webSearch = all("(?:search|web search|look up)(?: for| up)? (.+)", "google (?!(?:$GOOGLE)\\b)(.+)", "(?:search|find) (?:the )?(?:web|internet|online) for (.+)")
    private val ownSearch = all(
        "(?:(?:$TUBE)(?:ನಲ್ಲಿ|లో|ல| nalli| lo| la| pe| par| में| पर)? )(.+?) (?:search|ಸರ್ಚ್|సెర్చ్|सर्च|சர்ச்|hudukku|huduku|ಹುಡುಕು|vethuku|vetuku|వెతుకు|dhoondo|ढूंढो|khojo|खोजो|thedu|தேடு)(?: \\S+)?",
        "(.+?)(?: anna| annu)? (?:search (?:maadu|madu|maadi)|google (?:maadu|madu)|hudukku|huduku|hudki|ಹುಡುಕು|ಹುಡುಕಿ|ಸರ್ಚ್ ಮಾಡು|ಸರ್ಚ್ ಮಾಡಿ|ಗೂಗಲ್ ಮಾಡು)",
        "(.+?)(?: ni)? (?:search (?:cheyi|cheyyi|chey)|google (?:cheyi|chey)|vethuku|vetuku|వెతుకు|వెతకండి|సెర్చ్ చేయి|సెర్చ్ చెయ్యి|గూగుల్ చేయి)",
        "(.+?)(?: ko| को)? (?:search (?:karo|kar do)|google karo|dhoondo|dhundo|khojo|ढूंढो|ढूँढो|खोजो|सर्च करो|गूगल करो)",
        "(.+?) (?:search (?:pannu|pannunga)|google pannu|thedu|தேடு|தேடுங்க|சர்ச் பண்ணு|கூகுள் பண்ணு)",
    )

    private const val DOMAIN = "((?:https?://)?(?:[a-z0-9-]+\\.)+(?:com|in|org|net|co|io|gov|edu|ai|app|dev|info|me|tv|news|shop|xyz|uk|us)(?:/\\S*)?)"
    private val site = all(
        "(?:open|go to|visit|show(?: me)?|browse|launch)(?: the)?(?: website| site| page)? $DOMAIN(?: website| site)?", DOMAIN,
        "$DOMAIN (?:open|kholo|ಓಪನ್|ఓపెన్|खोलो|ஓபன்)(?: \\S+)?",
    )
    private val HOST = Regex("https://(?:[a-z0-9-]+\\.)+[a-z]{2,}(?:[/?#]\\S*)?", I)

    private val appInfo = all("(?:open |show )?app info (?:for|of|about) (.+)", "(?:uninstall|force stop|force close) (?:the )?(.+?)(?: app)?", "(?:open|show) (.+?) (?:app )?(?:permissions|app info)")
    private val settingsPage = all(
        "(?:(?:open|show|go to|launch)(?: me)? )?(?:the |my )?(.+?) settings?(?: page)?", "(?:open |show |go to )?settings (?:for|of) (?:the )?(.+)",
        "(?:check for |install )?(?:a |the )?(system updates?|software updates?|phone updates?)",
    )
    /** Things that are switched on only on their own page. */
    private val onItsPage = all("(?:(?:turn|switch) (?:on|off) |enable |disable |open )?(?:the )?(dark mode|dark theme|light mode|light theme|night light|eye comfort|vpn|cast|screen cast|data saver)(?: on| off)?", "(?:change|set) (?:the |my )?(wallpaper|ringtone|language|keyboard|screen lock|font size)")

    private val home = Regex("(?:go (?:to )?(?:the )?|show (?:the )?|open (?:the )?)?home(?: ?screen)?|go home", I)
    private val forSomeone = Regex("^(?:reply|respond|tell|send|message|text|remember|note|take a note|read|call|say|write|make a note|add a note|play)\\b", I)

    /** An address safe to open: a web page on a named host. */
    fun address(said: String): String? {
        val url = said.trim().let { if (it.startsWith("http://", true)) "https://" + it.drop(7) else if (it.startsWith("https://", true)) it else "https://$it" }
        return url.takeIf { HOST.matches(it) }
    }

    fun parse(input: String): Command? {
        val said = input.replace("\u200c", "").replace("\u200d", "").trim().trimEnd('.', '!', '?', '।').trim().replaceFirst(polite, "").replace(tail, "")
            .replace(Regex("(?<=\\w) dot (?=(?:com|in|org|net|co|io|gov|edu|ai|app)\\b)", I), ".").trim()
        fun first(patterns: List<Regex>) = patterns.firstNotNullOfOrNull { it.matchEntire(said) }?.groupValues?.drop(1)

        // Someone else's words, or a note: whatever they contain is not for the phone.
        if (forSomeone.containsMatchIn(said)) return null

        if (home.matches(said)) return PhoneCommand.Home
        first(site)?.let { found -> address(found[0])?.let { return PhoneCommand.OpenSite(it) } }
        first(onItsPage)?.let { found -> SettingsPage.named(found[0])?.let { return PhoneCommand.OpenSettings(it) } }
        first(settingsPage)?.let { found -> SettingsPage.named(found[0])?.let { return PhoneCommand.OpenSettings(it) } }
        first(directions)?.let { return PhoneCommand.Directions(it[0].trim()) }
        first(places)?.let { return PhoneCommand.Search(it[0].trim(), SearchIn.MAPS) }
        first(searches)?.let { (a, b) ->
            val (query, where) = if (site(a) != null) b to site(a)!! else a to (site(b) ?: SearchIn.WEB)
            return PhoneCommand.Search(query.trim(), where)
        }
        ownSearch[0].matchEntire(said)?.let { return PhoneCommand.Search(it.groupValues[1].trim(), SearchIn.YOUTUBE) }
        first(webSearch + ownSearch.drop(1))?.let { return PhoneCommand.Search(it[0].trim()) }
        Regex("install (?:the )?(.+?)(?: app)?", I).matchEntire(said)?.let { return PhoneCommand.Search(it.groupValues[1], SearchIn.PLAY_STORE) }
        first(appInfo)?.let { return PhoneCommand.AppInfo(it[0].trim()) }
        return null
    }

    private fun site(word: String): SearchIn? = when (word.lowercase().replace(" ", "")) {
        "youtube" -> SearchIn.YOUTUBE
        "playstore" -> SearchIn.PLAY_STORE
        "maps" -> SearchIn.MAPS
        "google", "chrome", "theweb", "web", "theinternet", "internet" -> SearchIn.WEB
        else -> null
    }
}
