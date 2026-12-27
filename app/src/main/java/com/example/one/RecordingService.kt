package com.example.one

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SEGMENT_MS = 5 * 60 * 1000
private const val LOUD = 1500   // ngưỡng có tiếng (0 đến 32767)

class RecordingService : Service() {
    companion object {
        var isRecording by mutableStateOf(false)
    }

    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L
    private var samples = 0
    private var loud = 0
    private val handler = Handler(Looper.getMainLooper())

    private val meter = object : Runnable {
        override fun run() {
            measure()
            handler.postDelayed(this, 1000)
        }
    }

    private fun measure() {
        val level = runCatching { recorder?.maxAmplitude }.getOrNull() ?: return
        samples++
        if (level > LOUD) loud++
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (isRecording) return START_NOT_STICKY

        val channel = NotificationChannelCompat
            .Builder("rec", NotificationManagerCompat.IMPORTANCE_LOW)
            .setName("Ghi âm")
            .build()
        NotificationManagerCompat.from(this).createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(this, "rec")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Đang ghi âm")
            .setOngoing(true)
            .build()

        val type = if (Build.VERSION.SDK_INT >= 30)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        ServiceCompat.startForeground(this, 1, notification, type)

        startSegment()
        handler.post(meter)
        return START_NOT_STICKY
    }

    private fun startSegment() {
        val name = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val output = File(getExternalFilesDir(null), "$name.m4a")
        file = output
        startedAt = SystemClock.elapsedRealtime()
        samples = 0
        loud = 0

        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
        recorder = r

        runCatching {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(16000)
            r.setAudioEncodingBitRate(32000)
            r.setAudioChannels(1)
            r.setOutputFile(output.absolutePath)
            r.setMaxDuration(SEGMENT_MS)
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    closeSegment()
                    startSegment()
                }
            }
            r.prepare()
            r.start()
            isRecording = true
        }.onFailure { stopSelf() }
    }

    private fun closeSegment() {
        measure()
        runCatching { recorder?.stop() }
        recorder?.release()
        recorder = null

        // Chỉ coi là im lặng khi đã đo đủ gần hết đoạn; không chắc thì giữ lại
        val seconds = (SystemClock.elapsedRealtime() - startedAt) / 1000
        if (seconds >= 10 && samples >= seconds * 0.8 && loud < 3) {
            file?.let { it.renameTo(File(it.parentFile, it.nameWithoutExtension + ".silent")) }
        }
        file = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(meter)
        closeSegment()
        isRecording = false
        super.onDestroy()
    }
}