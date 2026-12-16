package com.example.telegrambackup

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

/**
 * ইউজার-ইনস্টল করা অ্যাপের তালিকা — /apps কমান্ড।
 */
object InstalledAppsReporter {

    fun buildReport(context: Context): String {
        val pm = context.packageManager
        val packages = try {
            pm.getInstalledApplications(PackageManager.GET_META_DATA)
        } catch (e: Exception) {
            return "❌ অ্যাপ তালিকা পাওয়া যায়নি: ${e.message}"
        }

        val userApps = packages
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
            .mapNotNull { info ->
                try {
                    val label = pm.getApplicationLabel(info).toString()
                    label to info.packageName
                } catch (_: Exception) {
                    null
                }
            }
            .sortedBy { it.first.lowercase() }

        if (userApps.isEmpty()) return "📱 ইউজার অ্যাপ পাওয়া যায়নি।"

        val sb = StringBuilder("📱 ইনস্টল করা অ্যাপ (${userApps.size}):\n\n")
        userApps.forEachIndexed { i, (name, pkg) ->
            sb.appendLine("${i + 1}. $name")
            sb.appendLine("   `$pkg`")
        }
        // Telegram মেসেজ লম্বা হলে কেটে দেওয়া
        val text = sb.toString()
        return if (text.length > 4000) text.take(3900) + "\n…(আরও আছে)" else text
    }
}
