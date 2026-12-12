package com.example.telegrambackup

import android.content.Context
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

/**
 * BackupService এবং BackupHealthWorker — দুই জায়গা থেকেই একই আপলোড-লজিক
 * ব্যবহার করার জন্য এই অবজেক্টটা বানানো হয়েছে, যাতে কোড ডুপ্লিকেট না হয়।
 */
object UploadPipeline {

    private const val PREFS_NAME = "backup_config"
    private const val LAST_MONTH_KEY = "last_month_separator_sent"

    suspend fun uploadOne(
        context: Context,
        item: MediaWatcher.MediaItem,
        uploader: TelegramUploader,
        tracker: UploadTracker
    ) {
        // ১) বাদ-দেওয়া ফোল্ডার চেক
        if (isExcludedFolder(item.folderName)) {
            return
        }

        // ২) আগেই আপলোড হয়ে থাকলে স্কিপ
        if (tracker.isAlreadyUploaded(item.uri)) {
            return
        }

        val capturedAt = item.dateTakenEpochMillis ?: (item.dateAddedEpochSec * 1000)

        // ৩) মাস বদলে গেলে সেপারেটর মেসেজ পাঠানো
        maybeSendMonthSeparator(context, uploader, capturedAt)

        // ৪) আসল ফাইল আপলোড
        val localFile = copyUriToTempFile(context, item.uri, item.displayName) ?: return
        val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}"

        val result = uploader.uploadMedia(
            file = localFile,
            isVideo = item.isVideo,
            deviceModel = deviceModel,
            capturedAtEpochMillis = capturedAt
        )

        when (result) {
            is TelegramUploader.UploadResult.Success -> {
                tracker.markUploaded(
                    uri = item.uri,
                    telegramFileId = result.telegramFileId,
                    displayName = item.displayName,
                    capturedAtEpochMillis = capturedAt,
                    deviceModel = deviceModel,
                    isVideo = item.isVideo
                )
            }
            is TelegramUploader.UploadResult.Failure -> {
                android.util.Log.e("UploadPipeline", "আপলোড ব্যর্থ: ${item.displayName} - ${result.reason}")
                // মার্ক করা হচ্ছে না — পরের health-check সাইকেলে আবার চেষ্টা হবে
            }
        }
        localFile.delete()
    }

    private fun isExcludedFolder(folderName: String): Boolean {
        if (folderName.isBlank()) return false
        return Config.EXCLUDED_FOLDERS.any { it.equals(folderName, ignoreCase = true) }
    }

    private fun maybeSendMonthSeparator(context: Context, uploader: TelegramUploader, capturedAtMillis: Long) {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.getDefault())
        val monthKey = sdf.format(Date(capturedAtMillis))

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSent = prefs.getString(LAST_MONTH_KEY, null)

        if (lastSent != monthKey) {
            val displayFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
            val label = displayFormat.format(Date(capturedAtMillis))
            // নেটওয়ার্ক কল সিঙ্ক্রোনাসভাবে হচ্ছে, কিন্তু এই ফাংশনটা suspend কনটেক্সট থেকেই ডাকা হয়
            kotlinx.coroutines.runBlocking {
                uploader.sendTextMessage("— 📅 $label —")
            }
            prefs.edit().putString(LAST_MONTH_KEY, monthKey).apply()
        }
    }

    private fun copyUriToTempFile(context: Context, uri: android.net.Uri, displayName: String): File? {
        return try {
            val tempFile = File(context.cacheDir, "upload_$displayName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
            }
            tempFile
        } catch (e: Exception) {
            android.util.Log.e("UploadPipeline", "ফাইল কপি ব্যর্থ: ${e.message}")
            null
        }
    }
}
