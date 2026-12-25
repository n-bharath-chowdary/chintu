package com.chintu.assistant.calls

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import androidx.core.app.NotificationCompat
import com.chintu.assistant.R
import com.chintu.assistant.assist.Speaker
import com.chintu.assistant.wake.WakeService

/** Android hands every call to this when Chintu is the phone app; [CallActivity] shows it. */
class ChintuCallService : InCallService() {
    private var proximity: PowerManager.WakeLock? = null

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = Calls.changed()
        override fun onDetailsChanged(call: Call, details: Call.Details) = Calls.changed()
    }

    override fun onCallAdded(call: Call) {
        Calls.service = this
        Calls.all.add(call)
        call.registerCallback(callback)
        // "Hey Chintu" must not hold the microphone during a call.
        WakeService.hold()
        Calls.changed()
        startActivity(screen(null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        Calls.all.remove(call)
        if (Calls.all.isEmpty()) {
            Speaker.stop()
            CallRecorder.stop(this)
            WakeService.release()
        } else {
            Calls.all.singleOrNull()?.takeIf { it.state == Call.STATE_HOLDING }?.unhold()
        }
        Calls.changed()
    }

    @Deprecated("Replaced by call endpoints on Android 14; this still works there.")
    override fun onCallAudioStateChanged(audioState: CallAudioState) = Calls.changed()

    override fun onDestroy() {
        proximityOff()
        getSystemService(NotificationManager::class.java).cancel(NOTICE)
        Calls.service = null
        super.onDestroy()
    }

    /** Keeps the notification and the screen-off-at-your-ear sensor in step with the call. */
    fun refresh() {
        val manager = getSystemService(NotificationManager::class.java)
        val call = Calls.current()
        if (call == null) {
            manager.cancel(NOTICE)
            proximityOff()
            return
        }
        val ringing = call.state == Call.STATE_RINGING
        // The phone app plays the ringtone itself, so this channel stays quiet.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Ongoing calls", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) },
        )
        val open = activity(1, null)
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_chintu)
            .setContentTitle(Calls.who(this, call))
            .setContentText(if (ringing) "Incoming call" else "Call")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(open)
        if (ringing) {
            builder.setFullScreenIntent(open, true)
                .addAction(0, "Answer with Chintu", activity(2, CallActivity.ANSWER_CHINTU))
                .addAction(0, "Decline", activity(3, CallActivity.DECLINE))
        } else {
            builder.setOnlyAlertOnce(true).addAction(0, "Hang up", activity(4, CallActivity.DECLINE))
        }
        manager.notify(NOTICE, builder.build())

        val speaker = callAudioState?.route == CallAudioState.ROUTE_SPEAKER
        if (call.state == Call.STATE_ACTIVE && !speaker) proximityOn() else proximityOff()
    }

    private fun screen(action: String?) = Intent(this, CallActivity::class.java).setAction(action)

    private fun activity(code: Int, action: String?) =
        PendingIntent.getActivity(this, 100 + code, screen(action), PendingIntent.FLAG_IMMUTABLE)

    private fun proximityOn() {
        val power = getSystemService(PowerManager::class.java)
        if (!power.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return
        val lock = proximity
            ?: power.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "chintu:call").also { proximity = it }
        if (!lock.isHeld) lock.acquire(4 * 60 * 60 * 1000L)
    }

    private fun proximityOff() {
        proximity?.takeIf { it.isHeld }?.release()
    }

    private companion object {
        const val CHANNEL = "ongoing_call"
        const val NOTICE = 3
    }
}
