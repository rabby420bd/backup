package com.example.telegrambackup

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Telegram এর getUpdates (long polling) ব্যবহার করে মালিকের পাঠানো কমান্ড শোনে।
 * শুধুমাত্র সেটআপে দেওয়া chat_id থেকে আসা মেসেজই গ্রহণযোগ্য — অন্য কারো মেসেজ উপেক্ষা করা হয়।
 *
 * কমান্ড:
 *   /locate        — তাৎক্ষণিক লোকেশন পাঠানো
 *   /photo         — সামনের ক্যামেরা দিয়ে একটা ছবি তুলে পাঠানো
 *   /lock          — ফোন সাথে সাথে লক করে দেওয়া
 *   /wipe CONFIRM  — ফোনের সব ডেটা মুছে ফেলা (ভুলে চালু হওয়া ঠেকাতে CONFIRM বাধ্যতামূলক)
 */
class TelegramCommandPoller(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS) // long-poll timeout (৩০s) এর চেয়ে বেশি রাখা হয়েছে
        .build()

    private val prefs by lazy { context.getSharedPreferences("backup_config", Context.MODE_PRIVATE) }
    private val botToken get() = Config.getBotToken(context)
    private val authorizedChatId get() = prefs.getString("telegram_chat_id", null)

    fun startPolling(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            var offset = prefs.getLong("telegram_update_offset", 0L)
            while (isActive) {
                try {
                    val updates = fetchUpdates(offset)
                    updates?.let { array ->
                        for (i in 0 until array.length()) {
                            val update = array.getJSONObject(i)
                            offset = update.getLong("update_id") + 1
                            prefs.edit().putLong("telegram_update_offset", offset).apply()
                            handleUpdate(update)
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("TelegramCommandPoller", "পোলিং ত্রুটি: ${e.message}")
                    delay(10_000) // নেটওয়ার্ক সমস্যায় কিছুক্ষণ বিরতি দিয়ে আবার চেষ্টা
                }
            }
        }
    }

    private fun fetchUpdates(offset: Long): org.json.JSONArray? {
        val url = "https://api.telegram.org/bot$botToken/getUpdates?offset=$offset&timeout=30"
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string() ?: return null
            val json = JSONObject(bodyStr)
            if (!json.optBoolean("ok", false)) return null
            return json.getJSONArray("result")
        }
    }

    private fun handleUpdate(update: JSONObject) {
        val message = update.optJSONObject("message") ?: return
        val chat = message.optJSONObject("chat") ?: return
        val senderChatId = chat.optString("id")
        val text = message.optString("text", "").trim()

        // শুধু অনুমোদিত chat_id থেকে আসা কমান্ডই গ্রহণযোগ্য
        if (authorizedChatId.isNullOrEmpty() || senderChatId != authorizedChatId) return
        if (text.isEmpty()) return

        when {
            text.equals("/locate", ignoreCase = true) -> {
                val intent = Intent(context, LocationAlertService::class.java).apply {
                    putExtra(LocationAlertService.EXTRA_REASON, "manual_locate")
                }
                ContextCompat.startForegroundService(context, intent)
            }
            text.equals("/photo", ignoreCase = true) -> {
                val intent = Intent(context, IntruderCaptureService::class.java).apply {
                    putExtra(IntruderCaptureService.EXTRA_REASON, "manual_photo")
                    putExtra(IntruderCaptureService.EXTRA_PHOTO_COUNT, 1)
                }
                ContextCompat.startForegroundService(context, intent)
            }
            text.equals("/status", ignoreCase = true) -> {
                sendReply(StatusReporter.buildReport(context))
            }
            text.equals("/lock", ignoreCase = true) -> {
                lockDeviceNow()
            }
            text.equals("/wipe CONFIRM", ignoreCase = true) -> {
                wipeDeviceNow()
            }
            text.equals("/wipe", ignoreCase = true) -> {
                sendReply("⚠️ ডেটা মুছে ফেলা স্থায়ী এবং ফেরানো সম্ভব না। নিশ্চিত হলে পাঠান: /wipe CONFIRM")
            }
        }
    }

    private fun lockDeviceNow() {
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admin = ComponentName(context, BackupDeviceAdminReceiver::class.java)
            if (dpm.isAdminActive(admin)) {
                dpm.lockNow()
                sendReply("🔒 ফোন লক করা হয়েছে।")
            } else {
                sendReply("❌ লক করা যায়নি — Device Admin সক্রিয় নেই।")
            }
        } catch (e: Exception) {
            sendReply("❌ লক করা যায়নি: ${e.message}")
        }
    }

    private fun wipeDeviceNow() {
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admin = ComponentName(context, BackupDeviceAdminReceiver::class.java)
            if (dpm.isAdminActive(admin)) {
                sendReply("⚠️ ফোনের সব ডেটা মুছে ফেলা হচ্ছে...")
                dpm.wipeData(0)
            } else {
                sendReply("❌ ওয়াইপ করা যায়নি — Device Admin সক্রিয় নেই।")
            }
        } catch (e: Exception) {
            sendReply("❌ ওয়াইপ করা যায়নি: ${e.message}")
        }
    }

    private fun sendReply(text: String) {
        val chatId = authorizedChatId ?: return
        CoroutineScope(Dispatchers.IO).launch {
            TelegramUploader(botToken, chatId).sendTextMessage(text)
        }
    }
}
