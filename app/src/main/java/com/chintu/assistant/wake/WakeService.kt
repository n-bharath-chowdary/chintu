package com.chintu.assistant.wake

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.IBinder
import android.provider.Settings.canDrawOverlays
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.chintu.assistant.R
import com.chintu.assistant.assist.AssistActivity
import com.chintu.assistant.data.Settings
import com.chintu.assistant.reply.Notifier
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlin.concurrent.thread

/**
 * Listens for "Hey Chintu" with a small model on the phone. Sound is checked in memory and dropped:
 * nothing is saved or sent. Off unless you turn it on, because an open microphone costs battery.
 */
class WakeService : Service() {
    @Volatile private var running = false
    private var listener: Thread? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifier.createChannels(this)
        val notification = NotificationCompat.Builder(this, Notifier.CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_chintu)
            .setContentTitle("Say \"Hey Chintu\"")
            .setContentText("Listening on this phone only")
            .setContentIntent(open(this))
            .setOngoing(true)
            .build()
        try {
            ServiceCompat.startForeground(this, ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } catch (e: SecurityException) {
            // Android only lets the microphone start while Chintu is on screen.
            Settings(this).log("Open Chintu once to start listening for \"Hey Chintu\".")
            stopSelf()
            return START_NOT_STICKY
        }
        handler.removeCallbacksAndMessages(null)
        if (intent?.action == PAUSE) stopListening() else startListening()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopListening()
        instance = null
        super.onDestroy()
    }

    @Synchronized
    private fun stopListening() {
        running = false
        listener?.join(1000)
        listener = null
    }

    @Synchronized
    private fun startListening() {
        if (running || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        running = true
        listener = thread(name = "wake-word") {
            try {
                listen()
            } catch (e: RuntimeException) {
                Settings(this).log("Stopped listening for \"Hey Chintu\": ${e.message}")
                running = false
            }
        }
    }

    @SuppressLint("MissingPermission") // Checked before the thread starts.
    private fun listen() {
        val spotter = KeywordSpotter(
            assets,
            KeywordSpotterConfig(
                FeatureConfig(RATE, 80, 0f),
                OnlineModelConfig().apply {
                    transducer = OnlineTransducerModelConfig("wake/encoder.onnx", "wake/decoder.onnx", "wake/joiner.onnx")
                    tokens = "wake/tokens.txt"
                    numThreads = 1
                },
                4, "wake/keywords.txt", 1f, 0.25f, 0,
            ),
        )
        val stream = spotter.createStream("")
        val size = maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE)
        val mic = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size,
        )
        var heard = false
        try {
            mic.startRecording()
            val buffer = ShortArray(RATE / 10)
            while (running && !heard) {
                val read = mic.read(buffer, 0, buffer.size)
                if (read < 0) throw IllegalStateException("the microphone returned error $read")
                stream.acceptWaveform(FloatArray(read) { buffer[it] / 32768f }, RATE)
                while (spotter.isReady(stream)) {
                    spotter.decode(stream)
                    if (spotter.getResult(stream).keyword.isNotEmpty()) {
                        spotter.reset(stream)
                        heard = true
                    }
                }
            }
        } finally {
            mic.release()
            stream.release()
            spotter.release()
        }
        if (heard) {
            running = false
            wake()
        }
    }

    private fun wake() {
        if (canDrawOverlays(this)) {
            startActivity(
                Intent(this, AssistActivity::class.java)
                    .setAction(AssistActivity.ACTION_LISTEN)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } else {
            // Without "display over other apps" Android won't let us open the panel by ourselves.
            Notifier.wake(this, open(this))
            // If nobody taps, start listening again.
            handler.postDelayed({ startListening() }, 10_000)
        }
    }

    private fun open(context: Context) = PendingIntent.getActivity(
        context, 3,
        Intent(context, AssistActivity::class.java).setAction(AssistActivity.ACTION_LISTEN),
        PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val ID = 2
        private const val RATE = 16000
        private const val PAUSE = "pause"
        private var instance: WakeService? = null

        /** Stops listening during a call, without restarting the service. */
        fun hold() {
            instance?.stopListening()
        }

        fun release() {
            instance?.startListening()
        }

        /** Starts or stops to match the switch. Call only while a Chintu screen is visible. */
        fun sync(context: Context) {
            val intent = Intent(context, WakeService::class.java)
            val allowed = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (Settings(context).wakeWord && allowed) context.startForegroundService(intent)
            else context.stopService(intent)
        }

        /** Gives the microphone up while the assistant panel is using it. */
        fun pause(context: Context) {
            if (Settings(context).wakeWord) context.startService(Intent(context, WakeService::class.java).setAction(PAUSE))
        }
    }
}
