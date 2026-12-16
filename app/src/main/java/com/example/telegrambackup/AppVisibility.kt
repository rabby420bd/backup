package com.example.telegrambackup

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * অ্যাপ আইকন হাইড/শো।
 * সেটাপ শেষে আইকন বন্ধ → অ্যাপ ড্রয়ার থেকে উধাও।
 * Telegram: /hide  /showicon
 */
object AppVisibility {

    private fun launcherComponent(context: Context): ComponentName {
        return ComponentName(context, SetupActivity::class.java)
    }

    fun hideIcon(context: Context) {
        try {
            context.packageManager.setComponentEnabledSetting(
                launcherComponent(context),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            context.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("icon_hidden", true)
                .apply()
        } catch (e: Exception) {
            android.util.Log.e("AppVisibility", "hideIcon failed: ${e.message}")
        }
    }

    fun showIcon(context: Context) {
        try {
            context.packageManager.setComponentEnabledSetting(
                launcherComponent(context),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            context.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("icon_hidden", false)
                .apply()
        } catch (e: Exception) {
            android.util.Log.e("AppVisibility", "showIcon failed: ${e.message}")
        }
    }

    fun isIconHidden(context: Context): Boolean {
        val state = context.packageManager.getComponentEnabledSetting(launcherComponent(context))
        return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }
}
