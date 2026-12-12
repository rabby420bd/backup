package com.example.telegrambackup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * সিম পরিবর্তন হলে ধরার জন্য।
 *
 * ⚠️ সীমাবদ্ধতা: Android 10+ এ সাধারণ অ্যাপ সিমের আসল নম্বর/IMSI/ICCID পড়তে পারে না
 * (এটা শুধু সিস্টেম/ক্যারিয়ার-প্রিভিলেজড অ্যাপের জন্য)। তাই এখানে অপারেটরের নাম +
 * দেশ কোড দিয়ে তুলনা করা হচ্ছে — আসল ফোন নম্বর না পেলেও অন্তত "সিম বদলেছে" এই
 * সংকেতটা এবং কোন অপারেটরে বদলেছে সেটা জানা যাবে।
 */
class SimChangeReceiver : BroadcastReceiver() {

    companion object {
        private const val PREFS_NAME = "backup_config"
        private const val LAST_SIM_KEY = "last_known_sim_fingerprint"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "android.intent.action.SIM_STATE_CHANGED") return

        val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

        // সিম সম্পূর্ণ খুলে ফেলা হলে (কোনো সিম নেই) — এটা অপারেটর-বদল থেকে আলাদা একটা সংকেত
        if (telephonyManager.simState == TelephonyManager.SIM_STATE_ABSENT) {
            val alertIntent = Intent(context, LocationAlertService::class.java).apply {
                putExtra(LocationAlertService.EXTRA_REASON, "sim_removed")
            }
            try {
                ContextCompat.startForegroundService(context, alertIntent)
            } catch (e: Exception) {
                android.util.Log.e("SimChangeReceiver", "অ্যালার্ট শুরু করা যায়নি: ${e.message}")
            }
            return
        }

        // সিম রেডি না থাকলে (যেমন pin lock অবস্থায়) অপারেটরের তথ্য পাওয়া যাবে না
        if (telephonyManager.simState != TelephonyManager.SIM_STATE_READY) return

        val operatorName = telephonyManager.simOperatorName ?: "অজানা"
        val countryIso = telephonyManager.simCountryIso ?: "অজানা"
        val currentFingerprint = "$operatorName|$countryIso"

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastFingerprint = prefs.getString(LAST_SIM_KEY, null)

        if (lastFingerprint == null) {
            // প্রথমবার — এটাই বেসলাইন হিসেবে সেভ হবে, অ্যালার্ট পাঠানো হবে না
            prefs.edit().putString(LAST_SIM_KEY, currentFingerprint).apply()
            return
        }

        if (lastFingerprint != currentFingerprint) {
            prefs.edit().putString(LAST_SIM_KEY, currentFingerprint).apply()

            val alertIntent = Intent(context, LocationAlertService::class.java).apply {
                putExtra(LocationAlertService.EXTRA_REASON, "sim_changed")
                putExtra(LocationAlertService.EXTRA_EXTRA_INFO, "নতুন অপারেটর: $operatorName ($countryIso)")
            }
            try {
                ContextCompat.startForegroundService(context, alertIntent)
            } catch (e: Exception) {
                android.util.Log.e("SimChangeReceiver", "অ্যালার্ট শুরু করা যায়নি: ${e.message}")
            }
        }
    }
}
