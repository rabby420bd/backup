package com.example.telegrambackup

import android.content.Context
import java.io.File

/**
 * নিরাপত্তা-সংক্রান্ত অ্যালার্ট (লোকেশন, ইন্ট্রুডার ছবি, সিম/Wi-Fi বদল, ইত্যাদি)
 * প্রাইমারি Telegram ID ছাড়াও, সেট করা থাকলে সেকেন্ডারি ID তেও পাঠায়।
 *
 * নিয়মিত ছবি ব্যাকআপ (UploadPipeline) ইচ্ছাকৃতভাবে এই ডিসপ্যাচার ব্যবহার করে না —
 * সেটা শুধু প্রাইমারি ID তেই যায়, যাতে দুই জায়গায় একই গ্যালারির সব ছবি না যায়।
 */
object AlertDispatcher {

    private fun getRecipientChatIds(context: Context): List<String> {
        val prefs = context.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
        val primary = prefs.getString("telegram_chat_id", null)
        val secondary = prefs.getString("secondary_telegram_chat_id", null)
        return listOfNotNull(primary, secondary?.takeIf { it.isNotBlank() })
    }

    suspend fun sendText(context: Context, text: String) {
        getRecipientChatIds(context).forEach { chatId ->
            TelegramUploader(Config.getBotToken(context), chatId).sendTextMessage(text)
        }
    }

    suspend fun sendPhoto(context: Context, file: File, captionLabel: String, capturedAtMillis: Long) {
        getRecipientChatIds(context).forEach { chatId ->
            TelegramUploader(Config.getBotToken(context), chatId).uploadMedia(
                file = file,
                isVideo = false,
                deviceModel = captionLabel,
                capturedAtEpochMillis = capturedAtMillis
            )
        }
    }
}
