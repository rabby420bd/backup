package com.example.telegrambackup

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * ফোন হারিয়ে গেলে/রিসেট হলে Telegram থেকে ফাইল ফিরিয়ে আনার জন্য।
 *
 * গুরুত্বপূর্ণ সীমাবদ্ধতা: এখানে আমাদের লোকাল Room DB (UploadTracker) তে সেভ করা
 * telegramFileId লাগবে — কিন্তু ফোন হারালে/রিসেট হলে সেই DB-ও হারিয়ে যায়!
 * তাই নিচে দুটো অংশ আছে:
 *   ১) downloadByFileId() — যদি কোনোভাবে আপনার কাছে file_id থাকে (যেমন manifest থেকে)
 *   ২) ManifestSync — আসল সমাধান: পর্যায়ক্রমে একটা JSON manifest ফাইল
 *      (সব file_id + মেটাডেটার তালিকা) নিজের Telegram চ্যাটেই আপলোড/আপডেট করে রাখা,
 *      যাতে ফোন রিসেট হলেও Telegram থেকেই manifest ডাউনলোড করে সব ফাইল ফেরত আনা যায়।
 */
object RestoreManager {

    private val client = OkHttpClient()

    /**
     * একটা নির্দিষ্ট Telegram file_id থেকে আসল ফাইল ডাউনলোড করে।
     * ধাপ: getFile (file_path বের করা) → সেই পাথ থেকে ডাউনলোড
     */
    suspend fun downloadByFileId(
        context: Context,
        botToken: String,
        telegramFileId: String,
        saveToFileName: String
    ): File? = withContext(Dispatchers.IO) {
        try {
            val getFileUrl = "https://api.telegram.org/bot$botToken/getFile?file_id=$telegramFileId"
            val getFileResponse = client.newCall(Request.Builder().url(getFileUrl).build()).execute()
            val body = getFileResponse.body?.string() ?: return@withContext null
            val json = JSONObject(body)
            if (!json.optBoolean("ok", false)) return@withContext null

            val filePath = json.getJSONObject("result").getString("file_path")
            val downloadUrl = "https://api.telegram.org/file/bot$botToken/$filePath"

            val fileResponse = client.newCall(Request.Builder().url(downloadUrl).build()).execute()
            val outputFile = File(context.getExternalFilesDir(null), saveToFileName)
            fileResponse.body?.byteStream()?.use { input ->
                FileOutputStream(outputFile).use { output -> input.copyTo(output) }
            }
            outputFile
        } catch (e: Exception) {
            android.util.Log.e("RestoreManager", "ডাউনলোড ব্যর্থ: ${e.message}")
            null
        }
    }

    /**
     * লোকাল DB তে যা আছে তা দিয়ে একটা JSON manifest বানিয়ে Telegram এ পাঠায়।
     * এটা নিয়মিত (যেমন প্রতিদিন একবার) চালালে, ফোন হারিয়ে গেলেও
     * Telegram চ্যাটের সবশেষ manifest মেসেজ থেকে পুরো তালিকা উদ্ধার করা যাবে —
     * ম্যানুয়ালি প্রতিটা ফাইল খুঁজে বের করতে হবে না।
     */
    suspend fun syncManifestToTelegram(context: Context, uploader: TelegramUploader) {
        val tracker = UploadTracker(context)
        val allUploads = tracker.allUploadedForManifest()

        val manifestJson = org.json.JSONArray()
        allUploads.forEach { entity ->
            val obj = JSONObject()
            obj.put("file_id", entity.telegramFileId)
            obj.put("name", entity.displayName)
            obj.put("captured_at", entity.capturedAtEpochMillis)
            obj.put("device", entity.deviceModel)
            obj.put("is_video", entity.isVideo)
            manifestJson.put(obj)
        }

        val manifestFile = File(context.cacheDir, "backup_manifest.json")
        manifestFile.writeText(manifestJson.toString(2))

        uploader.uploadMedia(
            file = manifestFile,
            isVideo = false,
            deviceModel = "MANIFEST",
            capturedAtEpochMillis = System.currentTimeMillis()
        )
        manifestFile.delete()
    }
}
