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
    fun complete(system: String, user: String, maxTokens: Int): String {
        val settings = Settings(context)
        val provider = settings.provider
        // Never falls back to a hosted model: that would send text off the phone without being asked.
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
}
