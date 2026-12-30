package com.chintu.assistant.core

import java.time.LocalDateTime

/** Deterministic rules for the everyday commands, so they work without the language model. */
object CommandParser {
    private val leading = Regex("^(?:(?:hey|ok|okay)\\b[\\s,]*)?(?:chintu\\b[\\s,]*)?(?:(?:can|could|would) you\\s+)?(?:please\\s+)?", RegexOption.IGNORE_CASE)
    private val trailing = Regex("(?:\\s+(?:please|for me|now))+$", RegexOption.IGNORE_CASE)
    private val open = Regex("^(?:open|launch|start)\\s+(?:the\\s+)?(.+?)(?:\\s+app)?$", RegexOption.IGNORE_CASE)
    private val play = Regex("^play(?:\\s+(.+?))?(?:\\s+(?:on|in|using)\\s+(spotify|youtube music|yt music|youtube|jiosaavn|gaana|wynk|amazon music|apple music))?$", RegexOption.IGNORE_CASE)
    private val genericMusic = setOf("music", "some music", "a song", "songs", "something", "some songs", "my music")

    private val read = Regex("^read(?: out)?(?: (?:it|that|this|(?:(?:the|my|that) )?(?:(?:last|new|latest|unread) )?(messages?|msgs?|one)))?(?: out)?(?: to me)?(?: from (.+))?$")
    private val readOf = Regex("^read (?:my )?(.+?)'s (?:messages?|msg|chats?)$")
    private val whatSaid = Regex("^what did (.+?) (?:say|send|text|message)(?: me)?$")
    private val whatIsIt = Regex("^(?:what does it say|what(?:'s| is) the (?:message|msg))$")
    private val replyTo = Regex("^(?:reply|respond)(?: back)? to (?!(?:him|her|them|it|that)\\b)(.+?)(?:[\\s,:]+(?:saying|say|that) (.+))?$", RegexOption.IGNORE_CASE)
    private val reply = Regex("^(?:reply|respond)(?: back)?(?: to (?:him|her|them|it|that))?(?:[\\s,:]+(?:saying |say |that )?(.+))?$", RegexOption.IGNORE_CASE)
    private val tell = Regex("^tell (?:him|her|them) (?:that )?(.+)$", RegexOption.IGNORE_CASE)
    private val someone = setOf("he", "she", "they", "it", "that")

    private fun readCommand(lower: String): Command? {
        read.matchEntire(lower)?.let {
            val noun = it.groupValues[1]
            return Command.ReadMessage(it.groupValues[2].ifEmpty { null }, noun == "messages" || noun == "msgs")
        }
        readOf.matchEntire(lower)?.let { return Command.ReadMessage(it.groupValues[1]) }
        whatSaid.matchEntire(lower)?.let { m -> return Command.ReadMessage(m.groupValues[1].takeUnless { it in someone }) }
        return if (whatIsIt.matches(lower)) Command.ReadMessage() else null
    }

    /** Takes the words as spoken: "now" and "please" at the end belong to the message. */
    private fun replyCommand(said: String): Command? {
        replyTo.matchEntire(said)?.let { return Command.ReplyMessage(it.groupValues[2].ifEmpty { null }, it.groupValues[1]) }
        reply.matchEntire(said)?.let { return Command.ReplyMessage(it.groupValues[1].ifEmpty { null }) }
        return tell.matchEntire(said)?.let { Command.ReplyMessage(it.groupValues[1]) }
    }

    private val personNote = Regex("^(?:remember|note(?: down)?|(?:take|make|add) a note)(?: this)? (?:about|for|on) (.+?)(?:\\s*[:,]\\s*| that )(.+)$", RegexOption.IGNORE_CASE)
    private val about = Regex("^(?:what do (?:you|we) (?:know|remember) about|what did i (?:say|tell you) about|tell me about|(?:show|open|read) (?:the |my )?notes? (?:on|about|for)) (.+)$", RegexOption.IGNORE_CASE)

    private val remember = Regex("^remember\\s+(?:that\\s+)?(.+)$", RegexOption.IGNORE_CASE)
    private val note = Regex("^(?:(?:take|write|make|add)\\s+(?:a\\s+)?notes?|note(?:\\s+down)?)[\\s,:]+(?:that\\s+)?(.+)$", RegexOption.IGNORE_CASE)
    private val callPatterns = listOf(
        Regex("^(?:call|phone|ring|dial)(?: up)? (.+)$", RegexOption.IGNORE_CASE),
        Regex("^(?:make|place) a (?:phone )?call to (.+)$", RegexOption.IGNORE_CASE),
        Regex("^give (.+?) a (?:call|ring)$", RegexOption.IGNORE_CASE),
    )
    private val thisIs = Regex("^(?:this|that|he|she) (?:(?:number|contact) )?is my (${People.RELATIONS})(?:'s (?:number|contact))?$", RegexOption.IGNORE_CASE)
    // Said without "remember": "Lakshmi is my mom", "my mom is Lakshmi".
    private val relationLast = Regex("^.+ is my (?:${People.RELATIONS})(?:'s (?:number|contact))?$", RegexOption.IGNORE_CASE)
    private val relationFirst = Regex("^my (?:${People.RELATIONS})(?:'s (?:name|number|contact))? is .+$", RegexOption.IGNORE_CASE)
    // "Who is my boss" asks; "my mom is calling" tells you something. Neither names anyone.
    private val notNaming = Regex("^(?:who|what|where|when|why|how|which)\\b.*|.* is (?:\\w+ing\\b.*|(?:\\S+\\s+){4,}\\S+)$", RegexOption.IGNORE_CASE)
    private val onWhatsApp = Regex("^(.+) (?:on|in|using) whatsapp$", RegexOption.IGNORE_CASE)
    private val saveAs = Regex("^save (.+) as (?:my )?(${People.RELATIONS})$", RegexOption.IGNORE_CASE)
    private val forget = Regex("^forget\\s+(?:about\\s+|that\\s+)?(.+)$", RegexOption.IGNORE_CASE)
    private const val APP = "(whatsapp|messages|sms)"
    // Speech recognition often hears "chats" as "charts".
    private const val CHAT = "(?:chat|chats|chart|charts)"
    private val chatPatterns = listOf(
        // open WhatsApp and Ravi's chat (in it)
        Regex("^open $APP and (?:then )?(?:open )?(?:the )?(?<who>.+?)(?:'s)? $CHAT(?: in it)?$", RegexOption.IGNORE_CASE) to (1 to 2),
        Regex("^open $APP $CHAT (?:with|of) (?<who>.+)$", RegexOption.IGNORE_CASE) to (1 to 2),
        // open Ravi's chat on WhatsApp
        Regex("^open (?:the )?(?<who>.+?)(?:'s)? $CHAT (?:in|on) $APP$", RegexOption.IGNORE_CASE) to (2 to 1),
        Regex("^open (?:the )?$CHAT (?:with|of) (?<who>.+?)(?: (?:in|on) $APP)?$", RegexOption.IGNORE_CASE) to (2 to 1),
    )

    private fun chat(text: String): Command? {
        for ((pattern, groups) in chatPatterns) {
            val found = pattern.matchEntire(text) ?: continue
            val (app, who) = groups
            return Command.OpenChat(found.groupValues[who].trim(), found.groupValues[app].lowercase() in setOf("messages", "sms"))
        }
        return null
    }

    private val mail = Regex("^(?:(?:check|read|open|show)\\s+)?(?:my\\s+)?(?:new\\s+|unread\\s+)?(?:e-?mails?|mails?|inbox)$")
    private val agendaAsk = Regex("^(?:(?:what's|whats|what is|show|read|check|tell me)\\s+)?(?:(?:on\\s+)?my\\s+)?(?:calendar|schedule|meetings?|agenda|on)(?:\\s+(?:for\\s+)?(today|tomorrow))?$")

    private fun agenda(lower: String): AgendaDay? {
        if (lower == "next meeting" || lower == "my next meeting" || lower == "when is my next meeting") return AgendaDay.NEXT
        val day = agendaAsk.matchEntire(lower)?.groupValues?.get(1) ?: return null
        // "on" alone ("what's on") needs a day, so a bare "on" is not read as a calendar question.
        if (day.isEmpty() && (lower == "on" || lower.endsWith(" on"))) return null
        return if (day == "tomorrow") AgendaDay.TOMORROW else AgendaDay.TODAY
    }

    // The screen. "read this" and "read it" stay with messages, so reading needs the word screen or page.
    private const val PAGE = "(?:screen|page|article|web ?page)"
    private const val THING = "(?:page|article|web ?page|post|chat|e-?mail|mail|message|thread|document)"
    private val screenRead = Regex(
        "^read(?: out| aloud)?(?: to)?(?: me)?(?: (?:what(?:'s| is)|everything|the text|the words))?" +
            "(?: (?:on|from|in))?(?: (?:the|my|this))? $PAGE(?: out| aloud)?(?: to me)?$",
    )
    private val screenDescribe = Regex(
        "^(?:(?:(?:tell|show) me )?what(?:'s|s| is) (?:on|in) (?:(?:the|my|this) )?(?:screen|page)|" +
            "what(?:'s| is) this (?:screen|page)|what am i (?:looking at|seeing)|" +
            "what do you see(?: on (?:the|my|this) screen)?|(?:look at|check|see) (?:the|my|this) screen)$",
    )
    private val screenSummary = Regex(
        "^(?:summari[sz]e|sum up|tl;?dr|(?:(?:give me|tell me|what(?:'s| is)) )?(?:a |the )?(?:summary|gist)(?: of)?)" +
            "(?: (?:this|that|it))?(?: (?:what(?:'s| is) )?(?:on )?(?:(?:(?:the|my|this) )?screen|(?:(?:the|this) )?$THING))?" +
            "(?: (?:on|from) (?:the|my|this) screen)?$",
    )
    private val screenQuestions = listOf(
        // A question that points at the screen: "what time is the meeting on this page".
        Regex(
            "^(?:what|who|when|where|which|why|how|is|are|does|do|did|can|tell me|explain|find|translate|" +
                "summari[sz]e|give me|show me|any)\\b.*\\b(?:(?:on|in|from|at) (?:(?:the|my|this) )?screen|this screen|" +
                "(?:on|in|from|of|about) this $THING)\\b.*",
        ),
        Regex("^(?:on|in|from) (?:(?:the|my|this) screen|this page)[,:]? .+"),
        Regex(
            "^(?:what does this (?:say|mean)(?: about .+)?|what(?:'s| is) this(?: $THING)? about|explain this|" +
                "translate (?:this|(?:the|my) screen)(?: (?:to|into) .+)?)$",
        ),
    )

    private fun screen(lower: String): ScreenAsk? = when {
        screenRead.matches(lower) -> ScreenAsk.READ
        screenDescribe.matches(lower) -> ScreenAsk.DESCRIBE
        screenSummary.matches(lower) -> ScreenAsk.SUMMARY
        screenQuestions.any { it.matches(lower) } -> ScreenAsk.QUESTION
        else -> null
    }

    // Just calling Chintu, with nothing asked yet.
    private val greeting = Regex(
        "^(?:(?:hi|hello|hey|namaste|namaskara|namaskaram|vanakkam)(?: there)?(?: chintu)?(?: wake up)?|chintu(?: wake up)?|wake up(?: chintu)?)$",
        RegexOption.IGNORE_CASE,
    )

    private const val FOREVER = "(?: only)?(?: from now(?: on)?)?"
    private val myLanguage = Regex(
        "^(?:(?:talk|speak|reply|answer|chat|respond)(?: (?:to|with))?(?: me)?(?: only)?(?: in)?|i (?:speak|talk in)) (${Language.NAMES})$FOREVER$",
        RegexOption.IGNORE_CASE,
    )
    private val replyIn = Regex(
        "^(?:reply|respond|talk|speak|chat|message|text) (?:to|with) (.+?) (?:only )?in (${Language.NAMES})$FOREVER$",
        RegexOption.IGNORE_CASE,
    )
    private val speaks = Regex(
        "^(?:remember (?:that )?)?(?!(?:who|what|which|do|does|nobody|everyone)\\b)(.+?) (?:speaks|talks in|talks|chats in|texts in|writes in) (${Language.NAMES})$FOREVER$",
        RegexOption.IGNORE_CASE,
    )
    private val myName = Regex("^(?:my name is|my name's) (.+)$", RegexOption.IGNORE_CASE)

    private fun language(text: String): Command? {
        myLanguage.matchEntire(text)?.let { return Command.SetLanguage(null, Language.named(it.groupValues[1])!!) }
        val found = replyIn.matchEntire(text) ?: speaks.matchEntire(text) ?: return null
        val who = found.groupValues[1].trim()
        return Command.SetLanguage(who.takeUnless { it.lowercase() == "me" }, Language.named(found.groupValues[2])!!)
    }

    fun parse(input: String, now: LocalDateTime = LocalDateTime.now()): Command {
        val raw = input.trim().trimEnd('.', '!', '?').trim()
        val text = raw.replaceFirst(leading, "").replace(trailing, "").trim()
        val lower = text.lowercase()

        if (greeting.matches(raw.replace(",", ""))) return Command.Greet
        // "Remind me to reply to Ravi at 5" is a reminder, not a reply.
        PhoneSpeech.parse(raw, now)?.let { return it }
        IndianSpeech.parse(raw)?.let { return it }
        language(text)?.let { return it }
        myName.matchEntire(text)?.let { m -> Greeting.name(m.groupValues[1])?.let { return Command.MyName(it) } }

        replyCommand(input.trim().replaceFirst(leading, "").trim())?.let { return it }

        when (lower) {
            "pause", "pause music", "pause the music", "stop music", "stop the music", "pause the song" ->
                return Command.Control(MediaControl.PAUSE)
            "resume", "resume music", "continue", "continue playing", "unpause" ->
                return Command.Control(MediaControl.PLAY)
            "next", "next song", "next track", "skip", "skip song", "skip this song" ->
                return Command.Control(MediaControl.NEXT)
            "previous", "previous song", "previous track", "last song" ->
                return Command.Control(MediaControl.PREVIOUS)
        }

        personNote.matchEntire(text)?.let { return Command.PersonNote(it.groupValues[1], it.groupValues[2]) }
        screen(lower.replace('’', '\''))?.let { return Command.Screen(it, text) }
        about.matchEntire(text)?.let { return Command.About(it.groupValues[1]) }
        note.matchEntire(text)?.let { return Command.TakeNote(it.groupValues[1]) }
        remember.matchEntire(text)?.let { return Command.Remember(it.groupValues[1]) }
        if (lower == "what do you remember" || lower == "what did i ask you to remember") return Command.Recall
        forget.matchEntire(text)?.let { return Command.Forget(it.groupValues[1]) }
        readCommand(lower)?.let { return it }
        chat(text)?.let { return it }
        if (mail.matches(lower)) return Command.CheckMail
        agenda(lower)?.let { return Command.Agenda(it) }

        thisIs.matchEntire(text)?.let { return Command.ThisIs(it.groupValues[1].lowercase()) }
        saveAs.matchEntire(text)?.let { return Command.Remember("${it.groupValues[1]} is my ${it.groupValues[2]}") }
        if (!notNaming.matches(text) && (relationLast.matches(text) || relationFirst.matches(text))) return Command.Remember(text)
        for (pattern in callPatterns) {
            val who = pattern.matchEntire(text)?.groupValues?.get(1)?.trim() ?: continue
            // A WhatsApp call can't be started from outside, so open the chat where the button is.
            onWhatsApp.matchEntire(who)?.let { return Command.OpenChat(it.groupValues[1].trim()) }
            return Command.Call(who)
        }

        open.matchEntire(text)?.let {
            val name = it.groupValues[1].trim()
            // "open X and do Y" is more than opening an app, so let the model read it.
            return if (" and " in name.lowercase()) Command.Unknown(raw) else Command.OpenApp(name)
        }

        play.matchEntire(text)?.let {
            val what = it.groupValues[1].trim()
            val app = it.groupValues[2].lowercase().replace("yt music", "youtube music").ifEmpty { null }
            val query = what.takeUnless { q -> q.isEmpty() || q.lowercase() in genericMusic }
            return Command.PlayMusic(query, app)
        }

        return Command.Unknown(raw)
    }
}
