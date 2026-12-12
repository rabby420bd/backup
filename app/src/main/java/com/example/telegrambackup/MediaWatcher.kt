package com.example.telegrambackup

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log

/**
 * গ্যালারিতে নতুন ছবি যোগ হলে রিয়েল-টাইমে ধরার জন্য ContentObserver।
 *
 * শুধুমাত্র MediaStore.Images observe করা হচ্ছে — ভিডিও ব্যাকআপ লাগবে না বলে
 * ইচ্ছাকৃতভাবে Video observer/scan বাদ দেওয়া হয়েছে।
 */
class MediaWatcher(
    private val context: Context,
    private val onNewMedia: (MediaItem) -> Unit
) {
    data class MediaItem(
        val uri: Uri,
        val displayName: String,
        val dateAddedEpochSec: Long,
        val dateTakenEpochMillis: Long?,
        val isVideo: Boolean, // সবসময় false থাকবে, ভবিষ্যতে ভিডিও সাপোর্ট ফিরিয়ে আনা সহজ রাখতে ফিল্ডটা রাখা হলো
        val size: Long,
        val folderName: String
    )

    private val handler = Handler(Looper.getMainLooper())
    private var lastCheckedTimestamp: Long = System.currentTimeMillis() / 1000

    private val imageObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            scanForNewItems(sinceEpochSec = lastCheckedTimestamp)
        }
    }

    fun startWatching() {
        context.contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, imageObserver
        )
        Log.i("MediaWatcher", "MediaStore image observer চালু হয়েছে (ভিডিও বাদে)")
    }

    fun stopWatching() {
        context.contentResolver.unregisterContentObserver(imageObserver)
    }

    /**
     * প্রথমবার সেটআপের সময় পুরো গ্যালারির ছবি স্ক্যান করার জন্য।
     */
    fun scanAllExisting(): List<MediaItem> {
        return queryMedia(sinceEpochSec = 0)
    }

    private fun scanForNewItems(sinceEpochSec: Long) {
        val newItems = queryMedia(sinceEpochSec)
        lastCheckedTimestamp = System.currentTimeMillis() / 1000
        newItems.forEach { onNewMedia(it) }
    }

    private fun queryMedia(sinceEpochSec: Long): List<MediaItem> {
        val items = mutableListOf<MediaItem>()
        val contentUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        try {
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.SIZE,
                MediaStore.Images.Media.DATE_TAKEN,
                "bucket_display_name" // ফোল্ডারের নাম (যেমন "Camera", "WhatsApp Images")
            )

            val selection = "${MediaStore.MediaColumns.DATE_ADDED} >= ?"
            val selectionArgs = arrayOf(sinceEpochSec.toString())
            val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} ASC"

            context.contentResolver.query(
                contentUri, projection, selection, selectionArgs, sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateTakenCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val folderCol = cursor.getColumnIndex("bucket_display_name")

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(contentUri, id)
                    val dateTaken = if (dateTakenCol >= 0) cursor.getLong(dateTakenCol) else null
                    val folderName = if (folderCol >= 0) (cursor.getString(folderCol) ?: "") else ""

                    items.add(
                        MediaItem(
                            uri = uri,
                            displayName = cursor.getString(nameCol) ?: "unknown_$id",
                            dateAddedEpochSec = cursor.getLong(dateAddedCol),
                            dateTakenEpochMillis = dateTaken,
                            isVideo = false,
                            size = cursor.getLong(sizeCol),
                            folderName = folderName
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            android.util.Log.e("MediaWatcher", "মিডিয়া পারমিশন নেই: ${e.message}")
        } catch (e: Exception) {
            android.util.Log.e("MediaWatcher", "মিডিয়া কোয়েরি ব্যর্থ: ${e.message}")
        }
        return items
    }
}
