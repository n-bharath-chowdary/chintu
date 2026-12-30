package com.chintu.assistant.phone

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.chintu.assistant.core.Command
import com.chintu.assistant.core.Gadget
import com.chintu.assistant.core.PhoneCommand
import com.chintu.assistant.core.Ringer

/** One thing Android wants you to allow before a command can run: a question it asks, or a [page] with a switch. */
class Need private constructor(val why: String, val permissions: List<String> = emptyList(), val page: Intent? = null) {
    companion object {
        /** The first thing missing for [command]; null when it can go ahead. Asked only when a command needs it. */
        fun of(context: Context, command: Command): Need? = when (command) {
            is PhoneCommand.Remind -> if (command.text != null && command.at != null) reminders(context) else null
            is PhoneCommand.Brightness -> modify(context)
            is PhoneCommand.Switch -> when (command.what) {
                Gadget.ROTATE, Gadget.AUTO_BRIGHTNESS -> if (command.on == null) null else modify(context)
                Gadget.DND -> if (command.on == null) null else quiet(context)
                Gadget.BLUETOOTH -> if (command.on == null) null else bluetooth(context)
                else -> null
            }
            // Android guards silent, going in and coming out.
            is PhoneCommand.Ring -> {
                val silent = context.getSystemService(AudioManager::class.java).ringerMode == AudioManager.RINGER_MODE_SILENT
                if (command.mode == Ringer.SILENT || silent) quiet(context) else null
            }
            is Command.AddEvent -> calendar(context)
            else -> null
        }

        private fun app(context: Context) = Uri.fromParts("package", context.packageName, null)

        fun modify(context: Context): Need? = if (Settings.System.canWrite(context)) null else Need(
            "To set your phone's brightness and rotation, Android needs you to switch on \"Allow modifying system settings\" for Chintu once. Then come back.",
            page = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, app(context)),
        )

        /** Only for Android's own on and off question. Without it the Bluetooth page opens instead. */
        fun bluetooth(context: Context): Need? =
            if (Build.VERSION.SDK_INT < 31 || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) null
            else Need("To ask you about Bluetooth with one tap, Android wants you to allow nearby devices for Chintu once.", listOf(Manifest.permission.BLUETOOTH_CONNECT))

        fun quiet(context: Context): Need? =
            if (context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted) null else Need(
                "To use silent and Do not disturb, Android needs you to switch Chintu on in this list once. Then come back.",
                page = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
            )

        fun reminders(context: Context): Need? {
            val shown = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
            return when {
                !shown -> Need(
                    "Reminders show as notifications, so Android asks if Chintu may show them.",
                    if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList(),
                    if (Build.VERSION.SDK_INT >= 33) null
                    else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
                Build.VERSION.SDK_INT >= 31 && !Reminders(context).exact -> Need(
                    "To remind you on the minute, Android needs you to allow exact alarms for Chintu once. Then come back.",
                    page = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app(context)),
                )
                else -> null
            }
        }

        fun calendar(context: Context): Need? {
            val wanted = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            if (wanted.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) return null
            return Need("To put this in your calendar by itself, Android asks for calendar access.", wanted)
        }
    }
}
