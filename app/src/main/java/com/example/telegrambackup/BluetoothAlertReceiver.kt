package com.example.telegrambackup

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * নতুন Bluetooth ডিভাইস কানেক্ট হলে Telegram এ অ্যালার্ট।
 */
class BluetoothAlertReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return

        val device = if (android.os.Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        } ?: return

        val name = try {
            device.name ?: "Unknown"
        } catch (_: SecurityException) {
            "Unknown"
        }
        val address = try {
            device.address ?: ""
        } catch (_: SecurityException) {
            ""
        }

        val text = "🔵 Bluetooth কানেক্ট\nডিভাইস: $name\nঠিকানা: $address"

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AlertDispatcher.sendText(context, text)
            } finally {
                pending.finish()
            }
        }
    }
}
