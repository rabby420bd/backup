package com.example.telegrambackup

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.*

/**
 * কল লগ পড়ে টেক্সট রিপোর্ট বানায় — /calllog কমান্ডে ব্যবহার।
 */
object CallLogBackup {

    fun buildReport(context: Context, limit: Int = 30): String {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return "❌ কল লগ পারমিশন নেই।"
        }

        val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        val sb = StringBuilder("📞 শেষ ${limit}টি কল:\n\n")

        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DATE,
                    CallLog.Calls.DURATION,
                    CallLog.Calls.CACHED_NAME
                ),
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                var count = 0
                val numCol = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val typeCol = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateCol = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durCol = cursor.getColumnIndex(CallLog.Calls.DURATION)
                val nameCol = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)

                while (cursor.moveToNext() && count < limit) {
                    val number = cursor.getString(numCol) ?: "?"
                    val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val type = when (cursor.getInt(typeCol)) {
                        CallLog.Calls.INCOMING_TYPE -> "⬇️ ইন"
                        CallLog.Calls.OUTGOING_TYPE -> "⬆️ আউট"
                        CallLog.Calls.MISSED_TYPE -> "❌ মিস"
                        CallLog.Calls.REJECTED_TYPE -> "🚫 রিজেক্ট"
                        else -> "•"
                    }
                    val date = sdf.format(Date(cursor.getLong(dateCol)))
                    val dur = cursor.getLong(durCol)
                    val who = if (!name.isNullOrBlank()) "$name ($number)" else number
                    sb.appendLine("$type $who")
                    sb.appendLine("   $date · ${dur}s")
                    count++
                }
                if (count == 0) sb.appendLine("(কোনো কল নেই)")
            }
        } catch (e: Exception) {
            return "❌ কল লগ পড়া যায়নি: ${e.message}"
        }
        return sb.toString()
    }
}
