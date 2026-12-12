package com.example.telegrambackup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat

/**
 * সিমের মতোই — নতুন Wi-Fi নেটওয়ার্কে কানেক্ট হলে সেটা ধরা, SSID টা Telegram এ পাঠানো
 * (কোন এলাকায়/বাসায় আছে বোঝার বাড়তি সংকেত হিসেবে)।
 */
class WifiChangeReceiver : BroadcastReceiver() {

    companion object {
        private const val PREFS_NAME = "backup_config"
        private const val LAST_SSID_KEY = "last_known_wifi_ssid"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WifiManager.NETWORK_STATE_CHANGED_ACTION) return

        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return
        val currentSsid = try {
            wifiManager.connectionInfo?.ssid?.trim('"') // ssid কোটেশন মার্ক দিয়ে আসে, সেটা বাদ দেওয়া
        } catch (e: Exception) {
            null
        }

        if (currentSsid.isNullOrEmpty() || currentSsid == "<unknown ssid>") return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSsid = prefs.getString(LAST_SSID_KEY, null)

        if (lastSsid != currentSsid) {
            prefs.edit().putString(LAST_SSID_KEY, currentSsid).apply()

            // প্রথমবার (বেসলাইন) হলে অ্যালার্ট না পাঠানো, শুধু সেভ করে রাখা
            if (lastSsid == null) return

            val alertIntent = Intent(context, LocationAlertService::class.java).apply {
                putExtra(LocationAlertService.EXTRA_REASON, "wifi_changed")
                putExtra(LocationAlertService.EXTRA_EXTRA_INFO, "Wi-Fi নেটওয়ার্ক: $currentSsid")
            }
            ContextCompat.startForegroundService(context, alertIntent)
        }
    }
}
