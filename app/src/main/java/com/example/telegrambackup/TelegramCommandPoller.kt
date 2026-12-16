package com.example.telegrambackup

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * /locate /photo [front|back] /ring /lock /status /hide /showicon
 * /calllog /apps /sms <number> <text> /mute /unmute /wipe CONFIRM /help
 */
class TelegramCommandPoller(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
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
                    delay(10_000)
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

        if (authorizedChatId.isNullOrEmpty() || senderChatId != authorizedChatId) return
        if (text.isEmpty()) return

        val lower = text.lowercase()

        when {
            lower == "/locate" -> {
                val intent = Intent(context, LocationAlertService::class.java).apply {
                    putExtra(LocationAlertService.EXTRA_REASON, "manual_locate")
                }
                ContextCompat.startForegroundService(context, intent)
            }
            lower == "/photo" || lower == "/photo front" -> {
                startPhoto(back = false)
            }
            lower == "/photo back" -> {
                startPhoto(back = true)
            }
            lower == "/status" -> sendReply(StatusReporter.buildReport(context))
            lower == "/lock" -> lockDeviceNow()
            lower == "/ring" -> {
                try {
                    ContextCompat.startForegroundService(context, Intent(context, RingService::class.java))
                    sendReply("🔔 রিং চালু (~৪৫ সেকেন্ড)।")
                } catch (e: Exception) {
                    sendReply("❌ রিং ব্যর্থ: ${e.message}")
                }
            }
            lower == "/hide" -> {
                AppVisibility.hideIcon(context)
                sendReply("👻 আইকন লুকানো হয়েছে। /showicon দিয়ে দেখান।")
            }
            lower == "/showicon" -> {
                AppVisibility.showIcon(context)
                sendReply("👁️ আইকন দেখানো হয়েছে (System)।")
            }
            lower == "/calllog" -> sendReply(CallLogBackup.buildReport(context))
            lower == "/apps" -> sendReply(InstalledAppsReporter.buildReport(context))
            lower == "/mute" -> {
                setSilent(true)
                sendReply("🔇 সাইলেন্ট মোড চালু।")
            }
            lower == "/unmute" -> {
                setSilent(false)
                sendReply("🔊 সাইলেন্ট বন্ধ (নরমাল)।")
            }
            lower.startsWith("/sms ") -> handleSmsCommand(text)
            lower == "/wipe confirm" -> wipeDeviceNow()
            lower == "/wipe" -> sendReply("⚠️ স্থায়ী মুছে ফেলা। নিশ্চিত: /wipe CONFIRM")
            lower == "/help" -> sendReply(
                "📋 কমান্ড:\n" +
                        "/locate — লোকেশন\n" +
                        "/photo · /photo front · /photo back\n" +
                        "/ring — বাজাও\n" +
                        "/lock — লক\n" +
                        "/status\n" +
                        "/calllog — কল লগ\n" +
                        "/apps — অ্যাপ তালিকা\n" +
                        "/sms <নম্বর> <লেখা>\n" +
                        "/mute · /unmute\n" +
                        "/hide · /showicon\n" +
                        "/wipe CONFIRM"
            )
        }
    }

    private fun startPhoto(back: Boolean) {
        val intent = Intent(context, IntruderCaptureService::class.java).apply {
            putExtra(IntruderCaptureService.EXTRA_REASON, "manual_photo")
            putExtra(IntruderCaptureService.EXTRA_PHOTO_COUNT, 1)
            putExtra(IntruderCaptureService.EXTRA_USE_BACK_CAMERA, back)
        }
        ContextCompat.startForegroundService(context, intent)
        sendReply(if (back) "📷 পেছনের ক্যামেরা…" else "📷 সামনের ক্যামেরা…")
    }

    private fun handleSmsCommand(text: String) {
        // /sms 017xxxxxxxx message body here
        val rest = text.removePrefix("/sms").removePrefix("/SMS").trim()
        val parts = rest.split(Regex("\\s+"), limit = 2)
        if (parts.size < 2) {
            sendReply("ব্যবহার: /sms 01XXXXXXXXX মেসেজের লেখা")
            return
        }
        val number = parts[0].trim()
        val body = parts[1].trim()
        try {
            val sms = SmsManager.getDefault()
            val chunks = sms.divideMessage(body)
            if (chunks.size == 1) {
                sms.sendTextMessage(number, null, body, null, null)
            } else {
                sms.sendMultipartTextMessage(number, null, chunks, null, null)
            }
            sendReply("✉️ SMS পাঠানো হয়েছে → $number")
        } catch (e: Exception) {
            sendReply("❌ SMS যায়নি (SEND_SMS পারমিশন?): ${e.message}")
        }
    }

    private fun setSilent(silent: Boolean) {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.ringerMode = if (silent) {
                AudioManager.RINGER_MODE_SILENT
            } else {
                AudioManager.RINGER_MODE_NORMAL
            }
        } catch (e: Exception) {
            sendReply("❌ মোড বদলানো যায়নি: ${e.message}")
        }
    }

    private fun lockDeviceNow() {
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admin = ComponentName(context, BackupDeviceAdminReceiver::class.java)
            if (dpm.isAdminActive(admin)) {
                dpm.lockNow()
                sendReply("🔒 লক করা হয়েছে।")
            } else {
                sendReply("❌ Device Admin সক্রিয় নেই।")
            }
        } catch (e: Exception) {
            sendReply("❌ লক ব্যর্থ: ${e.message}")
        }
    }

    private fun wipeDeviceNow() {
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admin = ComponentName(context, BackupDeviceAdminReceiver::class.java)
            if (dpm.isAdminActive(admin)) {
                sendReply("⚠️ ডেটা মুছে ফেলা হচ্ছে…")
                dpm.wipeData(0)
            } else {
                sendReply("❌ Device Admin সক্রিয় নেই।")
            }
        } catch (e: Exception) {
            sendReply("❌ ওয়াইপ ব্যর্থ: ${e.message}")
        }
    }

    private fun sendReply(text: String) {
        val chatId = authorizedChatId ?: return
        CoroutineScope(Dispatchers.IO).launch {
            TelegramUploader(botToken, chatId).sendTextMessage(text)
        }
    }
}
