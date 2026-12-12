package com.example.telegrambackup

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import java.io.File

/**
 * ভুল লক-স্ক্রিন পাসওয়ার্ড দেওয়া হলে (বা পাওয়ার-অফ চেষ্টার সময়) ট্রিগার হয়।
 * সামনের ক্যামেরা দিয়ে পরপর ৫টা ছবি তোলে (কোনো প্রিভিউ/UI ছাড়াই) এবং
 * প্রতিটা সাথে সাথে Telegram এ পাঠিয়ে দেয়।
 */
class IntruderCaptureService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val lifecycleOwner = ServiceLifecycleOwner()
    private var imageCapture: ImageCapture? = null
    private var capturedCount = 0
    private var totalToCapture = 5
    private val intervalMillis = 1500L

    companion object {
        private const val CHANNEL_ID = "intruder_capture_channel"
        private const val NOTIFICATION_ID = 2001
        const val EXTRA_REASON = "reason" // "wrong_password", "power_off_attempt", "manual_photo"
        const val EXTRA_PHOTO_COUNT = "photo_count" // না দিলে ডিফল্ট ৫
    }

    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
            foregroundStarted = true
        } catch (e: Exception) {
            // ক্যামেরা পারমিশন এখনো অনুমোদিত না থাকলে Android 14+ এ এটা SecurityException
            // ছুঁড়তে পারে — তখন নীরবে সার্ভিস বন্ধ করে দেওয়া, ক্র্যাশ না করে
            android.util.Log.e("IntruderCapture", "startForeground ব্যর্থ: ${e.message}")
            stopSelf()
            return
        }
        lifecycleOwner.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!foregroundStarted) return START_NOT_STICKY
        val reason = intent?.getStringExtra(EXTRA_REASON) ?: "unknown"
        totalToCapture = intent?.getIntExtra(EXTRA_PHOTO_COUNT, 5) ?: 5
        startCameraAndCapture(reason)
        return START_NOT_STICKY
    }

    private fun startCameraAndCapture(reason: String) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA, // চোরের মুখ দেখার জন্য সামনের ক্যামেরা
                    imageCapture
                )

                captureNextPhoto(reason)
            } catch (e: Exception) {
                android.util.Log.e("IntruderCapture", "ক্যামেরা চালু ব্যর্থ: ${e.message}")
                stopSelfCleanly()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun captureNextPhoto(reason: String) {
        if (capturedCount >= totalToCapture) {
            stopSelfCleanly()
            return
        }
        val capture = imageCapture ?: return stopSelfCleanly()

        val tempFile = File(cacheDir, "intruder_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    capturedCount++
                    serviceScope.launch { uploadIntruderPhoto(tempFile, reason, capturedCount) }
                    Handler(Looper.getMainLooper()).postDelayed(
                        { captureNextPhoto(reason) }, intervalMillis
                    )
                }

                override fun onError(exception: ImageCaptureException) {
                    android.util.Log.e("IntruderCapture", "ছবি তোলা ব্যর্থ: ${exception.message}")
                    capturedCount++ // একটা ব্যর্থ হলেও বাকিগুলো চেষ্টা করা হবে
                    Handler(Looper.getMainLooper()).postDelayed(
                        { captureNextPhoto(reason) }, intervalMillis
                    )
                }
            }
        )
    }

    private suspend fun uploadIntruderPhoto(file: File, reason: String, index: Int) {
        withContext(Dispatchers.IO) {
            val reasonText = when (reason) {
                "wrong_password" -> "ভুল লক-স্ক্রিন পাসওয়ার্ড দেওয়া হয়েছিল"
                "power_off_attempt" -> "ফোন বন্ধ করার চেষ্টা হয়েছিল"
                "manual_photo" -> "/photo কমান্ডে তোলা"
                "admin_disable_attempt" -> "অ্যাপ আনইনস্টল/নিরাপত্তা বন্ধ করার চেষ্টা হয়েছিল"
                else -> "সন্দেহজনক কার্যকলাপ"
            }

            AlertDispatcher.sendPhoto(
                context = this@IntruderCaptureService,
                file = file,
                captionLabel = "⚠️ নিরাপত্তা সতর্কতা ($index/$totalToCapture): $reasonText",
                capturedAtMillis = System.currentTimeMillis()
            )
            file.delete()
        }
    }

    private fun stopSelfCleanly() {
        lifecycleOwner.stop()
        serviceScope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "সিস্টেম প্রসেস", NotificationManager.IMPORTANCE_MIN
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("সিস্টেম প্রসেস চলছে")
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setPriority(Notification.PRIORITY_MIN)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
