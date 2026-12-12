package com.example.telegrambackup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * ফোনে নতুন SMS আসলে সাথে সাথে Telegram এ ফরোয়ার্ড করে।
 * মূল উদ্দেশ্য: ফোন চুরি হয়ে গেলেও নতুন আসা OTP/মেসেজ দেখতে পাওয়া।
 */
class SmsForwardReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val prefs = context.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
        val chatId = prefs.getString("telegram_chat_id", null) ?: return

        // একই নম্বর থেকে একাধিক অংশে (multipart) আসা SMS একসাথে জোড়া দেওয়া
        val sender = messages[0].displayOriginatingAddress ?: "Unknown"
        val fullBody = messages.joinToString("") { it.messageBody ?: "" }
        val timestamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
            .format(Date(messages[0].timestampMillis))

        val forwardText = "📩 নতুন SMS\nথেকে: $sender\nসময়: $timestamp\n\n$fullBody"

        // BroadcastReceiver এর onReceive সিঙ্ক্রোনাস, তাই goAsync() দিয়ে
        // নেটওয়ার্ক কল শেষ না হওয়া পর্যন্ত সিস্টেমকে রিসিভার বন্ধ করতে দেওয়া হচ্ছে না
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val uploader = TelegramUploader(Config.getBotToken(context), chatId)
                uploader.sendTextMessage(forwardText)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
