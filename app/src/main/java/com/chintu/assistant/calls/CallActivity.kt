package com.chintu.assistant.calls

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.view.View
import android.widget.Chronometer
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.chintu.assistant.R
import com.chintu.assistant.assist.Speaker
import com.chintu.assistant.data.Settings
import com.chintu.assistant.ui.padForSystemBars
import com.google.android.material.button.MaterialButton

/** Chintu's own call screen, shown when Chintu is the phone app. */
class CallActivity : AppCompatActivity() {
    private var keypadOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_call)
        padForSystemBars(R.id.root)

        click(R.id.answer_chintu) { answerWithChintu() }
        click(R.id.answer) { Calls.current()?.answer(VideoProfile.STATE_AUDIO_ONLY) }
        click(R.id.decline) { end() }
        click(R.id.decline_text) { declineWithText() }
        click(R.id.hang_up) { end() }
        click(R.id.mute) { Calls.service?.let { it.setMuted(!(it.callAudioState?.isMuted ?: false)) } }
        click(R.id.speaker) { toggleSpeaker() }
        click(R.id.record) { if (CallRecorder.recording) CallRecorder.stop(this) else record(); show() }
        click(R.id.hold) {
            val call = Calls.current() ?: return@click
            if (call.state == Call.STATE_HOLDING) call.unhold() else call.hold()
        }
        click(R.id.keypad_toggle) {
            keypadOpen = !keypadOpen
            show()
        }
        buildKeypad()
        if (savedInstanceState == null) act(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        act(intent)
    }

    override fun onStart() {
        super.onStart()
        Calls.watcher = { show() }
        show()
    }

    override fun onStop() {
        Calls.watcher = null
        super.onStop()
    }

    /** The buttons on the notification arrive here. */
    private fun act(intent: Intent) {
        when (intent.action) {
            ANSWER_CHINTU -> answerWithChintu()
            DECLINE -> end()
        }
        intent.action = null
    }

    /** Picks up on speaker and records. You still do the talking. */
    private fun answerWithChintu() {
        val call = Calls.current() ?: return
        if (call.state != Call.STATE_RINGING) return
        call.answer(VideoProfile.STATE_AUDIO_ONLY)
        @Suppress("DEPRECATION")
        Calls.service?.setAudioRoute(CallAudioState.ROUTE_SPEAKER)
        record()
        val settings = Settings(this)
        if (settings.greetCaller) {
            val app = applicationContext
            // Give the call a moment to connect before speaking.
            Handler(Looper.getMainLooper()).postDelayed({
                if (Calls.current()?.state == Call.STATE_ACTIVE) Speaker.speak(app, settings.greeting, loud = true)
            }, 1500)
        }
    }

    private fun record() {
        val call = Calls.current() ?: return
        val problem = CallRecorder.start(this, Calls.who(this, call))
        findViewById<TextView>(R.id.note).text = problem ?: "Recording. Tell the other person."
    }

    private fun toggleSpeaker() {
        val service = Calls.service ?: return
        val on = service.callAudioState?.route == CallAudioState.ROUTE_SPEAKER
        @Suppress("DEPRECATION")
        service.setAudioRoute(if (on) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
    }

    private fun end() {
        val call = Calls.current() ?: return
        if (call.state == Call.STATE_RINGING) call.reject(false, null) else call.disconnect()
    }

    private fun declineWithText() {
        val call = Calls.current() ?: return
        val number = Calls.number(call)
        call.reject(false, null)
        if (number != null) CallActions.sendText(this, number, Settings(this).rejectText)
    }

    private fun show() {
        val call = Calls.current() ?: return finishAndRemoveTask()
        val state = call.state
        val ringing = state == Call.STATE_RINGING
        val choosing = state == Call.STATE_SELECT_PHONE_ACCOUNT
        val talking = state == Call.STATE_ACTIVE || state == Call.STATE_HOLDING
        findViewById<TextView>(R.id.who).text = Calls.who(this, call)
        findViewById<TextView>(R.id.state).text = when (state) {
            Call.STATE_RINGING -> "Incoming call"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling"
            Call.STATE_ACTIVE -> "On call"
            Call.STATE_HOLDING -> "On hold"
            Call.STATE_SELECT_PHONE_ACCOUNT -> "Which SIM?"
            else -> "Ending"
        }
        findViewById<Chronometer>(R.id.time).apply {
            visibility = if (talking) View.VISIBLE else View.GONE
            val since = call.details.connectTimeMillis
            if (talking && since > 0) {
                base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - since)
                start()
            } else {
                stop()
            }
        }
        visible(R.id.ringing, ringing)
        visible(R.id.during, !ringing && !choosing)
        visible(R.id.hang_up, !ringing)
        visible(R.id.keypad, keypadOpen && talking)
        val audio = Calls.service?.callAudioState
        label(R.id.mute, if (audio?.isMuted == true) "Unmute" else "Mute")
        label(R.id.speaker, if (audio?.route == CallAudioState.ROUTE_SPEAKER) "Speaker off" else "Speaker")
        label(R.id.record, if (CallRecorder.recording) "Stop recording" else "Record")
        label(R.id.hold, if (state == Call.STATE_HOLDING) "Resume" else "Hold")
        showSims(call, choosing)
    }

    @SuppressLint("MissingPermission") // Checked just before the list is read.
    private fun showSims(call: Call, choosing: Boolean) {
        val list = findViewById<LinearLayout>(R.id.sims)
        list.removeAllViews()
        visible(R.id.sims, choosing)
        if (!choosing) return
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            findViewById<TextView>(R.id.note).text = "Allow phone calls on the Calls screen to choose a SIM."
            return
        }
        val telecom = getSystemService(TelecomManager::class.java)
        for (account in telecom.callCapablePhoneAccounts) {
            val button = MaterialButton(this)
            button.text = telecom.getPhoneAccount(account)?.label ?: "SIM"
            button.setOnClickListener { call.phoneAccountSelected(account, false) }
            list.addView(button)
        }
    }

    /** For the "press 1 for ..." menus. */
    private fun buildKeypad() {
        val pad = findViewById<GridLayout>(R.id.keypad)
        for (key in "123456789*0#") {
            val button = MaterialButton(this)
            button.text = key.toString()
            button.setOnClickListener {
                val call = Calls.current() ?: return@setOnClickListener
                call.playDtmfTone(key)
                call.stopDtmfTone()
            }
            pad.addView(button)
        }
    }

    private fun click(id: Int, action: () -> Unit) = findViewById<View>(id).setOnClickListener { action() }

    private fun visible(id: Int, on: Boolean) {
        findViewById<View>(id).visibility = if (on) View.VISIBLE else View.GONE
    }

    private fun label(id: Int, text: String) {
        findViewById<MaterialButton>(id).text = text
    }

    companion object {
        const val ANSWER_CHINTU = "com.chintu.assistant.CALL_ANSWER_CHINTU"
        const val DECLINE = "com.chintu.assistant.CALL_DECLINE"
    }
}
