package com.chintu.assistant.update

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings as SystemSettings
import android.widget.Toast
import com.chintu.assistant.core.Release
import com.chintu.assistant.data.Settings
import com.chintu.assistant.reply.Notifier
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Looks on GitHub for a newer Chintu when the app is opened, says so, and installs it on your tap. Android only
 * accepts an update signed with the same key. A Play Store build must leave this out: Play updates apps itself.
 */
object Updater {
    private const val EVERY_MS = 3 * 60 * 60_000L
    @Volatile private var busy = false
    private var shown = 0

    private fun installed(context: Context): Int =
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()

    /** Checks at most every few hours. A newer build is announced once, and offered when [activity] is on screen. */
    fun check(activity: Activity) {
        val app = activity.applicationContext
        val settings = Settings(app)
        offer(activity, settings.newestBuild)
        if (System.currentTimeMillis() - settings.updateChecked < EVERY_MS) return
        settings.updateChecked = System.currentTimeMillis()
        thread {
            val newest = latest() ?: return@thread
            if (newest <= installed(app)) return@thread
            if (newest != settings.newestBuild) {
                settings.newestBuild = newest
                Notifier.createChannels(app)
                Notifier.info(app, "update", "A new Chintu is ready", "Open Chintu to update to build $newest.")
            }
            Handler(Looper.getMainLooper()).post { offer(activity, newest) }
        }
    }

    private fun latest(): Int? = try {
        val connection = URL(Release.LATEST).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            if (connection.responseCode != 200) null
            else Release.build(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    } catch (e: IOException) {
        // No internet: it is asked again later.
        null
    }

    private fun offer(activity: Activity, build: Int) {
        // Asked once each time Chintu starts, so "Later" is respected.
        if (build <= installed(activity) || build == shown || activity.isFinishing || activity.isDestroyed) return
        shown = build
        MaterialAlertDialogBuilder(activity)
            .setTitle("Update Chintu")
            .setMessage("Build $build is ready. Stay here while it downloads. Your settings and memory stay.")
            .setPositiveButton("Update") { _, _ -> install(activity, build) }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun install(activity: Activity, build: Int) {
        val app = activity.applicationContext
        if (!app.packageManager.canRequestPackageInstalls()) {
            shown = 0
            toast(app, "Allow Chintu to install updates, then come back.")
            activity.startActivity(
                Intent(SystemSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")),
            )
            return
        }
        if (busy) return
        busy = true
        toast(app, "Downloading the update…")
        thread {
            try {
                commit(app, build)
            } catch (e: IOException) {
                failed(app, e.message)
            } catch (e: SecurityException) {
                failed(app, e.message)
            } finally {
                busy = false
            }
        }
    }

    /** Streams the APK into an install session that may only update this app. */
    private fun commit(context: Context, build: Int) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            try {
                val connection = URL(Release.apk(build)).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 15_000
                    connection.readTimeout = 60_000
                    if (connection.responseCode != 200) throw IOException("GitHub returned ${connection.responseCode}")
                    session.openWrite("chintu.apk", 0, -1).use { out ->
                        connection.inputStream.use { it.copyTo(out) }
                        session.fsync(out)
                    }
                } finally {
                    connection.disconnect()
                }
                val status = PendingIntent.getBroadcast(
                    context, id, Intent(context, UpdateReceiver::class.java),
                    // The installer adds its answer to this intent.
                    PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
                )
                session.commit(status.intentSender)
            } catch (e: IOException) {
                session.abandon()
                throw e
            }
        }
    }

    fun failed(context: Context, reason: String?) {
        Settings(context).log("Update failed: ${reason ?: "unknown"}")
        toast(context, "The update didn't install. You can download it from GitHub instead.")
    }

    private fun toast(context: Context, text: String) =
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
}
