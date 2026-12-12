package com.example.telegrambackup

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Telegram Bot API দিয়ে ফাইল আপলোড করার ক্লাস।
 *
 * botToken: BotFather থেকে পাওয়া টোকেন
 * chatId: ব্যবহারকারীর নিজের Telegram ID (app setup এ নেওয়া)
 */
class TelegramUploader(
    private val botToken: String,
    private val chatId: String
) {
    companion object {
        private const val TAG = "TelegramUploader"
        // Telegram Bot API তে একটা সিঙ্গেল ফাইলের লিমিট ৫০ MB (sendDocument/sendPhoto দিয়ে)
        private const val MAX_FILE_SIZE_BYTES = 50L * 1024 * 1024
        private const val MAX_RETRIES = 3
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)   // বড় ফাইল আপলোডের জন্য বেশি সময়
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    sealed class UploadResult {
        data class Success(val telegramFileId: String, val messageId: Long) : UploadResult()
        data class Failure(val reason: String, val tooLarge: Boolean = false) : UploadResult()
    }

    /**
     * একটা মিডিয়া ফাইল Telegram এ আপলোড করে।
     * মেটাডেটা (ডিভাইস মডেল, ক্যাপচার তারিখ) caption হিসেবে যুক্ত হয়।
     */
    suspend fun uploadMedia(
        file: File,
        isVideo: Boolean,
        deviceModel: String,
        capturedAtEpochMillis: Long
    ): UploadResult = withContext(Dispatchers.IO) {

        if (!file.exists()) {
            return@withContext UploadResult.Failure("ফাইল খুঁজে পাওয়া যায়নি: ${file.path}")
        }

        if (file.length() > MAX_FILE_SIZE_BYTES) {
            // ৫০MB এর বেশি হলে sendDocument দিয়েও পাঠানো যাবে না (bot API limit)।
            // এক্ষেত্রে local Bot API server সেটআপ করতে হবে (২GB পর্যন্ত সাপোর্ট করে)।
            return@withContext UploadResult.Failure(
                "ফাইল সাইজ লিমিট ছাড়িয়ে গেছে (${file.length() / 1024 / 1024}MB)",
                tooLarge = true
            )
        }

        val caption = buildCaption(deviceModel, capturedAtEpochMillis)
        val method = if (isVideo) "sendDocument" else "sendPhoto"
        // ছবি হলেও sendDocument ব্যবহার করলে Telegram কম্প্রেস করবে না — মূল কোয়ালিটি বজায় থাকবে।
        // যদি কম্প্রেশন কোনো সমস্যা না হয়, "sendPhoto" ব্যবহার করলে প্রিভিউ ভালো দেখাবে।

        var lastError = ""
        repeat(MAX_RETRIES) { attempt ->
            val result = trySendOnce(file, method, caption)
            when (result) {
                is UploadResult.Success -> return@withContext result
                is UploadResult.Failure -> {
                    lastError = result.reason
                    Log.w(TAG, "Attempt ${attempt + 1} failed for ${file.name}: $lastError")
                    if (attempt < MAX_RETRIES - 1) {
                        Thread.sleep(2000L * (attempt + 1)) // ব্যাকঅফ
                    }
                }
            }
        }
        UploadResult.Failure("সব রিট্রাই ব্যর্থ: $lastError")
    }

    private fun trySendOnce(file: File, method: String, caption: String): UploadResult {
        val mediaType = if (method == "sendPhoto") "image/*" else "application/octet-stream"
        val fieldName = if (method == "sendPhoto") "photo" else "document"

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
            .addFormDataPart("caption", caption)
            .addFormDataPart(
                fieldName,
                file.name,
                file.asRequestBody(mediaType.toMediaTypeOrNull())
            )
            .build()

        val request = Request.Builder()
            .url("https://api.telegram.org/bot$botToken/$method")
            .post(requestBody)
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return UploadResult.Failure("HTTP ${response.code}: $bodyStr")
                }
                val json = JSONObject(bodyStr)
                if (!json.optBoolean("ok", false)) {
                    return UploadResult.Failure(json.optString("description", "অজানা ত্রুটি"))
                }
                val result = json.getJSONObject("result")
                val messageId = result.getLong("message_id")

                // পাঠানো ফাইলের Telegram file_id বের করা (পরে দরকার হলে রি-ডাউনলোডের জন্য)
                val fileId = extractFileId(result)
                UploadResult.Success(fileId, messageId)
            }
        } catch (e: Exception) {
            UploadResult.Failure("নেটওয়ার্ক ত্রুটি: ${e.message}")
        }
    }

    private fun extractFileId(result: JSONObject): String {
        return when {
            result.has("document") -> result.getJSONObject("document").getString("file_id")
            result.has("photo") -> {
                // photo হলে একাধিক সাইজ আসে, সবচেয়ে বড়টা নেওয়া হয়
                val photos = result.getJSONArray("photo")
                photos.getJSONObject(photos.length() - 1).getString("file_id")
            }
            else -> ""
        }
    }

    /**
     * কল রেকর্ডিং (.m4a) ফাইল আপলোড করার জন্য — আলাদা মেথড কারণ caption
     * এখানে কলার নম্বর/সময়কাল দিয়ে আগে থেকেই তৈরি করা থাকে, buildCaption() লাগে না।
     */
    suspend fun uploadAudio(file: File, caption: String): UploadResult = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) {
            return@withContext UploadResult.Failure("ফাইল খালি বা পাওয়া যায়নি")
        }
        if (file.length() > MAX_FILE_SIZE_BYTES) {
            return@withContext UploadResult.Failure("ফাইল সাইজ লিমিট ছাড়িয়ে গেছে", tooLarge = true)
        }

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
            .addFormDataPart("caption", caption)
            .addFormDataPart("audio", file.name, file.asRequestBody("audio/mp4".toMediaTypeOrNull()))
            .build()

        val request = Request.Builder()
            .url("https://api.telegram.org/bot$botToken/sendAudio")
            .post(requestBody)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (!response.isSuccessful) return@withContext UploadResult.Failure("HTTP ${response.code}: $bodyStr")
                val json = JSONObject(bodyStr)
                if (!json.optBoolean("ok", false)) {
                    return@withContext UploadResult.Failure(json.optString("description", "অজানা ত্রুটি"))
                }
                val result = json.getJSONObject("result")
                val messageId = result.getLong("message_id")
                val fileId = result.getJSONObject("audio").getString("file_id")
                UploadResult.Success(fileId, messageId)
            }
        } catch (e: Exception) {
            UploadResult.Failure("নেটওয়ার্ক ত্রুটি: ${e.message}")
        }
    }

    /**
     * শুধু টেক্সট মেসেজ পাঠানোর জন্য — মাস-সেপারেটরের মতো দরকারে ব্যবহৃত হবে।
     */
    suspend fun sendTextMessage(text: String): UploadResult = withContext(Dispatchers.IO) {
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
            .addFormDataPart("text", text)
            .build()

        val request = Request.Builder()
            .url("https://api.telegram.org/bot$botToken/sendMessage")
            .post(requestBody)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (!response.isSuccessful) return@withContext UploadResult.Failure("HTTP ${response.code}: $bodyStr")
                val json = JSONObject(bodyStr)
                if (!json.optBoolean("ok", false)) {
                    return@withContext UploadResult.Failure(json.optString("description", "অজানা ত্রুটি"))
                }
                val messageId = json.getJSONObject("result").getLong("message_id")
                UploadResult.Success("", messageId)
            }
        } catch (e: Exception) {
            UploadResult.Failure("নেটওয়ার্ক ত্রুটি: ${e.message}")
        }
    }

    private fun buildCaption(deviceModel: String, capturedAtEpochMillis: Long): String {
        val sdf = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault())
        val dateStr = sdf.format(java.util.Date(capturedAtEpochMillis))
        return "📱 ডিভাইস: $deviceModel\n🕒 তোলার সময়: $dateStr"
    }
}
