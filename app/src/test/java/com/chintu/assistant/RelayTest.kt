package com.chintu.assistant

import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.Relay
import com.chintu.assistant.core.Timing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class RelayTest {
    private val names = listOf("First", "Second", "Phone")
    private val relay = Relay(patienceMs = 200, giveUpMs = 500)

    @Test fun aQuickAnswerAsksNobodyElse() {
        val asked = AtomicInteger()
        val answer = relay.run(names, { it == 2 }) { asked.incrementAndGet(); "hi" }
        assertEquals(0, answer.index)
        assertTrue(answer.why.isEmpty())
        Thread.sleep(300)
        assertEquals(1, asked.get())
    }

    @Test fun aFailureHandsOverAtOnce() {
        val relay = Relay(patienceMs = 60_000, giveUpMs = 60_000)
        val answer = relay.run(names, { it == 2 }) { if (it == 0) throw LlmException("limit reached") else "ok" }
        assertEquals(1, answer.index)
        assertEquals(listOf("limit reached"), answer.why)
    }

    @Test fun aSilentOneCostsOnlyThePatience() {
        val start = System.nanoTime()
        val answer = relay.run(names, { it == 2 }) { if (it < 2) Thread.sleep(5_000); "from $it" }
        assertEquals("from 2", answer.text)
        assertTrue((System.nanoTime() - start) / 1_000_000 < 2_000)
        assertEquals(2, answer.why.size)
    }

    @Test fun aSlowFirstOneMayStillWin() {
        val answer = relay.run(names.take(2), { false }) { Thread.sleep(if (it == 0) 300 else 5_000); "from $it" }
        assertEquals(0, answer.index)
    }

    @Test fun theChosenModelsFailureIsReported() {
        val e = assertThrows(LlmException::class.java) { relay.run(names, { it == 2 }) { throw LlmException("no $it") } }
        assertEquals("no 0", e.message)
        val silent = assertThrows(LlmException::class.java) {
            relay.run(names.take(1), { false }) { Thread.sleep(5_000); "late" }
        }
        assertTrue(silent.message!!.startsWith("First didn't answer"))
    }

    @Test fun thePhoneMayTakeItsTime() {
        assertEquals("slow", relay.run(listOf("Phone"), { true }) { Thread.sleep(800); "slow" }.text)
    }

    @Test fun nobodyFurtherIsAskedOnceReplaced() {
        val asked = AtomicInteger()
        assertThrows(LlmException::class.java) {
            relay.run(names, { it == 2 }, { asked.get() == 0 }) { asked.incrementAndGet(); throw LlmException("no") }
        }
        assertEquals(1, asked.get())
    }

    @Test fun aDelayIsPutDownToWhoeverCausedIt() {
        assertNull(Timing(0, 1_000, 2_000).late("WhatsApp"))
        assertTrue(Timing(0, 1_000, 61_000).late("WhatsApp")!!.startsWith("The phone gave Chintu this message 60 s late"))
        assertTrue(Timing(0, 61_000, 61_500).late("WhatsApp")!!.startsWith("WhatsApp itself showed it 61 s"))
    }
}
