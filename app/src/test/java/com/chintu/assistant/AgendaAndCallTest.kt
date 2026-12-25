package com.chintu.assistant

import com.chintu.assistant.core.AgendaDay
import com.chintu.assistant.core.AgendaText
import com.chintu.assistant.core.CalendarEvent
import com.chintu.assistant.core.CallAction
import com.chintu.assistant.core.CallPolicy
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class AgendaAndCallTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun utc(s: String) = LocalDateTime.parse(s).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun event(title: String, from: String, to: String) = CalendarEvent(title, at(from), at(to), false)

    private val events = listOf(
        event("Standup", "2026-12-25T09:00", "2026-12-25T09:30"),
        event("Review", "2026-12-25T16:00", "2026-12-25T17:00"),
        CalendarEvent("Holiday", utc("2026-12-26T00:00"), utc("2026-12-27T00:00"), true),
    )
    private val now = at("2026-12-25T12:00")

    @Test fun agendaForTodaySkipsFinishedMeetings() =
        assertEquals("Today: Review at 4:00 PM.", AgendaText.describe(AgendaDay.TODAY, events, now, zone))

    @Test fun allDayEventsStayOnTheirOwnDay() =
        assertEquals("Tomorrow: Holiday, all day.", AgendaText.describe(AgendaDay.TOMORROW, events, now, zone))

    @Test fun nextMeeting() {
        assertEquals("Next: Review, today at 4:00 PM.", AgendaText.describe(AgendaDay.NEXT, events, now, zone))
        assertEquals("No meeting in the next 7 days.", AgendaText.describe(AgendaDay.NEXT, emptyList(), now, zone))
    }

    @Test fun calendarAndMailCommands() {
        for (s in listOf("what's on my calendar", "my meetings today", "Chintu, show my schedule", "what's on today")) {
            assertEquals(s, Command.Agenda(AgendaDay.TODAY), CommandParser.parse(s))
        }
        assertEquals(Command.Agenda(AgendaDay.TOMORROW), CommandParser.parse("meetings tomorrow"))
        assertEquals(Command.Agenda(AgendaDay.NEXT), CommandParser.parse("when is my next meeting?"))
        for (s in listOf("check my mail", "read my new emails", "inbox")) {
            assertEquals(s, Command.CheckMail, CommandParser.parse(s))
        }
        assertTrue(CommandParser.parse("what's on") is Command.Unknown)
        assertTrue(CommandParser.parse("email Ravi about lunch") is Command.Unknown)
    }

    @Test fun modelCanAskForAMeeting() {
        assertEquals(
            Command.AddEvent("Lunch", LocalDateTime.parse("2026-12-26T13:00"), 45),
            LlmProtocol.parseCommand("{\"action\":\"add_event\",\"title\":\"Lunch\",\"start\":\"2026-12-26T13:00\",\"minutes\":45}"),
        )
        assertThrows(LlmException::class.java) {
            LlmProtocol.parseCommand("{\"action\":\"add_event\",\"title\":\"Lunch\",\"start\":\"tomorrow\"}")
        }
    }

    @Test fun outputIsHardLimitedAndCutAnswersAreRefused() {
        assertTrue(LlmProtocol.requestBody("openai/gpt-oss-20b", "s", "u", 400).contains("\"max_tokens\":400"))
        assertTrue(LlmProtocol.requestBody("openai/gpt-oss-20b", "s", "u", 400).contains("\"reasoning_effort\":\"low\""))
        assertFalse(LlmProtocol.requestBody("gemini-3.5-flash-lite", "s", "u", 400).contains("reasoning_effort"))
        assertThrows(LlmException::class.java) {
            LlmProtocol.responseText("{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"I will\"}}]}")
        }
    }

    @Test fun callRules() {
        val blocked = setOf("+91 98765 43210")
        assertEquals(CallAction.REJECT, CallPolicy.decide("9876543210", true, blocked, false))
        assertEquals(CallAction.RING, CallPolicy.decide("9876500000", false, blocked, false))
        assertEquals(CallAction.SILENCE, CallPolicy.decide("9876500000", false, blocked, true))
        assertEquals(CallAction.SILENCE, CallPolicy.decide(null, false, blocked, true))
        assertEquals(CallAction.RING, CallPolicy.decide("9876500000", true, blocked, true))
    }

    @Test fun automaticTextsAreOptInAndLimited() {
        val optedIn = setOf("9876543210")
        assertTrue(CallPolicy.autoText("+919876543210", optedIn, 0, 10_000_000))
        assertFalse(CallPolicy.autoText("+919876543210", optedIn, 9_000_000, 10_000_000))
        assertFalse(CallPolicy.autoText("9876500000", optedIn, 0, 10_000_000))
        assertFalse(CallPolicy.autoText("56767", setOf("56767"), 0, 10_000_000))
    }
}
