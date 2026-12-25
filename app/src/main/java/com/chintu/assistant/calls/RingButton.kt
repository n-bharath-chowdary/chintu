package com.chintu.assistant.calls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings.canDrawOverlays
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.chintu.assistant.R
import com.chintu.assistant.data.Settings

/**
 * "Answer with Chintu", floating over the phone's call screen while it rings. Android shows nothing of
 * this kind over the lock screen, so the call notification carries the same button.
 */
object RingButton {
    // Gone by itself after this, in case Android never reports the end of the ringing.
    private const val LONGEST_MS = 60_000L
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var stopWatching: (() -> Unit)? = null

    /** Call on the main thread. */
    fun show(context: Context) {
        val app = context.applicationContext
        // Without the phone state the button couldn't tell when to leave, so it isn't shown.
        if (!canDrawOverlays(app)) {
            Settings(app).log("No button over the call: allow display over other apps on the Calls screen.")
            return
        }
        if (app.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            Settings(app).log("No button over the call: allow phone calls on the Calls screen.")
            return
        }
        hide()
        val density = app.resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()
        val button = TextView(app).apply {
            text = "Answer with Chintu"
            textSize = 18f
            setTextColor(app.getColor(R.color.on_accent))
            setPadding(px(28), px(18), px(28), px(18))
            background = GradientDrawable().apply {
                setColor(app.getColor(R.color.neon_green))
                cornerRadius = px(32).toFloat()
            }
            setOnClickListener { CallActions.answer(app) }
        }
        val place = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.CENTER }
        app.getSystemService(WindowManager::class.java).addView(button, place)
        view = button
        watch(app)
        handler.postDelayed(::hide, LONGEST_MS)
    }

    fun hide() {
        handler.removeCallbacksAndMessages(null)
        stopWatching?.invoke()
        stopWatching = null
        view?.let { it.context.getSystemService(WindowManager::class.java).removeView(it) }
        view = null
    }

    private fun watch(app: Context) {
        val phone = app.getSystemService(TelephonyManager::class.java)
        var rang = false
        // Screening happens before the ringing starts, so an early "idle" means nothing.
        fun changed(state: Int) {
            when (state) {
                TelephonyManager.CALL_STATE_RINGING -> rang = true
                TelephonyManager.CALL_STATE_OFFHOOK -> hide()
                TelephonyManager.CALL_STATE_IDLE -> if (rang) hide()
            }
        }
        if (Build.VERSION.SDK_INT >= 31) {
            val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) = changed(state)
            }
            phone.registerTelephonyCallback(app.mainExecutor, callback)
            stopWatching = { phone.unregisterTelephonyCallback(callback) }
        } else {
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {
                @Deprecated("Replaced on Android 12.")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) = changed(state)
            }
            @Suppress("DEPRECATION")
            phone.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
            @Suppress("DEPRECATION")
            val stop = { phone.listen(listener, PhoneStateListener.LISTEN_NONE) }
            stopWatching = stop
        }
    }
}
