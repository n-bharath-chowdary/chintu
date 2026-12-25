package com.jarvis.assistant

import com.jarvis.assistant.core.AppMatch
import com.jarvis.assistant.core.AppMatcher
import com.jarvis.assistant.core.Command
import com.jarvis.assistant.core.CommandParser
import com.jarvis.assistant.core.InstalledApp
import com.jarvis.assistant.core.LlmException
import com.jarvis.assistant.core.LlmProtocol
import com.jarvis.assistant.core.MediaControl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {
    private fun parse(s: String) = CommandParser.parse(s)

    @Test fun openApps() {
        assertEquals(Command.OpenApp("WhatsApp"), parse("Open WhatsApp"))
        assertEquals(Command.OpenApp("camera"), parse("hey Jarvis, please open the camera app."))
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
        assertEquals(Command.Control(MediaControl.NEXT), parse("Jarvis next song"))
        assertEquals(Command.Control(MediaControl.PLAY), parse("resume"))
        assertEquals(Command.Control(MediaControl.PREVIOUS), parse("previous track please"))
    }

    @Test fun callsAreRefused() {
        assertTrue(parse("call mom") is Command.Unsupported)
    }

    @Test fun everythingElseGoesToTheModel() {
        assertEquals(Command.Unknown("what's the capital of Peru"), parse("what's the capital of Peru?"))
        assertTrue(parse("open YouTube and search cricket") is Command.Unknown)
        assertTrue(parse("playlist ideas") is Command.Unknown)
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
}
