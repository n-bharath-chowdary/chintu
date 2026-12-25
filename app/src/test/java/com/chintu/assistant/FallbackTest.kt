package com.chintu.assistant

import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.Provider
import org.junit.Assert.assertEquals
import org.junit.Test

class FallbackTest {
    private fun order(chosen: Provider, keys: Set<Provider>, phone: Boolean) =
        LlmProtocol.fallbackOrder(chosen, { it in keys }, phone)

    private val both = setOf(Provider.GROQ, Provider.GEMINI)

    @Test fun groqThenGeminiThenPhone() =
        assertEquals(listOf(Provider.GROQ, Provider.GEMINI, Provider.LOCAL), order(Provider.GROQ, both, true))

    @Test fun geminiFallsBackToGroq() =
        assertEquals(listOf(Provider.GEMINI, Provider.GROQ, Provider.LOCAL), order(Provider.GEMINI, both, true))

    @Test fun onlyWhatIsSetUp() =
        assertEquals(listOf(Provider.GROQ), order(Provider.GROQ, setOf(Provider.GROQ), false))

    @Test fun thePhoneNeverHandsOverToAHostedModel() =
        assertEquals(listOf(Provider.LOCAL), order(Provider.LOCAL, both, true))
}
