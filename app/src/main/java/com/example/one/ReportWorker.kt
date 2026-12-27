package com.example.one

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.TimeUnit

class ReportWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        val key = context.getSharedPreferences("app", Context.MODE_PRIVATE)
            .getString("key", "") ?: ""
        try {
            notify(context, makeReport(key, context.getExternalFilesDir(null)!!) {})
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry()
            else {
                notify(context, "Lỗi tạo báo cáo: ${e.message}")
                Result.success()
            }
        }
    }

    private fun notify(context: Context, body: String) {
        val channel = NotificationChannelCompat
            .Builder("report", NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName("Báo cáo")
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)

        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, "report")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Báo cáo hôm nay")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(2, notification)
    }

    companion object {
        fun schedule(context: Context) {
            val now = Calendar.getInstance()
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 20)   // giờ
                set(Calendar.MINUTE, 0)        // phút
                set(Calendar.SECOND, 0)
                if (before(now)) add(Calendar.DAY_OF_MONTH, 1)
            }
            val request = PeriodicWorkRequestBuilder<ReportWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(next.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "report", ExistingPeriodicWorkPolicy.KEEP, request
            )
        }
    }
}