package com.chintu.assistant.core

enum class MediaControl { PLAY, PAUSE, NEXT, PREVIOUS }

enum class AgendaDay { TODAY, TOMORROW, NEXT }

sealed interface Command {
    data class OpenApp(val name: String) : Command
    /** [query] null means "play something"; [app] null lets Android pick the player. */
    data class PlayMusic(val query: String?, val app: String? = null) : Command
    data class Control(val control: MediaControl) : Command
    data class Say(val text: String) : Command
    data class Agenda(val day: AgendaDay) : Command
    /** [start] is local time. The calendar app opens filled in; you save it there. */
    data class AddEvent(val title: String, val start: java.time.LocalDateTime, val minutes: Long) : Command
    data object CheckMail : Command
    data class Unsupported(val reason: String) : Command
    /** The local rules did not understand this; it goes to the language model. */
    data class Unknown(val text: String) : Command
}
