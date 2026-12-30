package com.chintu.assistant

import com.chintu.assistant.core.AppMatch
import com.chintu.assistant.core.AppMatcher
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.InstalledApp
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.SettingsPage
import com.chintu.assistant.core.Ringer
import com.chintu.assistant.core.PhoneCommand
import com.chintu.assistant.core.Move
import com.chintu.assistant.core.Level
import com.chintu.assistant.core.Gadget
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.MediaControl
import com.chintu.assistant.core.Fact
import com.chintu.assistant.core.People
import com.chintu.assistant.core.PersonMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {
    private fun parse(s: String) = CommandParser.parse(s)

    @Test fun openApps() {
        assertEquals(Command.OpenApp("WhatsApp"), parse("Open WhatsApp"))
        assertEquals(Command.OpenApp("camera"), parse("hey Chintu, please open the camera app."))
        assertEquals(Command.OpenApp("YouTube"), parse("can you launch YouTube for me"))
    }

    @Test fun playMusic() {
        assertEquals(Command.PlayMusic(null), parse("play music"))
        assertEquals(Command.PlayMusic(null), parse("Play"))
        assertEquals(Command.PlayMusic("Arijit Singh"), parse("play Arijit Singh"))
        assertEquals(Command.PlayMusic("Kesariya", "spotify"), parse("play Kesariya on Spotify"))
        assertEquals(Command.PlayMusic("lofi", "youtube music"), parse("play lofi in YT Music"))
        assertEquals(Command.PlayMusic(null, "spotify"), parse("play some music on spotify"))
        // "on" inside a title is not an app name.
        assertEquals(Command.PlayMusic("Lean On Me"), parse("play Lean On Me"))
    }

    @Test fun mediaControls() {
        assertEquals(Command.Control(MediaControl.PAUSE), parse("pause"))
        assertEquals(Command.Control(MediaControl.NEXT), parse("Chintu next song"))
        assertEquals(Command.Control(MediaControl.PLAY), parse("resume"))
        assertEquals(Command.Control(MediaControl.PREVIOUS), parse("previous track please"))
    }

    @Test fun callingAndSayingWhoSomeoneIs() {
        assertEquals(Command.Call("mom"), parse("hey Chintu, call mom"))
        assertEquals(Command.Call("Ravi"), parse("give Ravi a call"))
        assertEquals(Command.ThisIs("mom"), parse("this is my mom's number"))
        assertEquals(Command.Remember("Lakshmi is my mom"), parse("Lakshmi is my mom"))
        assertEquals(Command.Remember("Ravi is my brother"), parse("save Ravi as my brother"))
        assertEquals(Command.ThisIs("mom"), parse("that is my mom"))
        assertEquals(Command.OpenChat("mom"), parse("call mom on WhatsApp"))
        for (talk in listOf("who is my boss", "my mom is calling", "my boss is very angry with me today")) {
            assertEquals(Command.Unknown(talk), parse(talk))
        }
        assertEquals(Command.TakeNote("buy milk"), parse("take a note buy milk"))
    }

    @Test fun everythingElseGoesToTheModel() {
        assertEquals(Command.Unknown("what's the capital of Peru"), parse("what's the capital of Peru?"))
        assertTrue(parse("open YouTube and play cricket") is Command.Unknown)
        assertTrue(parse("playlist ideas") is Command.Unknown)
    }

    @Test fun `the model can only ask for listed phone actions`() {
        val now = java.time.LocalDateTime.of(2026, 12, 30, 21, 10)
        fun read(json: String) = LlmProtocol.parseCommand(json, now)
        assertEquals(PhoneCommand.SetAlarm(now.plusHours(9)), read("""{"action":"alarm","time":"2026-12-31T06:10"}"""))
        assertEquals(PhoneCommand.SetTimer(90), read("""{"action":"timer","minutes":1.5}"""))
        assertEquals(PhoneCommand.Remind("Pay rent", null), read("""{"action":"remind","text":"Pay rent"}"""))
        assertEquals(PhoneCommand.Switch(Gadget.WIFI, false), read("""{"action":"switch","what":"wifi","to":"off"}"""))
        assertEquals(PhoneCommand.Volume(Level(Move.SET, 30)), read("""{"action":"volume","to":"30"}"""))
        assertEquals(PhoneCommand.Volume(Level(Move.SET, 30)), read("""{"action":"volume","to":30}"""))
        assertEquals(PhoneCommand.Ring(Ringer.VIBRATE), read("""{"action":"ringer","mode":"vibrate"}"""))
        assertEquals(PhoneCommand.OpenSettings(SettingsPage.BATTERY), read("""{"action":"settings","page":"battery"}"""))
        for (bad in listOf(
            """{"action":"alarm","time":"2026-12-30T06:00"}""", """{"action":"alarm","time":"six"}""", """{"action":"timer","minutes":0}""", """{"action":"timer","minutes":99999}""",
            """{"action":"switch","what":"airplane","to":"on"}""", """{"action":"switch","what":"wifi"}""", """{"action":"switch","what":"root","to":"on"}""",
            """{"action":"volume","to":"900"}""", """{"action":"settings","page":"developer options"}""", """{"action":"delete_reminders"}""", """{"action":"uninstall","app":"x"}""",
            """{"action":"search","query":"x"}""", """{"action":"call","who":"x"}""",
        )) assertThrows(bad, LlmException::class.java) { read(bad) }
    }

    @Test fun modelAnswersBecomeCommands() {
        assertEquals(Command.OpenApp("Maps"), LlmProtocol.parseCommand("```json\n{\"action\":\"open_app\",\"app\":\"Maps\"}\n```"))
        assertEquals(Command.PlayMusic(null, null), LlmProtocol.parseCommand("{\"action\":\"play_music\",\"query\":\"\",\"app\":\"\"}"))
        assertEquals(Command.Control(MediaControl.NEXT), LlmProtocol.parseCommand("{\"action\":\"media\",\"control\":\"next\"}"))
        assertEquals(Command.Say("Lima."), LlmProtocol.parseCommand("{\"action\":\"say\",\"text\":\"Lima.\"}"))
        for (bad in listOf("no json", "{\"action\":\"delete_all\"}", "{\"action\":\"open_app\"}", "{broken}")) {
            assertThrows(bad, LlmException::class.java) { LlmProtocol.parseCommand(bad) }
        }
    }

    @Test fun appMatchingNeverGuesses() {
        val apps = listOf(
            InstalledApp("YouTube", "yt"), InstalledApp("YouTube Music", "ytm"),
            InstalledApp("WhatsApp", "wa"), InstalledApp("Google Maps", "maps"),
            InstalledApp("Phone", "p"), InstalledApp("Phone Master", "pm"),
        )
        assertEquals(AppMatch.Found(apps[0]), AppMatcher.match("youtube", apps))
        assertEquals(AppMatch.Found(apps[2]), AppMatcher.match("whats app", apps))
        assertEquals(AppMatch.Found(apps[3]), AppMatcher.match("maps", apps))
        assertEquals(AppMatch.Ambiguous(listOf("YouTube", "YouTube Music")), AppMatcher.match("you", apps))
        assertEquals(AppMatch.None, AppMatcher.match("telegram", apps))
        assertEquals(AppMatch.None, AppMatcher.match("!!", apps))
    }

    @Test fun findsPeopleStrictly() {
        val names = listOf("Amma ❤️", "Momin", "Ravi Kumar", "Ravi Teja")
        assertEquals(PersonMatch.Found("Amma ❤️"), People.match("amma", names))
        assertEquals(PersonMatch.None, People.match("mom", names))
        assertEquals(PersonMatch.Several(listOf("Ravi Kumar", "Ravi Teja")), People.match("Ravi", names))
        assertEquals(PersonMatch.Found("Ravi Teja"), People.match("ravi teja", names))
        assertEquals("mom", People.key("my Mummy"))
        assertEquals("Lakshmi", People.answer("it's Lakshmi."))
        assertEquals(Fact.Alias("mom", "Lakshmi"), Fact.read("my mom is Lakshmi"))
    }

    @Test fun opensOneChat() {
        val ravi = Command.OpenChat("Ravi")
        assertEquals(ravi, CommandParser.parse("open WhatsApp and Ravi charts in it"))
        assertEquals(ravi, CommandParser.parse("Hey Chintu, open Ravi's chat on WhatsApp"))
        assertEquals(ravi, CommandParser.parse("open chat with Ravi"))
        assertEquals(Command.OpenChat("Ravi", sms = true), CommandParser.parse("open messages and Ravi's chat"))
        assertEquals(Command.OpenApp("WhatsApp"), CommandParser.parse("open WhatsApp"))
    }

    @Test fun remembersWhatYouSay() {
        assertEquals(Command.Remember("llama is my music app"), CommandParser.parse("okay, remember that llama is my music app"))
        assertEquals(Fact.MusicApp("llama"), Fact.read("llama is my music app and you have to use it"))
        assertEquals(Fact.MusicApp("Spotify"), Fact.read("my music app is Spotify"))
        assertEquals(Fact.Alias("mom", "Lakshmi"), Fact.read("Lakshmi is my mom"))
        assertEquals(Fact.Note("the gate code changes monthly"), Fact.read("the gate code changes monthly."))
    }

    @Test fun forgivesOneWrongLetterInAnAppName() {
        val apps = listOf(InstalledApp("Llama", "a"), InstalledApp("Maps", "b"))
        assertEquals(AppMatch.Found(apps[0]), AppMatcher.match("lama", apps))
    }

    @Test
    fun justCallingChintuGetsAGreeting() {
        for (said in listOf("Hi", "hello there", "Hey Chintu", "hi Chintu!", "Hey Chintu, wake up", "wake up")) {
            assertEquals(said, Command.Greet, CommandParser.parse(said))
        }
        assertEquals(Command.OpenApp("maps"), CommandParser.parse("Hey Chintu open maps"))
    }
}
