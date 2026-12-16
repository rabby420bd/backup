package com.example.telegrambackup

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast

/** Visible, app-owned settings screen. */
class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        bindSetting(R.id.internet, Settings.ACTION_WIFI_SETTINGS)
        bindSetting(R.id.mobileNetwork, Settings.ACTION_NETWORK_OPERATOR_SETTINGS)
        bindSetting(R.id.bluetooth, Settings.ACTION_BLUETOOTH_SETTINGS)

        val appDetails = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        )
        bindIntent(R.id.appInfo, appDetails)
        bindSetting(R.id.defaultApps, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        bindIntent(R.id.appPermissions, appDetails)

        bindIntent(
            R.id.notifications,
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(
                Settings.EXTRA_APP_PACKAGE,
                packageName
            )
        )

        bindSetting(R.id.battery, Settings.ACTION_BATTERY_SAVER_SETTINGS)
        bindSetting(R.id.storage, Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
        bindIntent(R.id.permissionManager, appDetails)
        bindSetting(R.id.privacyDashboard, Settings.ACTION_PRIVACY_SETTINGS)
        bindSetting(R.id.security, Settings.ACTION_SECURITY_SETTINGS)
        bindSetting(R.id.display, Settings.ACTION_DISPLAY_SETTINGS)
        bindSetting(R.id.languages, Settings.ACTION_LOCALE_SETTINGS)
        bindSetting(R.id.dateTime, Settings.ACTION_DATE_SETTINGS)
        bindSetting(R.id.aboutPhone, Settings.ACTION_DEVICE_INFO_SETTINGS)

        // Some Android versions/OEMs do not expose a notification-history screen.
        findViewById<TextView>(R.id.notificationHistory).setOnClickListener {
            openSettingOrFallback(
                Intent("android.settings.NOTIFICATION_HISTORY")
            )
        }

        // System-update settings are vendor-specific; use a guarded action string.
        findViewById<TextView>(R.id.systemUpdate).setOnClickListener {
            openSettingOrFallback(Intent("android.settings.SYSTEM_UPDATE_SETTINGS"))
        }
    }

    private fun bindSetting(viewId: Int, action: String) {
        bindIntent(viewId, Intent(action))
    }

    private fun bindIntent(viewId: Int, intent: Intent) {
        findViewById<TextView>(viewId).setOnClickListener {
            openSettingOrFallback(Intent(intent))
        }
    }

    private fun openSettingOrFallback(intent: Intent) {
        try {
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            } else {
                Toast.makeText(
                    this,
                    "এই সেটিংসটি আপনার ডিভাইসে পাওয়া যায়নি।",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (_: Exception) {
            Toast.makeText(
                this,
                "সেটিংস খুলতে সমস্যা হয়েছে।",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
