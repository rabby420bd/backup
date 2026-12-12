package com.example.telegrambackup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * ⚠️ এটা "best-effort" — গ্যারান্টি দেওয়া যায় না।
 *
 * ACTION_SHUTDOWN ব্রডকাস্ট আসে ফোন বন্ধ হওয়ার ঠিক আগ মুহূর্তে, কিন্তু সিস্টেম
 * তখন সব অ্যাপকে বন্ধ করে দেওয়ার প্রক্রিয়ায় থাকে — ক্যামেরা চালু করে ছবি তুলে
 * আপলোড করার মতো সময় (সাধারণত লাগে ২-৪ সেকেন্ড) বেশিরভাগ সময়ই পাওয়া যায় না।
 * ফোন র‍্যাপিডলি বন্ধ হয়ে গেলে এই কোড চলার আগেই প্রসেস কিল হয়ে যেতে পারে।
 *
 * এটা তাও রাখা হলো, কারণ কিছু ডিভাইসে/পরিস্থিতিতে সামান্য সময় পাওয়া যায় এবং
 * তখন এটা কাজ করতে পারে — কিন্তু এটাকে প্রধান নিরাপত্তা ব্যবস্থা হিসেবে ধরা উচিত না।
 * ভুল পাসওয়ার্ড ডিটেকশন (BackupDeviceAdminReceiver) টাই মূল, নির্ভরযোগ্য উপায়।
 */
class PowerOffReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_SHUTDOWN ||
            intent.action == "android.intent.action.QUICKBOOT_POWEROFF"
        ) {
            val captureIntent = Intent(context, IntruderCaptureService::class.java).apply {
                putExtra(IntruderCaptureService.EXTRA_REASON, "power_off_attempt")
            }
            try {
                ContextCompat.startForegroundService(context, captureIntent)
            } catch (e: Exception) {
                // শাটডাউনের মধ্যে সার্ভিস স্টার্ট ব্লক হতে পারে — করার কিছু নেই
                android.util.Log.e("PowerOffReceiver", "ক্যাপচার শুরু করা যায়নি: ${e.message}")
            }
        }
    }
}
