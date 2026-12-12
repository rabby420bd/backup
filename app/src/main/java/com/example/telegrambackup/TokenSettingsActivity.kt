package com.example.telegrambackup

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class TokenSettingsActivity : AppCompatActivity() {

    private lateinit var pinSection: LinearLayout
    private lateinit var tokenSection: LinearLayout
    private lateinit var pinInstructionText: TextView
    private lateinit var pinInput: EditText
    private lateinit var pinSubmitButton: Button
    private lateinit var tokenInput: EditText
    private lateinit var saveTokenButton: Button

    private val prefs by lazy { getSharedPreferences("backup_config", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_token_settings)

        pinSection = findViewById(R.id.pinSection)
        tokenSection = findViewById(R.id.tokenSection)
        pinInstructionText = findViewById(R.id.pinInstructionText)
        pinInput = findViewById(R.id.pinInput)
        pinSubmitButton = findViewById(R.id.pinSubmitButton)
        tokenInput = findViewById(R.id.tokenInput)
        saveTokenButton = findViewById(R.id.saveTokenButton)

        val pinAlreadySet = PinManager.isPinSet(this)
        pinInstructionText.text = if (pinAlreadySet) "PIN দিন" else "নতুন একটি PIN সেট করুন (পরের বার থেকে এটাই লাগবে)"

        pinSubmitButton.setOnClickListener {
            val enteredPin = pinInput.text.toString().trim()
            if (enteredPin.length < 4) {
                Toast.makeText(this, "কমপক্ষে ৪ সংখ্যার PIN দিন", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (!pinAlreadySet) {
                PinManager.addPin(this, enteredPin)
                Toast.makeText(this, "PIN সেট হয়েছে", Toast.LENGTH_SHORT).show()
                unlockTokenSection()
            } else {
                if (PinManager.verifyPin(this, enteredPin)) {
                    unlockTokenSection()
                } else {
                    Toast.makeText(this, "ভুল PIN", Toast.LENGTH_SHORT).show()
                }
            }
        }

        saveTokenButton.setOnClickListener {
            val newToken = tokenInput.text.toString().trim()
            if (newToken.isEmpty()) {
                Toast.makeText(this, "টোকেন দিন", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            prefs.edit().putString("runtime_bot_token", newToken).apply()
            Toast.makeText(this, "টোকেন আপডেট হয়েছে — ব্যাকআপ সার্ভিস পুনরায় চালু হচ্ছে", Toast.LENGTH_LONG).show()
            restartBackupService()
            finish()
        }
    }

    private fun unlockTokenSection() {
        pinSection.visibility = LinearLayout.GONE
        tokenSection.visibility = LinearLayout.VISIBLE
        // বর্তমানে ব্যবহৃত টোকেনটা প্রি-ফিল করে দেওয়া হচ্ছে, সহজে দেখে বদলানোর জন্য
        tokenInput.setText(Config.getBotToken(this))
    }

    private fun restartBackupService() {
        val serviceIntent = Intent(this, BackupService::class.java)
        stopService(serviceIntent)
        androidx.core.content.ContextCompat.startForegroundService(this, serviceIntent)
    }
}
