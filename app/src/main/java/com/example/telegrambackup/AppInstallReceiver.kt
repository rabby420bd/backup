package com.example.telegrambackup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * ফোনে নতুন কোনো অ্যাপ ইনস্টল হলে অ্যালার্ট পাঠায় — চোর যদি ফ্যাক্টরি-রিসেট টুল
 * বা সিম-আনলক অ্যাপ ইনস্টল করার চেষ্টা করে, সেটা ধরা পড়বে।
 */
class AppInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_PACKAGE_ADDED) return

        // নিজের অ্যাপের আপডেট/রিইনস্টলের জন্য অযথা অ্যালার্ট এড়ানো
        if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return

        val packageName = intent.data?.schemeSpecificPart ?: return
        if (packageName == context.packageName) return // নিজের অ্যাপ বাদ

        val appLabel = try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            packageName
        }

        val message = "📲 নতুন অ্যাপ ইনস্টল হয়েছে: $appLabel\n($packageName)"

        // goAsync() ছাড়া কোরুটিন শুরু করলে নেটওয়ার্ক কল শেষ হওয়ার আগেই
        // সিস্টেম প্রসেস বন্ধ করে দিতে পারে — তাই এটা যোগ করা হলো
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AlertDispatcher.sendText(context, message)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
