package com.chintu.assistant.calls

import android.app.KeyguardManager
import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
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
import com.chintu.assistant.assist.PeopleBook
import com.chintu.assistant.data.Settings
import com.chintu.assistant.ui.padForSystemBars
import com.google.android.material.button.MaterialButton

/** Chintu's own call screen, shown when Chintu is the phone app. */
class CallActivity : AppCompatActivity() {
    private var keypadOpen = false
    private var moreOpen = false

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
        click(R.id.more) {
            moreOpen = !moreOpen
            if (!moreOpen) keypadOpen = false
            show()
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
        Calls.withChintu = true
        record()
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
        val who = Calls.who(this, call)
        findViewById<TextView>(R.id.who).text = who
        findViewById<TextView>(R.id.initial).text = initial(who)
        // What you noted about them. Not on a locked phone, where anyone nearby could read it.
        findViewById<TextView>(R.id.memory).apply {
            val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
            val noted = if (locked) null else PeopleBook(this@CallActivity).brief(who)
            text = noted?.let { "You noted: $it" }.orEmpty()
            visibility = if (noted == null) View.GONE else View.VISIBLE
        }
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
        val screen = findViewById<View>(R.id.root)
        arrange(screen, ringing, choosing, Calls.withChintu, moreOpen, keypadOpen && talking)
        val audio = Calls.service?.callAudioState
        toggle(R.id.mute, audio?.isMuted == true, "Mute", "Muted")
        toggle(R.id.speaker, audio?.route == CallAudioState.ROUTE_SPEAKER, "Speaker", "Speaker on")
        label(R.id.record, if (CallRecorder.recording) "Stop rec" else "Record")
        label(R.id.hold, if (state == Call.STATE_HOLDING) "Resume" else "Hold")
        showSims(call, choosing)
    }

    @SuppressLint("MissingPermission") // Checked just before the list is read.
    private fun showSims(call: Call, choosing: Boolean) {
        val list = findViewById<LinearLayout>(R.id.sims)
        list.removeAllViews()
        list.visibility = if (choosing) View.VISIBLE else View.GONE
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

    /** A round button that is filled green while it is on. */
    private fun toggle(id: Int, on: Boolean, off: String, whenOn: String) {
        val button = findViewById<MaterialButton>(id)
        button.backgroundTintList = getColorStateList(if (on) R.color.neon_green else R.color.tint)
        button.iconTint = getColorStateList(if (on) R.color.on_accent else R.color.text)
        button.contentDescription = if (on) whenOn else off
        val caption = if (id == R.id.mute) R.id.mute_label else R.id.speaker_label
        findViewById<TextView>(caption).text = if (on) whenOn else off
    }

    private fun label(id: Int, text: String) {
        findViewById<MaterialButton>(id).text = text
    }

    companion object {
        const val ANSWER_CHINTU = "com.chintu.assistant.CALL_ANSWER_CHINTU"
        const val DECLINE = "com.chintu.assistant.CALL_DECLINE"

        /** The first letter of a name; a plain "#" for a bare or hidden number. */
        fun initial(who: String): String {
            if (who == "Hidden number") return "#"
            val at = who.indices.firstOrNull { Character.isLetter(who.codePointAt(it)) } ?: return "#"
            return String(Character.toChars(who.codePointAt(at))).uppercase()
        }

        /** Which parts of the screen show. A call answered with Chintu starts with only Hang up. */
        fun arrange(screen: View, ringing: Boolean, choosing: Boolean, withChintu: Boolean, more: Boolean, keypad: Boolean) {
            fun visible(id: Int, on: Boolean) {
                screen.findViewById<View>(id).visibility = if (on) View.VISIBLE else View.GONE
            }
            visible(R.id.ringing, ringing)
            visible(R.id.active, !ringing)
            visible(R.id.controls, !choosing && (more || !withChintu))
            visible(R.id.extras, more)
            visible(R.id.more, !choosing)
            visible(R.id.keypad, keypad)
            screen.findViewById<MaterialButton>(R.id.more).text =
                if (more) "Less" else if (withChintu) "Show controls" else "More"
        }
    }
}
