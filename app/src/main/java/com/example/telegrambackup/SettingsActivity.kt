
package com.example.telegrambackup

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        // Network
        openSetting(R.id.internet, Settings.ACTION_WIFI_SETTINGS)
        openSetting(R.id.mobileNetwork, Settings.ACTION_NETWORK_OPERATOR_SETTINGS)

        // Connected devices
        openSetting(R.id.bluetooth, Settings.ACTION_BLUETOOTH_SETTINGS)

        // Apps
        openSetting(
            R.id.appInfo,
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        )

        openSetting(
            R.id.defaultApps,
            Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS
        )

        openSetting(
            R.id.appPermissions,
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        )

        // Notifications
        openSetting(
            R.id.notifications,
            Settings.ACTION_APP_NOTIFICATION_SETTINGS
        ) {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }

        if (Build.VERSION.SDK_INT >= 29) {
            openSetting(
                R.id.notificationHistory,
                Settings.ACTION_NOTIFICATION_HISTORY
            )
        }

        // Battery & Storage
        openSetting(
            R.id.battery,
            Settings.ACTION_BATTERY_SAVER_SETTINGS
        )

        openSetting(
            R.id.storage,
            Settings.ACTION_INTERNAL_STORAGE_SETTINGS
        )

        // Privacy & Security
        openSetting(
            R.id.permissionManager,
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        )

        openSetting(
            R.id.privacyDashboard,
            Settings.ACTION_PRIVACY_SETTINGS
        )

        openSetting(
            R.id.security,
            Settings.ACTION_SECURITY_SETTINGS
        )

        // Display
        openSetting(
            R.id.display,
            Settings.ACTION_DISPLAY_SETTINGS
        )

        // System
        openSetting(
            R.id.languages,
            Settings.ACTION_LOCALE_SETTINGS
        )

        openSetting(
            R.id.dateTime,
            Settings.ACTION_DATE_SETTINGS
        )

        if (Build.VERSION.SDK_INT >= 23) {
            openSetting(
                R.id.systemUpdate,
                Settings.ACTION_SYSTEM_UPDATE_SETTINGS
            )
        }

        openSetting(
            R.id.aboutPhone,
            Settings.ACTION_DEVICE_INFO_SETTINGS
        )
    }

    private fun openSetting(
        id: Int,
        action: String,
        uri: Uri? = null,
        extras: Intent.() -> Unit = {}
    ) {
        findViewById<TextView>(id).setOnClickListener {

            try {
                val intent = Intent(action)

                if (uri != null) {
                    intent.data = uri
                }

                intent.extras()

                if (intent.resolveActivity(packageManager) != null) {
                    startActivity(intent)
                } else {
                    openGeneralSettings()
                }

            } catch (e: Exception) {
                openGeneralSettings()
            }
        }
    }

    private fun openGeneralSettings() {
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Setting is not available on this device",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
