package com.chintu.assistant

import com.chintu.assistant.core.LocalModelSpec
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LocalModelSpecTest {
    private val abc = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    private fun file(text: String) = File.createTempFile("model", null).apply {
        deleteOnExit()
        writeText(text)
    }

    @Test
    fun acceptsOnlyTheExactFile() {
        assertTrue(LocalModelSpec.matches(file("abc"), 3, abc))
        assertFalse("truncated", LocalModelSpec.matches(file("ab"), 3, abc))
        assertFalse("same size, different bytes", LocalModelSpec.matches(file("abd"), 3, abc))
    }
}
