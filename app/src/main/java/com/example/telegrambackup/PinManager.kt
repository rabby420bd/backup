package com.example.telegrambackup

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * টোকেন-পরিবর্তন স্ক্রিন সুরক্ষিত রাখার জন্য PIN। একাধিক PIN রাখা যায় —
 * যেকোনো একটা দিলেই যথেষ্ট। PIN প্লেইন টেক্সটে সেভ হয় না — প্রতিটার জন্য আলাদা
 * র‍্যান্ডম সল্ট + SHA-256 হ্যাশ হিসেবে সেভ হয় (runtime এ অ্যাপ থেকে সেট করা PIN এর জন্য)।
 * এছাড়া Config.PRESET_PINS এ বিল্ড-টাইমে প্রি-সেট করা PIN ও মিলিয়ে চেক করা হয়।
 */
object PinManager {
    private const val PREFS_NAME = "backup_config"
    private const val ENTRIES_KEY = "settings_pin_entries" // ফরম্যাট: "salt1:hash1,salt2:hash2,..."

    fun isPinSet(context: Context): Boolean {
        if (Config.PRESET_PINS.isNotEmpty()) return true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(ENTRIES_KEY, null).isNullOrBlank()
    }

    /**
     * runtime এ অ্যাপ থেকে একটা নতুন PIN যোগ করে (আগেরগুলো প্রতিস্থাপন না করে)।
     */
    fun addPin(context: Context, pin: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val salt = generateSalt()
        val hash = hashPin(pin, salt)
        val existing = prefs.getString(ENTRIES_KEY, "") ?: ""
        val updated = if (existing.isBlank()) "$salt:$hash" else "$existing,$salt:$hash"
        prefs.edit().putString(ENTRIES_KEY, updated).apply()
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        // প্রথমে বিল্ড-টাইম প্রি-সেট PIN গুলোর সাথে মেলানো
        if (Config.PRESET_PINS.any { it == pin }) return true

        // এরপর runtime এ সেভ করা হ্যাশ করা PIN গুলোর সাথে মেলানো
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val entries = prefs.getString(ENTRIES_KEY, null) ?: return false
        return entries.split(",").any { entry ->
            val parts = entry.split(":")
            if (parts.size != 2) return@any false
            val (salt, savedHash) = parts
            hashPin(pin, salt) == savedHash
        }
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest((salt + pin).toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
