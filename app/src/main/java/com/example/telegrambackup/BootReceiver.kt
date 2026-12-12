package com.example.telegrambackup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = context.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
            val chatId = prefs.getString("telegram_chat_id", null)
            if (!chatId.isNullOrEmpty()) {
                val serviceIntent = Intent(context, BackupService::class.java)
                ContextCompat.startForegroundService(context, serviceIntent)
            }
        }
    }
}
