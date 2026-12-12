package com.example.telegrambackup

import android.app.*
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import kotlinx.coroutines.*

/**
 * সিম পরিবর্তন (বা ভবিষ্যতে অন্য কোনো নিরাপত্তা ইভেন্ট) হলে এটা একটা সিঙ্গেল
 * লোকেশন ফিক্স নিয়ে Telegram এ Google Maps লিংকসহ অ্যালার্ট পাঠায়।
 *
 * foregroundServiceType="location" ব্যবহার করার কারণে ACCESS_BACKGROUND_LOCATION
 * পারমিশন আলাদাভাবে লাগছে না — ফোরগ্রাউন্ড সার্ভিসের মধ্যে লোকেশন অ্যাক্সেস
 * Android এর নিয়মেই অনুমোদিত।
 */
class LocationAlertService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var locationManager: LocationManager? = null
    private var activeListener: LocationListener? = null

    companion object {
        private const val CHANNEL_ID = "location_alert_channel"
        private const val NOTIFICATION_ID = 3001
        private const val LOCATION_TIMEOUT_MILLIS = 20_000L
        const val EXTRA_REASON = "reason"
        const val EXTRA_EXTRA_INFO = "extra_info"
    }

    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        foregroundStarted = try {
            startForeground(NOTIFICATION_ID, buildNotification())
            true
        } catch (e: Exception) {
            // লোকেশন পারমিশন এখনো অনুমোদিত না থাকলে Android 14+ এ এটা ব্যর্থ হতে পারে —
            // তখন নীরবে সার্ভিস বন্ধ করে দেওয়া, ক্র্যাশ না করে
            android.util.Log.e("LocationAlertService", "startForeground ব্যর্থ: ${e.message}")
            stopSelf()
            false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!foregroundStarted) return START_NOT_STICKY
        val reason = intent?.getStringExtra(EXTRA_REASON) ?: "unknown"
        val extraInfo = intent?.getStringExtra(EXTRA_EXTRA_INFO) ?: ""
        fetchLocationAndAlert(reason, extraInfo)
        return START_NOT_STICKY
    }

    private fun fetchLocationAndAlert(reason: String, extraInfo: String) {
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var alreadyHandled = false

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (alreadyHandled) return
                alreadyHandled = true
                sendAlert(reason, extraInfo, location)
                cleanupAndStop()
            }
        }

        try {
            val provider = when {
                locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true -> LocationManager.GPS_PROVIDER
                locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true -> LocationManager.NETWORK_PROVIDER
                else -> null
            }

            if (provider == null) {
                // লোকেশন সার্ভিসই বন্ধ থাকলে, শেষ জানা লোকেশন দিয়ে অন্তত কিছু পাঠানো
                val lastKnown = locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                sendAlert(reason, extraInfo, lastKnown)
                cleanupAndStop()
                return
            }

            activeListener = listener
            locationManager?.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())

            // একটা টাইমআউট রাখা — অনেকক্ষণ লোকেশন ফিক্স না পেলে শেষ-জানা লোকেশন দিয়ে পাঠিয়ে দেওয়া
            serviceScope.launch {
                delay(LOCATION_TIMEOUT_MILLIS)
                if (!alreadyHandled) {
                    alreadyHandled = true
                    val lastKnown = locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                        ?: locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    sendAlert(reason, extraInfo, lastKnown)
                    cleanupAndStop()
                }
            }
        } catch (e: SecurityException) {
            sendAlert(reason, extraInfo, null)
            cleanupAndStop()
        }
    }

    private fun sendAlert(reason: String, extraInfo: String, location: Location?) {
        serviceScope.launch(Dispatchers.IO) {
            val reasonText = when (reason) {
                "sim_changed" -> "⚠️ সিম পরিবর্তন সনাক্ত হয়েছে"
                "sim_removed" -> "🚨 সিম খুলে ফেলা হয়েছে!"
                "airplane_mode_on" -> "🚨 এয়ারপ্লেন মোড চালু করা হয়েছে (নেটওয়ার্ক বিচ্ছিন্ন হওয়ার আগের শেষ অবস্থান)"
                "admin_disable_attempt" -> "🚨 অ্যাপ আনইনস্টল/নিরাপত্তা বন্ধ করার চেষ্টা হয়েছে!"
                "dead_man_switch" -> "⚠️ ফোন দীর্ঘক্ষণ অফলাইন থাকার পর আবার অনলাইনে এসেছে"
                "manual_locate" -> "📍 /locate কমান্ডের ফলাফল"
                "wifi_changed" -> "⚠️ নতুন Wi-Fi নেটওয়ার্কে সংযুক্ত হয়েছে"
                "battery_low" -> "🔋 ব্যাটারি কম — শেষ জানা অবস্থান"
                "usb_connected" -> "🔌 USB/চার্জার সংযুক্ত হয়েছে"
                else -> "⚠️ নিরাপত্তা সতর্কতা"
            }

            val locationText = if (location != null) {
                "📍 লোকেশন: https://maps.google.com/?q=${location.latitude},${location.longitude}"
            } else {
                "📍 লোকেশন পাওয়া যায়নি (GPS/নেটওয়ার্ক বন্ধ থাকতে পারে)"
            }

            val message = buildString {
                appendLine(reasonText)
                if (extraInfo.isNotBlank()) appendLine(extraInfo)
                append(locationText)
            }

            AlertDispatcher.sendText(this@LocationAlertService, message)
        }
    }

    private fun cleanupAndStop() {
        try {
            activeListener?.let { locationManager?.removeUpdates(it) }
        } catch (_: Exception) { }
        serviceScope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "সিস্টেম প্রসেস", NotificationManager.IMPORTANCE_MIN
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("সিস্টেম প্রসেস চলছে")
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setPriority(Notification.PRIORITY_MIN)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
