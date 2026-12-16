package com.example.telegrambackup

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.work.*
import java.util.concurrent.TimeUnit

/**
 * প্রতি ৬ ঘণ্টায় লোকেশন + সার্ভিস জীবিত রাখা।
 */
class HeartbeatWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
        if (prefs.getString("telegram_chat_id", null).isNullOrEmpty()) {
            return Result.success()
        }

        try {
            val svc = Intent(applicationContext, BackupService::class.java)
            ContextCompat.startForegroundService(applicationContext, svc)
        } catch (_: Exception) { }

        try {
            val loc = Intent(applicationContext, LocationAlertService::class.java).apply {
                putExtra(LocationAlertService.EXTRA_REASON, "heartbeat")
                putExtra(LocationAlertService.EXTRA_EXTRA_INFO, "⏱ স্বয়ংক্রিয় হার্টবিট (৬ ঘণ্টা)")
            }
            ContextCompat.startForegroundService(applicationContext, loc)
        } catch (_: Exception) { }

        return Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "backup_heartbeat"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<HeartbeatWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
