package com.example.telegrambackup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * ⚠️ এটাও PowerOffReceiver এর মতো "best-effort" — গ্যারান্টি নেই।
 *
 * এয়ারপ্লেন মোড চালু করলে মোবাইল ডেটা/সিগন্যাল সাথে সাথে বন্ধ হয়ে যায়, কিন্তু
 * যদি তখন Wi-Fi চালু থাকে, সেই নেটওয়ার্কেই অ্যালার্ট পাঠানোর চেষ্টা হবে।
 * দুটোই বন্ধ থাকলে বার্তা পাঠানো সম্ভব হবে না (ইন্টারনেট ছাড়া Telegram এ কিছুই পাঠানো যায় না)।
 */
class AirplaneModeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_AIRPLANE_MODE_CHANGED) return

        val isTurningOn = intent.getBooleanExtra("state", false)
        if (!isTurningOn) return // বন্ধ করার সময় না, শুধু চালু করার সময়ই গুরুত্বপূর্ণ

        val alertIntent = Intent(context, LocationAlertService::class.java).apply {
            putExtra(LocationAlertService.EXTRA_REASON, "airplane_mode_on")
        }
        try {
            ContextCompat.startForegroundService(context, alertIntent)
        } catch (e: Exception) {
            android.util.Log.e("AirplaneModeReceiver", "অ্যালার্ট পাঠানো যায়নি: ${e.message}")
        }
    }
}
