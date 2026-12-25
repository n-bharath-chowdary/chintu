package com.jarvis.assistant.core

/** Deterministic rules for the everyday commands, so they work without the language model. */
object CommandParser {
    private val leading = Regex("^(?:(?:hey|ok|okay)\\s+)?(?:jarvis\\b[\\s,]*)?(?:(?:can|could|would) you\\s+)?(?:please\\s+)?", RegexOption.IGNORE_CASE)
    private val trailing = Regex("(?:\\s+(?:please|for me|now))+$", RegexOption.IGNORE_CASE)
    private val open = Regex("^(?:open|launch|start)\\s+(?:the\\s+)?(.+?)(?:\\s+app)?$", RegexOption.IGNORE_CASE)
    private val play = Regex("^play(?:\\s+(.+?))?(?:\\s+(?:on|in|using)\\s+(spotify|youtube music|yt music|youtube))?$", RegexOption.IGNORE_CASE)
    private val genericMusic = setOf("music", "some music", "a song", "songs", "something", "some songs", "my music")

    fun parse(input: String): Command {
        val raw = input.trim().trimEnd('.', '!', '?').trim()
        val text = raw.replaceFirst(leading, "").replace(trailing, "").trim()
        val lower = text.lowercase()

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

        if (lower.startsWith("call ") || lower == "answer" || lower.startsWith("answer the call")) {
            return Command.Unsupported("I can't make or answer calls yet.")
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
