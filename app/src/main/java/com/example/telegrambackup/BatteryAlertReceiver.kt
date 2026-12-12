package com.example.telegrambackup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * Android নিজে থেকেই ব্যাটারি ক্রিটিক্যাল লেভেলে (সাধারণত ~১৫%) পৌঁছালে
 * ACTION_BATTERY_LOW ব্রডকাস্ট পাঠায় — সেটা ধরে লোকেশনসহ একটা সতর্কবার্তা
 * পাঠানো হচ্ছে, যাতে ফোন বন্ধ হয়ে যাওয়ার আগে শেষ অবস্থানটা জানা থাকে।
 */
class BatteryAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BATTERY_LOW) return

        val alertIntent = Intent(context, LocationAlertService::class.java).apply {
            putExtra(LocationAlertService.EXTRA_REASON, "battery_low")
        }
        try {
            ContextCompat.startForegroundService(context, alertIntent)
        } catch (e: Exception) {
            android.util.Log.e("BatteryAlertReceiver", "অ্যালার্ট শুরু করা যায়নি: ${e.message}")
        }
    }
}
