package com.example.telegrambackup

import android.app.*
import android.content.Context
import android.content.Intent
import android.media.AudioManager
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
 * নীরবে ছবি তোলে (সামনে/পেছন)। শাটার সাউন্ড কমাতে অস্থায়ী মিউট।
 * /photo, /photo front, /photo back
 */
class IntruderCaptureService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val lifecycleOwner = ServiceLifecycleOwner()
    private var imageCapture: ImageCapture? = null
    private var capturedCount = 0
    private var totalToCapture = 5
    private val intervalMillis = 1500L
    private var useBackCamera = false
    private var previousRingerMode: Int? = null
    private var previousMusicVolume: Int? = null

    companion object {
        private const val CHANNEL_ID = "intruder_capture_channel"
        private const val NOTIFICATION_ID = 2001
        const val EXTRA_REASON = "reason"
        const val EXTRA_PHOTO_COUNT = "photo_count"
        const val EXTRA_USE_BACK_CAMERA = "use_back_camera"
    }

    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
            foregroundStarted = true
        } catch (e: Exception) {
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
        useBackCamera = intent?.getBooleanExtra(EXTRA_USE_BACK_CAMERA, false) ?: false
        muteShutterHint()
        startCameraAndCapture(reason)
        return START_NOT_STICKY
    }

    /** যথাসম্ভব নীরব — সব ডিভাইসে শাটার বন্ধ গ্যারান্টি নেই */
    private fun muteShutterHint() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            previousRingerMode = am.ringerMode
            previousMusicVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            am.ringerMode = AudioManager.RINGER_MODE_SILENT
            am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
            am.setStreamVolume(AudioManager.STREAM_SYSTEM, 0, 0)
        } catch (_: Exception) { }
    }

    private fun restoreAudio() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            previousRingerMode?.let { am.ringerMode = it }
            previousMusicVolume?.let { am.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0) }
        } catch (_: Exception) { }
    }

    private fun startCameraAndCapture(reason: String) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                val selector = if (useBackCamera) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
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
                    capturedCount++
                    Handler(Looper.getMainLooper()).postDelayed(
                        { captureNextPhoto(reason) }, intervalMillis
                    )
                }
            }
        )
    }

    private suspend fun uploadIntruderPhoto(file: File, reason: String, index: Int) {
        withContext(Dispatchers.IO) {
            val cam = if (useBackCamera) "পেছনের" else "সামনের"
            val reasonText = when (reason) {
                "wrong_password" -> "ভুল লক-স্ক্রিন পাসওয়ার্ড"
                "power_off_attempt" -> "ফোন বন্ধ করার চেষ্টা"
                "manual_photo" -> "/photo ($cam ক্যামেরা)"
                "admin_disable_attempt" -> "অ্যাপ আনইনস্টল/নিরাপত্তা বন্ধ চেষ্টা"
                else -> "সন্দেহজনক কার্যকলাপ"
            }

            AlertDispatcher.sendPhoto(
                context = this@IntruderCaptureService,
                file = file,
                captionLabel = "⚠️ ($index/$totalToCapture) $cam · $reasonText",
                capturedAtMillis = System.currentTimeMillis()
            )
            file.delete()
        }
    }

    private fun stopSelfCleanly() {
        restoreAudio()
        lifecycleOwner.stop()
        serviceScope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "System", NotificationManager.IMPORTANCE_MIN
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("System")
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setPriority(Notification.PRIORITY_MIN)
            .build()
    }

    override fun onDestroy() {
        restoreAudio()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
