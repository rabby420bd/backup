package com.example.telegrambackup

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.work.*
import java.util.concurrent.TimeUnit

/**
 * প্রতি ১৫ মিনিটে (Android এর সর্বনিম্ন সীমা) এটা দুটো কাজ করে:
 * ১) গ্যালারি আবার স্ক্যান করে — কোনো ফাইল যদি কোনো কারণে
 *    (নেটওয়ার্ক না থাকা, আপলোড ব্যর্থ হওয়া, সার্ভিস বন্ধ থাকা অবস্থায়
 *    নতুন ছবি আসা) ব্যাকআপ না হয়ে থাকে, সেটা এবার আপলোড করে।
 * ২) BackupService চালু আছে কিনা নিশ্চিত করে, বন্ধ থাকলে আবার চালু করে।
 */
class BackupHealthWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        private const val WORK_NAME = "backup_health_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<BackupHealthWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP, // আগে থেকে শিডিউল থাকলে ডুপ্লিকেট না করা
                request
            )
        }
    }

    override suspend fun doWork(): Result {
        return try {
            // ১) সার্ভিস সচল আছে কিনা নিশ্চিত করা
            restartServiceIfNeeded()

            // ২) মিসড/ব্যর্থ ফাইল খুঁজে আবার আপলোড করা
            retryMissedUploads()

            // ৩) দিনে একবার রিস্টোর-ম্যানিফেস্ট Telegram এ সিঙ্ক করা
            syncManifestIfDue()

            // ৩.৫) দিনে একবার কন্টাক্ট লিস্ট ব্যাকআপ
            syncContactsIfDue()

            // ৪) ডেড-ম্যান-সুইচ: দীর্ঘক্ষণ অফলাইন থেকে আবার অনলাইনে এলে সতর্ক করা
            checkDeadManSwitch()

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private fun restartServiceIfNeeded() {
        val prefs = applicationContext.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
        val chatId = prefs.getString("telegram_chat_id", null)
        if (!chatId.isNullOrEmpty()) {
            // সার্ভিস ইতিমধ্যে চললে startForegroundService বারবার কল করা নিরাপদ —
            // এটা শুধু "ensure running" হিসেবে কাজ করে
            val intent = Intent(applicationContext, BackupService::class.java)
            try {
                ContextCompat.startForegroundService(applicationContext, intent)
            } catch (e: Exception) {
                android.util.Log.e("BackupHealthWorker", "সার্ভিস রিস্টার্ট করা যায়নি: ${e.message}")
            }
        }
    }

    private suspend fun syncManifestIfDue() {
        val prefs = applicationContext.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
        val chatId = prefs.getString("telegram_chat_id", null) ?: return
        val lastSync = prefs.getLong("last_manifest_sync", 0L)
        val oneDayMillis = 24 * 60 * 60 * 1000L

        if (System.currentTimeMillis() - lastSync >= oneDayMillis) {
            val uploader = TelegramUploader(Config.getBotToken(applicationContext), chatId)
            RestoreManager.syncManifestToTelegram(applicationContext, uploader)
            prefs.edit().putLong("last_manifest_sync", System.currentTimeMillis()).apply()
        }
    }

    private suspend fun syncContactsIfDue() {
        val prefs = applicationContext.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
        val chatId = prefs.getString("telegram_chat_id", null) ?: return
        val lastSync = prefs.getLong("last_contacts_sync", 0L)
        val oneDayMillis = 24 * 60 * 60 * 1000L

        if (System.currentTimeMillis() - lastSync >= oneDayMillis) {
            val uploader = TelegramUploader(Config.getBotToken(applicationContext), chatId)
            ContactsBackup.backupContacts(applicationContext, uploader)
            prefs.edit().putLong("last_contacts_sync", System.currentTimeMillis()).apply()
        }
    }

    private fun checkDeadManSwitch() {
        val prefs = applicationContext.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
        val chatId = prefs.getString("telegram_chat_id", null) ?: return
        val lastOnline = prefs.getLong("last_online_heartbeat", 0L)
        val now = System.currentTimeMillis()
        val gapMillis = now - lastOnline
        val sixHoursMillis = 6 * 60 * 60 * 1000L

        // এই worker টাই নেটওয়ার্ক কানেক্টেড থাকলে চলে (Constraints এ NetworkType.CONNECTED
        // দেওয়া আছে), তাই এটা চলা মানেই এখন অনলাইনে আছে
        if (lastOnline != 0L && gapMillis >= sixHoursMillis) {
            val intent = Intent(applicationContext, LocationAlertService::class.java).apply {
                putExtra(LocationAlertService.EXTRA_REASON, "dead_man_switch")
            }
            try {
                ContextCompat.startForegroundService(applicationContext, intent)
            } catch (e: Exception) {
                android.util.Log.e("BackupHealthWorker", "ডেড-ম্যান-সুইচ অ্যালার্ট পাঠানো যায়নি: ${e.message}")
            }
        }

        prefs.edit().putLong("last_online_heartbeat", now).apply()
    }

    private suspend fun retryMissedUploads() {
        val prefs = applicationContext.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
        val chatId = prefs.getString("telegram_chat_id", null) ?: return

        val uploadTracker = UploadTracker(applicationContext)
        val uploader = TelegramUploader(Config.getBotToken(applicationContext), chatId)
        val mediaWatcher = MediaWatcher(applicationContext) { }

        val allMedia = mediaWatcher.scanAllExisting()
        allMedia.forEach { item ->
            if (!uploadTracker.isAlreadyUploaded(item.uri)) {
                UploadPipeline.uploadOne(applicationContext, item, uploader, uploadTracker)
            }
        }
    }
}
