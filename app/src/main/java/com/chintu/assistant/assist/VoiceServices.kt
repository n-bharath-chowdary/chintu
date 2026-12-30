package com.chintu.assistant.assist

import android.app.assist.AssistStructure
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import com.chintu.assistant.data.Settings

/**
 * Android's digital assistant role. It is what hands Chintu the text on screen, with no accessibility access:
 * the system sends it only when the assistant is called up. Android 12 and newer (see bools.xml).
 */
class ChintuVoiceService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        running = this
        // Chintu only reads text, so never ask for a picture of the screen.
        setDisabledShowContext(VoiceInteractionSession.SHOW_WITH_SCREENSHOT)
    }

    override fun onShutdown() {
        running = null
        super.onShutdown()
    }

    companion object {
        const val QUESTION = "question"
        private var running: ChintuVoiceService? = null

        val isReady: Boolean get() = running != null

        private const val FLIP = "flip"
        private const val ON = "on"
        private var asked: String? = null

        /** True once for a question this service itself passed on; other apps can open the panel too. */
        fun wasAsked(question: String) = (asked == question).also { asked = null }

        /**
         * Airplane mode and battery saver: the two switches Android lets the digital assistant flip by voice, through
         * the phone's own Settings app. False when that isn't possible here; true only means it was asked for.
         */
        fun flip(action: String, extra: String, on: Boolean): Boolean {
            val service = running ?: return false
            service.showSession(Bundle().apply { putString(FLIP, action); putString(EXTRA, extra); putBoolean(ON, on) }, 0)
            return true
        }

        private const val EXTRA = "extra"

        /** The Settings action a session was opened for, or null when it was opened for something else. */
        internal fun flipOf(args: Bundle?): Intent? =
            args?.getString(FLIP)?.let { Intent(it).putExtra(args.getString(EXTRA), args.getBoolean(ON)) }

        internal fun pass(question: String?) {
            asked = question
        }

        /** Looks at the app in front and then answers [question]. */
        fun look(question: String) {
            running?.showSession(
                Bundle().apply { putString(QUESTION, question) },
                VoiceInteractionSession.SHOW_WITH_ASSIST,
            )
        }
    }
}

class ChintuSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = ChintuSession(this)
}

/** Has no window of its own: it takes what Android hands over and opens the usual panel. */
private class ChintuSession(service: VoiceInteractionSessionService) : VoiceInteractionSession(service) {
    private val handler = Handler(Looper.getMainLooper())
    private val giveUp = Runnable { open() }
    private val close = Runnable { hide() }
    private var structure: AssistStructure? = null
    private var question: String? = null
    private var waiting = false

    override fun onCreate() {
        super.onCreate()
        setUiEnabled(false)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        ChintuVoiceService.flipOf(args)?.let {
            waiting = false
            handler.postDelayed(close, WAIT_MS)
            try {
                startVoiceActivity(it)
            } catch (e: RuntimeException) {
                // This phone's Settings has no such door; whoever asked sees that nothing changed.
                Settings(context).log("This phone doesn't let the assistant do that: ${e.message?.take(120)}")
                hide()
            }
            return
        }
        structure = null
        question = args?.getString(ChintuVoiceService.QUESTION)
        waiting = true
        // Without the flag, "Use text from screen" is switched off and nothing is coming.
        if (showFlags and SHOW_WITH_ASSIST == 0) open(switchedOff = true)
        else handler.postDelayed(giveUp, WAIT_MS)
    }

    override fun onRequestCompleteVoice(request: CompleteVoiceRequest) = request.sendCompleteResult(null)

    override fun onTaskFinished(intent: Intent, taskId: Int) {
        handler.removeCallbacks(close)
        hide()
    }

    override fun onHandleAssist(state: AssistState) {
        if (!waiting) return
        val received = state.assistStructure
        // With a split screen there is one per app; keep the one you are using.
        if (received != null && (state.isFocused || structure == null)) structure = received
        if (state.index >= state.count - 1) open()
    }

    private fun open(switchedOff: Boolean = false) {
        if (!waiting) return
        waiting = false
        handler.removeCallbacks(giveUp)
        ScreenReading.hold(structure)
        structure = null
        val said = question
        ChintuVoiceService.pass(said)
        val panel = Intent(context, AssistActivity::class.java)
            .setAction(if (said == null) AssistActivity.ACTION_LISTEN else AssistActivity.ACTION_SCREEN)
            .putExtra(AssistActivity.EXTRA_FROM_ASSISTANT, true)
            .putExtra(AssistActivity.EXTRA_SWITCHED_OFF, switchedOff)
            .putExtra(ChintuVoiceService.QUESTION, said)
        try {
            startAssistantActivity(panel)
        } catch (e: RuntimeException) {
            Settings(context).log("The assistant panel couldn't open: ${e.message?.take(120)}")
        }
        hide()
    }

    override fun onDestroy() {
        handler.removeCallbacks(giveUp)
        handler.removeCallbacks(close)
        super.onDestroy()
    }

    private companion object {
        const val WAIT_MS = 2000L
    }
}

/**
 * Android will not accept an assistant without a speech recogniser of its own. Chintu has none and keeps using the
 * phone's; this one is not offered to any app.
 */
class NoRecognitionService : RecognitionService() {
    override fun onStartListening(intent: Intent?, listener: Callback?) {
        listener?.error(SpeechRecognizer.ERROR_CLIENT)
    }

    override fun onCancel(listener: Callback?) {}

    override fun onStopListening(listener: Callback?) {}
}
