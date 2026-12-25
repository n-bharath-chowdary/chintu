package com.chintu.assistant

import com.chintu.assistant.core.Command
import com.chintu.assistant.core.CommandParser
import com.chintu.assistant.core.PeopleMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PeopleMemoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val names = listOf("Lakshmi", "Ravi Kumar", "Teja Rao", "Teja Varma")

    @Test fun keepsNotesAndWhatWasSaid() {
        val memory = PeopleMemory(folder.root)
        memory.note("Lakshmi", "likes jasmine", "2026-01-01")
        memory.note("Lakshmi", "birthday in June", "2026-01-02")
        memory.note("lakshmi", "Likes jasmine", "2026-01-03")
        memory.said("Lakshmi", "them", "did you eat?\n## Said", "2026-01-03 10:00")
        val page = memory.read("LAKSHMI")!!
        assertEquals(listOf("2026-01-02 birthday in June", "2026-01-03 Likes jasmine"), page.notes)
        assertEquals(listOf("2026-01-03 10:00 them: did you eat? ## Said"), page.log)
        assertEquals(listOf("Lakshmi"), memory.names())
        memory.forget("Lakshmi")
        assertNull(memory.read("Lakshmi"))
    }

    @Test fun knowsWhoASentenceIsAbout() {
        val aliases = mapOf("mom" to "Lakshmi")
        assertEquals("Lakshmi", PeopleMemory.mentioned("my amma likes jasmine", names, aliases))
        assertEquals("Ravi Kumar", PeopleMemory.mentioned("Ravi owes me 500", names, aliases))
        assertEquals("Teja Varma", PeopleMemory.mentioned("call Teja Varma on Monday", names, aliases))
        assertNull(PeopleMemory.mentioned("Teja is away", names, aliases))
        assertEquals("Boss", PeopleMemory.mentioned("my boss wants the report", names, aliases))
        assertNull(PeopleMemory.mentioned("call the doctor tomorrow", names, aliases))
        assertEquals("Lakshmi", PeopleMemory.who("mom", names, aliases))
        assertNull(PeopleMemory.who("black holes", names, aliases))
    }

    @Test fun linksOtherPeopleForObsidian() {
        val page = PeopleMemory.Page("Lakshmi", listOf("2026-01-01 Ravi Kumar is her brother"))
        assertEquals(true, "[[Ravi Kumar]] is her brother" in page.markdown(names))
    }

    @Test fun understandsTheWords() {
        assertEquals(Command.PersonNote("mom", "she likes jasmine"), CommandParser.parse("note about mom: she likes jasmine"))
        assertEquals(Command.PersonNote("Ravi", "he is away"), CommandParser.parse("remember about Ravi that he is away"))
        assertEquals(Command.About("mom"), CommandParser.parse("what do you know about mom"))
        assertEquals(Command.ReadMessage(from = "mom"), CommandParser.parse("read mom's chat"))
        assertEquals(Command.Recall, CommandParser.parse("what do you remember"))
        assertEquals(Command.TakeNote("buy milk"), CommandParser.parse("take a note buy milk"))
    }
}
