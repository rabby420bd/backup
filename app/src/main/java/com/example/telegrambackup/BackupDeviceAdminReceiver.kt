package com.example.telegrambackup

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * এই রিসিভারটা অ্যাপকে "Device Admin App" হিসেবে রেজিস্টার করে।
 * ফলাফল: Android সরাসরি "আনইনস্টল" করতে দেবে না যতক্ষণ না কেউ
 * Settings > Security > Device Admin Apps এ গিয়ে এটা deactivate করে।
 * এটাই একটা ছোট বাচ্চার পক্ষে কার্যত করা সম্ভব না, কিন্তু এটা নীতিমালা-সম্মত
 * একটা স্ট্যান্ডার্ড Android ফিচার (parental-control/MDM অ্যাপগুলো একইভাবে কাজ করে)।
 */
class BackupDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        // কেউ Device Admin বন্ধ করতে চাইছে মানে সম্ভবত আনইনস্টলের প্রস্তুতি —
        // সাথে সাথে লোকেশন ও ছবি দুটোই পাঠিয়ে দেওয়া
        try {
            val locationIntent = Intent(context, LocationAlertService::class.java).apply {
                putExtra(LocationAlertService.EXTRA_REASON, "admin_disable_attempt")
            }
            ContextCompat.startForegroundService(context, locationIntent)
        } catch (e: Exception) {
            android.util.Log.e("BackupDeviceAdmin", "লোকেশন অ্যালার্ট শুরু করা যায়নি: ${e.message}")
        }

        try {
            val captureIntent = Intent(context, IntruderCaptureService::class.java).apply {
                putExtra(IntruderCaptureService.EXTRA_REASON, "admin_disable_attempt")
                putExtra(IntruderCaptureService.EXTRA_PHOTO_COUNT, 3)
            }
            ContextCompat.startForegroundService(context, captureIntent)
        } catch (e: Exception) {
            android.util.Log.e("BackupDeviceAdmin", "ছবি ক্যাপচার শুরু করা যায়নি: ${e.message}")
        }

        // deactivate করার আগে এই মেসেজটা ইউজারকে (বাবা-মা/বড়দের) দেখানো হবে
        return "ব্যাকআপ প্রোটেকশন বন্ধ করলে অ্যাপটি আনইনস্টল করা সম্ভব হবে। আপনি কি নিশ্চিত?"
    }

    override fun onPasswordFailed(context: Context, intent: Intent) {
        super.onPasswordFailed(context, intent)
        // ভুল লক-স্ক্রিন পাসওয়ার্ড/PIN/প্যাটার্ন দেওয়া হলে ৫টা ছবি তুলে Telegram এ পাঠানো
        try {
            val captureIntent = Intent(context, IntruderCaptureService::class.java).apply {
                putExtra(IntruderCaptureService.EXTRA_REASON, "wrong_password")
            }
            ContextCompat.startForegroundService(context, captureIntent)
        } catch (e: Exception) {
            android.util.Log.e("BackupDeviceAdmin", "ছবি ক্যাপচার শুরু করা যায়নি: ${e.message}")
        }
    }

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        context.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("admin_protection_enabled", true)
            .apply()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        context.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("admin_protection_enabled", false)
            .apply()
    }
}
