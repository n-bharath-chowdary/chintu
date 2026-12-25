package com.chintu.assistant.llm

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.chintu.assistant.core.LocalModelSpec
import com.chintu.assistant.data.Settings
import java.io.File
import java.util.concurrent.Executors

sealed interface ModelState {
    data object Missing : ModelState
    data class Downloading(val done: Long, val waiting: String?) : ModelState
    data object Checking : ModelState
    data object Ready : ModelState
    data class Failed(val reason: String) : ModelState
}

/**
 * Where the model file lives and how it gets there. Android's DownloadManager does the download, so it carries on
 * (and resumes) while the app is closed, without a service of our own.
 */
class ModelStore(context: Context) {
    private val app = context.applicationContext
    private val downloads = app.getSystemService(DownloadManager::class.java)
    private val prefs = app.getSharedPreferences("model", Context.MODE_PRIVATE)

    /** App-private on every supported Android version; deleted with the app. */
    private val folder get() = app.getExternalFilesDir("models")

    val file: File? get() = folder?.let { File(it, LocalModelSpec.FILE) }

    private val downloadId get() = prefs.getLong(ID, -1)

    val isReady: Boolean
        get() = prefs.getString(VERIFIED, null) == LocalModelSpec.SHA256 && file?.length() == LocalModelSpec.BYTES

    val lowMemoryPhone: Boolean
        get() {
            val info = ActivityManager.MemoryInfo()
            app.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
            return info.totalMem < LocalModelSpec.RECOMMENDED_RAM_BYTES
        }

    /** Current state. A finished download is checked in the background the first time it is seen. */
    fun state(): ModelState {
        if (isReady) return ModelState.Ready
        if (checking) return ModelState.Checking
        val id = downloadId
        if (id < 0) return prefs.getString(ERROR, null)?.let { ModelState.Failed(it) } ?: ModelState.Missing
        downloads.query(DownloadManager.Query().setFilterById(id)).use { row ->
            if (!row.moveToFirst()) return fail("The download was cancelled.")
            fun number(column: String) = row.getLong(row.getColumnIndexOrThrow(column))
            val done = number(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR).coerceAtLeast(0)
            return when (number(DownloadManager.COLUMN_STATUS).toInt()) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    check()
                    ModelState.Checking
                }
                DownloadManager.STATUS_FAILED -> {
                    val reason = number(DownloadManager.COLUMN_REASON).toInt()
                    downloads.remove(id)
                    fail(
                        if (reason == DownloadManager.ERROR_INSUFFICIENT_SPACE) "Not enough free space. Free 3 GB and retry."
                        else "The download failed (code $reason). Check the connection and retry.",
                    )
                }
                DownloadManager.STATUS_PAUSED -> ModelState.Downloading(
                    done,
                    if (number(DownloadManager.COLUMN_REASON).toInt() == DownloadManager.PAUSED_QUEUED_FOR_WIFI) {
                        "Waiting for Wi-Fi"
                    } else {
                        "Waiting for the network"
                    },
                )
                else -> ModelState.Downloading(done, null)
            }
        }
    }

    /** [mobileData] false keeps the 2.5 GB off the mobile plan. */
    fun download(mobileData: Boolean) {
        cancel()
        val target = file
        if (target == null || folder!!.usableSpace < LocalModelSpec.BYTES + SPARE_BYTES) {
            fail("Not enough free space. Free 3 GB and retry.")
            return
        }
        target.delete()
        val request = DownloadManager.Request(Uri.parse(LocalModelSpec.URL))
            .setTitle("Chintu model (${LocalModelSpec.NAME})")
            .setDestinationInExternalFilesDir(app, "models", LocalModelSpec.FILE)
            .setAllowedOverMetered(mobileData)
            .setAllowedOverRoaming(false)
        prefs.edit().remove(ERROR).putLong(ID, downloads.enqueue(request)).apply()
    }

    fun cancel() {
        val id = downloadId
        if (id >= 0 && !isReady) downloads.remove(id)
        prefs.edit().remove(ID).remove(ERROR).apply()
    }

    fun delete() {
        LocalModel.close()
        cancel()
        file?.delete()
        prefs.edit().remove(VERIFIED).apply()
    }

    private fun fail(reason: String): ModelState {
        prefs.edit().remove(ID).putString(ERROR, reason).apply()
        return ModelState.Failed(reason)
    }

    private fun check() {
        synchronized(checker) {
            if (checking) return
            checking = true
        }
        checker.execute {
            try {
                val target = file
                if (target != null && LocalModelSpec.matches(target)) {
                    prefs.edit().putString(VERIFIED, LocalModelSpec.SHA256).remove(ID).remove(ERROR).apply()
                    Settings(app).log("The on-phone model is ready.")
                } else {
                    target?.delete()
                    fail("The downloaded file is damaged. Download it again.")
                }
            } catch (e: java.io.IOException) {
                fail("Couldn't read the downloaded file. Download it again.")
            } finally {
                checking = false
            }
        }
    }

    private companion object {
        const val ID = "download_id"
        const val VERIFIED = "verified"
        const val ERROR = "error"
        const val SPARE_BYTES = 300_000_000L
        val checker = Executors.newSingleThreadExecutor()

        @Volatile
        var checking = false
    }
}
