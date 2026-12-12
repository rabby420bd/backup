package com.example.telegrambackup

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.SystemClock

object StatusReporter {

    fun buildReport(context: Context): String {
        return buildString {
            appendLine("📊 ফোনের অবস্থা")
            appendLine("🔋 ব্যাটারি: ${getBatteryPercent(context)}%")
            appendLine("🌐 নেটওয়ার্ক: ${getNetworkType(context)}")
            appendLine("⏱️ চালু আছে: ${getUptimeText()}")
            append(getLastLocationText(context))
        }
    }

    private fun getBatteryPercent(context: Context): Int {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryStatus = context.registerReceiver(null, filter)
        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100 / scale) else -1
    }

    private fun getNetworkType(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return "সংযুক্ত নেই"
        val capabilities = cm.getNetworkCapabilities(network) ?: return "সংযুক্ত নেই"
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "মোবাইল ডেটা"
            else -> "অন্যান্য"
        }
    }

    private fun getUptimeText(): String {
        val uptimeMillis = SystemClock.elapsedRealtime()
        val hours = uptimeMillis / (1000 * 60 * 60)
        val minutes = (uptimeMillis / (1000 * 60)) % 60
        return "${hours} ঘণ্টা ${minutes} মিনিট"
    }

    private fun getLastLocationText(context: Context): String {
        return try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val location = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (location != null) {
                "📍 শেষ জানা লোকেশন: https://maps.google.com/?q=${location.latitude},${location.longitude}"
            } else {
                "📍 লোকেশন পাওয়া যায়নি"
            }
        } catch (e: SecurityException) {
            "📍 লোকেশন পারমিশন নেই"
        }
    }
}
