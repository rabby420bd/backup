package com.example.telegrambackup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * ফোন USB তে সংযুক্ত হলে একটা সতর্কবার্তা পাঠায় — কেউ ডেটা বের করার চেষ্টা
 * করতে পারে এমন পরিস্থিতিতে সতর্ক হওয়ার জন্য। সাধারণ চার্জিংও ধরবে —
 * তাই বারবার চার্জ দিলে প্রতিবারই বার্তা আসবে, এটা মাথায় রাখবেন।
 */
class UsbConnectReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_POWER_CONNECTED) return

        val alertIntent = Intent(context, LocationAlertService::class.java).apply {
            putExtra(LocationAlertService.EXTRA_REASON, "usb_connected")
        }
        try {
            ContextCompat.startForegroundService(context, alertIntent)
        } catch (e: Exception) {
            android.util.Log.e("UsbConnectReceiver", "অ্যালার্ট শুরু করা যায়নি: ${e.message}")
        }
    }
}
