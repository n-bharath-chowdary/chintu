package com.chintu.assistant

import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.Provider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiKeyTest {
    @Test fun pastedSpacesAndLineBreaksAreDropped() =
        assertEquals("gsk_abc123", LlmProtocol.cleanKey("  gsk_abc\n 12\u200B3 "))

    @Test fun aKeyFromTheWrongCompanyIsNamed() {
        assertNull(LlmProtocol.keyProblem(Provider.GROQ, "gsk_abc"))
        assertNull(LlmProtocol.keyProblem(Provider.GEMINI, "anything"))
        assertTrue(LlmProtocol.keyProblem(Provider.GROQ, "xai-abc")!!.contains("Grok"))
        assertTrue(LlmProtocol.keyProblem(Provider.GROQ, "sk-abc")!!.contains("gsk_"))
    }

    @Test fun refusalsSayWhyWithoutQuotingAKey() {
        assertTrue("blocked at project level" in LlmProtocol.errorMessage("Groq", 403, "blocked at project level"))
        assertTrue("sk-abc" !in LlmProtocol.errorMessage("Groq", 401, "Incorrect key sk-abc"))
    }
}
