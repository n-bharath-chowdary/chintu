package com.chintu.assistant.service

import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.chintu.assistant.R
import com.chintu.assistant.assist.AssistActivity
import com.chintu.assistant.data.Settings
import com.chintu.assistant.phone.Reminders
import com.chintu.assistant.reply.Notifier
import com.chintu.assistant.ui.MainActivity

/** A visible notification that asks Android to keep Chintu's process alive. */
class KeepAliveService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifier.createChannels(this)
        // In case the phone dropped them when it stopped Chintu.
        Reminders(this).schedule()
        val talk = PendingIntent.getActivity(
            this, 1,
            Intent(this, AssistActivity::class.java).setAction(AssistActivity.ACTION_LISTEN),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, Notifier.CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_chintu)
            .setContentTitle("Chintu is running")
            .setContentText("Tap Talk to give a command")
            .setContentIntent(open)
            .addAction(0, "Talk", talk)
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 1, notification, type)
        return START_STICKY
    }

    companion object {
        fun sync(context: Context) {
            val intent = Intent(context, KeepAliveService::class.java)
            if (Settings(context).keepRunning) context.startForegroundService(intent)
            else context.stopService(intent)
        }
    }
}

/** Starts the service again after a restart or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            KeepAliveService.sync(context)
            Reminders(context).schedule(all = true)
        }
        if (intent.action == Intent.ACTION_TIMEZONE_CHANGED || intent.action == Intent.ACTION_TIME_CHANGED) Reminders(context).schedule()
    }
}
