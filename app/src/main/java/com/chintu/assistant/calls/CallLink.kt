package com.chintu.assistant.calls

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import rikka.shizuku.Shizuku

/** The app's side of [CallBridge]. Main thread only. */
object CallLink {
    private var bridge: ICallBridge? = null
    private var binding = false
    private val waiting = mutableListOf<(ICallBridge?) -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    /** Null when Shizuku is running and has allowed Chintu, otherwise what to do about it. */
    fun problem(): String? = try {
        when {
            Build.VERSION.SDK_INT < 34 -> "Talking on calls needs Android 14 or newer."
            !Shizuku.pingBinder() -> "Shizuku isn't running. Open Shizuku and tap Start."
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> "Chintu isn't allowed in Shizuku yet."
            else -> null
        }
    } catch (e: IllegalStateException) {
        "Shizuku isn't ready. Open it and check that it is running."
    }

    /** Shows Shizuku's own permission question. False when Shizuku isn't there to ask. */
    fun ask(): Boolean {
        if (!Shizuku.pingBinder()) return false
        Shizuku.requestPermission(1)
        return true
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            bridge = binder?.takeIf { it.pingBinder() }?.let { ICallBridge.Stub.asInterface(it) }
            answer()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            bridge = null
            answer()
        }
    }

    private fun answer() {
        binding = false
        val ready = waiting.toList()
        waiting.clear()
        ready.forEach { it(bridge) }
    }

    /** Starts the helper if needed. [done] gets null when it couldn't be started. */
    fun connect(context: Context, done: (ICallBridge?) -> Unit) {
        bridge?.takeIf { it.asBinder().pingBinder() }?.let { return done(it) }
        if (problem() != null) return done(null)
        waiting += done
        if (binding) return
        binding = true
        val version = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, CallBridge::class.java.name))
            .daemon(false).processNameSuffix("calls").debuggable(false).version(version)
        Shizuku.bindUserService(args, connection)
        main.postDelayed({ if (binding) answer() }, 5000)
    }
}
