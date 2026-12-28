package com.chintu.assistant.llm

import android.content.Context
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.Provider
import com.chintu.assistant.core.Relay
import com.chintu.assistant.data.SecretStore
import com.chintu.assistant.data.Settings
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Blocking call: never use it on the main thread. */
class LlmClient(private val context: Context) {
    /** An answer and which model gave it. */
    data class Answer(val text: String, val by: Provider, val tookMs: Long, val why: List<String>)

    /** Asks the chosen model and, if a hosted one fails or is slow, the next in [LlmProtocol.fallbackOrder]. */
    fun complete(system: String, user: String, maxTokens: Int): String {
        val answer = answer(system, user, maxTokens, PATIENCE_MS)
        if (answer.why.isNotEmpty()) Settings(context).log("${answer.why.joinToString(" ")} Used ${called(answer.by)} instead.")
        return answer.text
    }

    fun called(provider: Provider) = if (provider == Provider.LOCAL) "the model on this phone" else provider.label

    /** As [complete], waiting [patienceMs] on a slow model before the next is asked too. */
    fun answer(system: String, user: String, maxTokens: Int, patienceMs: Long, wanted: () -> Boolean = { true }): Answer {
        val secrets = SecretStore(context)
        val chosen = Settings(context).provider
        val order = LlmProtocol.fallbackOrder(chosen, { secrets.has(it.name) }, ModelStore(context).isReady)
            // With no key at all for the chosen one, say so instead of quietly using another.
            .let { if (chosen == Provider.LOCAL || secrets.has(chosen.name)) it else it.take(1) }
        val answer = Relay(patienceMs, GIVE_UP_MS).run(order.map { it.label }, { order[it] == Provider.LOCAL }, wanted) {
            ask(order[it], system, user, maxTokens, wanted)
        }
        return Answer(answer.text, order[answer.index], answer.tookMs, answer.why)
    }

    /** Who may receive text with the chosen hosted model: it, and the other one if you saved its key. */
    fun hostedNames(): String {
        val secrets = SecretStore(context)
        val order = LlmProtocol.fallbackOrder(Settings(context).provider, { secrets.has(it.name) }, false)
        return order[0].label + order.drop(1).joinToString("") { " (or ${it.label} when it can't answer or is slow)" }
    }

    /** One model, with no fallback. */
    fun ask(provider: Provider, system: String, user: String, maxTokens: Int, wanted: () -> Boolean = { true }): String {
        val settings = Settings(context)
        if (provider == Provider.LOCAL) return LocalModel.complete(context, system, user, maxTokens, wanted)
        val key = try {
            SecretStore(context).get(provider.name)
        } catch (e: IllegalStateException) {
            throw LlmException(e.message!!, e)
        } ?: throw LlmException("No ${provider.label} API key. Add it in Chintu.")

        try {
            val connection = URL(provider.url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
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

    companion object {
        /** For a reply on an alert, which is only useful within seconds. */
        const val REPLY_PATIENCE_MS = 4_000L
        private const val PATIENCE_MS = 8_000L
        private const val GIVE_UP_MS = 30_000L
    }
}
