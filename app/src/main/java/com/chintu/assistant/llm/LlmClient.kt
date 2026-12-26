package com.chintu.assistant.llm

import android.content.Context
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.Provider
import com.chintu.assistant.data.SecretStore
import com.chintu.assistant.data.Settings
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Blocking call: never use it on the main thread. */
class LlmClient(private val context: Context) {
    /** Asks the chosen model and, if a hosted one fails, the next in [LlmProtocol.fallbackOrder]. */
    fun complete(system: String, user: String, maxTokens: Int): String {
        val settings = Settings(context)
        val secrets = SecretStore(context)
        val order = LlmProtocol.fallbackOrder(settings.provider, { secrets.has(it.name) }, ModelStore(context).isReady)
        // The first failure is the one to report: it is about the model you chose.
        var failure: LlmException? = null
        for ((index, provider) in order.withIndex()) {
            // With no key at all for the chosen one, say so instead of quietly using another.
            if (index > 0 && !secrets.has(order[0].name)) break
            try {
                val answer = ask(provider, system, user, maxTokens, hasBackup = index < order.lastIndex)
                failure?.let {
                    val used = if (provider == Provider.LOCAL) "the model on this phone" else provider.label
                    settings.log("${it.message} Used $used instead.")
                }
                return answer
            } catch (e: LlmException) {
                failure = failure ?: e
            }
        }
        throw failure!!
    }

    /** Who may receive text with the chosen hosted model: it, and the other one if you saved its key. */
    fun hostedNames(): String {
        val secrets = SecretStore(context)
        val order = LlmProtocol.fallbackOrder(Settings(context).provider, { secrets.has(it.name) }, false)
        return order[0].label + order.drop(1).joinToString("") { " (or ${it.label} when it can't answer)" }
    }

    /** One model, with no fallback. */
    fun ask(provider: Provider, system: String, user: String, maxTokens: Int, hasBackup: Boolean = false): String {
        val settings = Settings(context)
        if (provider == Provider.LOCAL) return LocalModel.complete(context, system, user, maxTokens)
        val key = try {
            SecretStore(context).get(provider.name)
        } catch (e: IllegalStateException) {
            throw LlmException(e.message!!, e)
        } ?: throw LlmException("No ${provider.label} API key. Add it in Chintu.")

        try {
            val connection = URL(provider.url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                // Don't keep you waiting on a silent provider when there is another to try.
                connection.connectTimeout = if (hasBackup) 6_000 else 15_000
                connection.readTimeout = if (hasBackup) 12_000 else 30_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Authorization", "Bearer $key")
                val body = LlmProtocol.requestBody(settings.model(provider), system, user, maxTokens)
                connection.outputStream.use { it.write(body.toByteArray()) }

                val status = connection.responseCode
                if (status != 200) {
                    val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw LlmException(explain(provider.label, status, detail))
                }
                return LlmProtocol.responseText(connection.inputStream.bufferedReader().use { it.readText() })
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            throw LlmException("Couldn't reach ${provider.label}. Check the internet connection.", e)
        }
    }

    private fun explain(name: String, status: Int, body: String): String {
        val hint = when (status) {
            401, 403 -> "$name rejected the API key."
            404 -> "$name doesn't know that model. Change the model name in Chintu."
            429 -> "$name free limit reached. Wait a minute and try again."
            else -> "$name returned error $status."
        }
        val detail = runCatching { JSONObject(body).getJSONObject("error").getString("message") }.getOrNull()
        return if (detail == null || status == 401 || status == 403) hint else "$hint (${detail.take(160)})"
    }
}
