package com.example.telegrambackup

import android.content.Context
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

object UploadPipeline {

    private const val PREFS_NAME = "backup_config"
    private const val LAST_MONTH_KEY = "last_month_separator_sent"

    suspend fun uploadOne(
        context: Context,
        item: MediaWatcher.MediaItem,
        uploader: TelegramUploader,
        tracker: UploadTracker
    ) {
        if (isExcludedFolder(item.folderName)) {
            return
        }

        if (tracker.isAlreadyUploaded(item.uri)) {
            return
        }

        val capturedAt = item.dateTakenEpochMillis ?: (item.dateAddedEpochSec * 1000)
        maybeSendMonthSeparator(context, uploader, capturedAt)

        // WhatsApp / উৎস ফোল্ডার ট্যাগ — আলাদা টপিকের বদলে ক্যাপশনে স্পষ্ট
        val sourceTag = when {
            item.folderName.contains("whatsapp", ignoreCase = true) -> "📁 WhatsApp"
            item.folderName.contains("telegram", ignoreCase = true) -> "📁 Telegram"
            item.folderName.contains("messenger", ignoreCase = true) -> "📁 Messenger"
            item.folderName.contains("camera", ignoreCase = true) -> "📁 Camera"
            item.folderName.isNotBlank() -> "📁 ${item.folderName}"
            else -> ""
        }

        val localFile = copyUriToTempFile(context, item.uri, item.displayName) ?: return
        val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}"

        val result = uploader.uploadMedia(
            file = localFile,
            isVideo = item.isVideo,
            deviceModel = deviceModel,
            capturedAtEpochMillis = capturedAt,
            extraCaptionPrefix = sourceTag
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
