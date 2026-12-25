package com.chintu.assistant.llm

import android.content.Context
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Runs the model on the phone. It holds over a gigabyte of memory while loaded, so it is loaded on first use and
 * released after a minute of quiet. One request at a time.
 */
object LocalModel {
    private const val IDLE_SECONDS = 60L
    private val timer = Executors.newSingleThreadScheduledExecutor()
    private var engine: Engine? = null
    private var unload: ScheduledFuture<*>? = null

    @Synchronized
    fun complete(context: Context, system: String, user: String, maxTokens: Int): String {
        val store = ModelStore(context)
        // Asking for the state also starts the check of a download that finished while the app was closed.
        when (store.state()) {
            ModelState.Ready -> {}
            ModelState.Checking -> throw LlmException("The on-phone model is still being checked. Try again in a minute.")
            else -> throw LlmException("The on-phone model isn't downloaded yet. Open Chintu to download it.")
        }
        unload?.cancel(false)
        try {
            val running = engine ?: Engine(
                EngineConfig(modelPath = store.file!!.path, backend = Backend.CPU(), cacheDir = context.cacheDir.path),
            ).also {
                it.initialize()
                engine = it
            }
            val config = ConversationConfig(
                systemInstruction = Contents.of(LlmProtocol.forLocalModel(system)),
                samplerConfig = SamplerConfig(topK = 20, topP = 0.9, temperature = 0.3),
                maxOutputToken = maxTokens,
                thinkingConfig = ThinkingConfig(enableThinking = false),
            )
            val answer = running.createConversation(config).use {
                it.sendMessage(LlmProtocol.forLocalModel(user)).toString().trim()
            }
            if (answer.isEmpty()) throw LlmException("The model returned an empty answer. Try again.")
            return answer
        } catch (e: LlmException) {
            throw e
        } catch (e: Exception) {
            close()
            throw LlmException("The on-phone model failed (${e.message?.take(120)}). Close other apps and retry.", e)
        } catch (e: UnsatisfiedLinkError) {
            throw LlmException("This phone can't run the on-phone model. Choose a hosted model in Setup.", e)
        } finally {
            unload = timer.schedule(::close, IDLE_SECONDS, TimeUnit.SECONDS)
        }
    }

    @Synchronized
    fun close() {
        engine?.close()
        engine = null
    }
}
