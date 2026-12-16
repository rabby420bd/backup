package com.example.telegrambackup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * ইনকামিং কল + মিসড কল অ্যালার্ট।
 */
class PhoneCallReceiver : BroadcastReceiver() {

    companion object {
        private var lastState = TelephonyManager.CALL_STATE_IDLE
        private var lastNumber: String? = null
        private var wasRinging = false
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val incoming = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        val state = when (stateStr) {
            TelephonyManager.EXTRA_STATE_RINGING -> TelephonyManager.CALL_STATE_RINGING
            TelephonyManager.EXTRA_STATE_OFFHOOK -> TelephonyManager.CALL_STATE_OFFHOOK
            else -> TelephonyManager.CALL_STATE_IDLE
        }

        val time = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())

        if (state == TelephonyManager.CALL_STATE_RINGING && lastState != TelephonyManager.CALL_STATE_RINGING) {
            wasRinging = true
            val number = incoming ?: lastNumber ?: "Unknown"
            lastNumber = number
            val text = "📞 ইনকামিং কল\nনম্বর: $number\nসময়: $time"
            sendAsync(context, text)
        }

        // রিং হয়েছিল কিন্তু অফহুক হয়নি → মিসড কল
        if (state == TelephonyManager.CALL_STATE_IDLE) {
            if (wasRinging && lastState != TelephonyManager.CALL_STATE_OFFHOOK) {
                val number = lastNumber ?: incoming ?: "Unknown"
                val text = "❌ মিসড কল\nনম্বর: $number\nসময়: $time"
                sendAsync(context, text)
            }
            wasRinging = false
            lastNumber = null
        }

        lastState = state
    }

    private fun sendAsync(context: Context, text: String) {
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
