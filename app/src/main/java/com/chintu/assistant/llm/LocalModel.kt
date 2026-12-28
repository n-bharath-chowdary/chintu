package com.chintu.assistant.llm

import android.content.Context
import com.chintu.assistant.core.LlmException
import com.chintu.assistant.core.LlmProtocol
import com.chintu.assistant.core.Relay
import com.chintu.assistant.data.Settings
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
 * released after five quiet minutes. One request at a time.
 */
object LocalModel {
    private const val IDLE_SECONDS = 300L
    private val timer = Executors.newSingleThreadScheduledExecutor()
    private var engine: Engine? = null
    private var unload: ScheduledFuture<*>? = null

    /** Loads the model ahead of the first question, which is most of the wait. */
    fun warm(context: Context) {
        val app = context.applicationContext
        timer.execute {
            try {
                load(app)
            } catch (e: Exception) {
                // The question that follows loads it again and says what is wrong.
                Settings(app).log("The model couldn't be loaded ahead: ${e.message?.take(120)}")
            } catch (e: UnsatisfiedLinkError) {
                Settings(app).log("This phone can't run the on-phone model.")
            }
        }
    }

    @Synchronized
    private fun load(context: Context) {
        val store = ModelStore(context)
        if (store.state() != ModelState.Ready) return
        unload?.cancel(false)
        try {
            engine(context, store)
        } finally {
            unload = timer.schedule(::close, IDLE_SECONDS, TimeUnit.SECONDS)
        }
    }

    private fun engine(context: Context, store: ModelStore): Engine = engine ?: Engine(
        EngineConfig(modelPath = store.file!!.path, backend = Backend.CPU(), cacheDir = context.cacheDir.path),
    ).also {
        it.initialize()
        engine = it
    }

    @Synchronized
    fun complete(context: Context, system: String, user: String, maxTokens: Int, wanted: () -> Boolean = { true }): String {
        // It may have waited here for an earlier answer to be finished.
        if (!wanted()) throw LlmException(Relay.REPLACED)
        val store = ModelStore(context)
        // Asking for the state also starts the check of a download that finished while the app was closed.
        when (store.state()) {
            ModelState.Ready -> {}
            ModelState.Checking -> throw LlmException("The on-phone model is still being checked. Try again in a minute.")
            else -> throw LlmException("The on-phone model isn't downloaded yet. Open Chintu to download it.")
        }
        unload?.cancel(false)
        try {
            val running = engine(context, store)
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
