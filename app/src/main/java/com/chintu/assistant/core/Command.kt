package com.chintu.assistant.core

enum class MediaControl { PLAY, PAUSE, NEXT, PREVIOUS }

enum class AgendaDay { TODAY, TOMORROW, NEXT }

/** Chat that needs no model. */
enum class Talk { HELLO, HOW_ARE_YOU, FINE }

/** What is wanted from the screen. Only [READ] needs no model. */
enum class ScreenAsk { READ, DESCRIBE, SUMMARY, QUESTION }

sealed interface Command {
    data class OpenApp(val name: String) : Command
    /** [language] is the one it was said in; null when it was plain English. */
    data class SmallTalk(val kind: Talk, val language: Language?) : Command
    /** [query] null means "play something"; [app] null lets Android pick the player. */
    data class PlayMusic(val query: String?, val app: String? = null) : Command
    data class Control(val control: MediaControl) : Command
    /** [spoken] is [text] in the language's own writing, for the voice. */
    data class Say(val text: String, val spoken: String? = null) : Command
    /** "Hi Chintu" with nothing asked yet. */
    data object Greet : Command
    /** [who] null means the language Chintu uses with you. */
    data class SetLanguage(val who: String?, val language: Language) : Command
    data class MyName(val name: String) : Command
    data class Agenda(val day: AgendaDay) : Command
    /** [start] is local time. The calendar app opens filled in; you save it there. */
    data class AddEvent(val title: String, val start: java.time.LocalDateTime, val minutes: Long) : Command
    data object CheckMail : Command
    /** About what is on the screen right now. [said] is the request as spoken. */
    data class Screen(val ask: ScreenAsk, val said: String) : Command
    /** Open one person's chat. [sms] picks the messages app over WhatsApp. */
    data class OpenChat(val name: String, val sms: Boolean = false) : Command
    data class Remember(val fact: String) : Command
    data class Forget(val what: String) : Command
    data object Recall : Command
    /** "What do you know about mom". */
    data class About(val who: String) : Command
    data class PersonNote(val who: String, val text: String) : Command
    data class TakeNote(val text: String) : Command
    data class Call(val who: String) : Command
    /** Read the waiting chat message aloud; [all] reads the last few. */
    data class ReadMessage(val from: String? = null, val all: Boolean = false) : Command
    /** [text] null means ask what to say. [to] null means the message just read, or the newest. */
    data class ReplyMessage(val text: String? = null, val to: String? = null) : Command
    /** "This is my mom" without saying which contact. */
    data class ThisIs(val relation: String) : Command
    data class Unsupported(val reason: String) : Command
    /** The local rules did not understand this; it goes to the language model. */
    data class Unknown(val text: String) : Command
}
