package com.chintu.assistant.core

import java.io.File
import java.security.MessageDigest

/**
 * The one on-phone model: Google's Gemma 4 E2B (Apache 2.0), as published for LiteRT-LM. The revision, size and
 * checksum are pinned, so a changed or half-downloaded file is refused instead of run.
 */
object LocalModelSpec {
    const val NAME = "Gemma 4 E2B"
    const val FILE = "gemma-4-E2B-it.litertlm"
    const val BYTES = 2_481_831_936L
    const val SHA256 = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415"
    const val URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/" +
        "c6a1202a829ddd234650c1adaebfa7215c935c8b/$FILE"

    /** Below this much RAM the model may not fit. Phones sold as 6 GB report about 5.5. */
    const val RECOMMENDED_RAM_BYTES = 5_200_000_000L

    fun matches(file: File, bytes: Long = BYTES, sha256: String = SHA256): Boolean {
        if (file.length() != bytes) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) } == sha256
    }
}
