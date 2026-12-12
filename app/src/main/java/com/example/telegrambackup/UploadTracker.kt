package com.example.telegrambackup

import android.content.Context
import android.net.Uri
import androidx.room.*

/**
 * প্রতিটা আপলোড হওয়া ফাইলের রেকর্ড রাখার Entity।
 * uriString কে primary key হিসেবে ব্যবহার করা হয়েছে, কারণ প্রতিটা
 * MediaStore আইটেমের URI ইউনিক — একই URI থেকে দ্বিতীয়বার আপলোড ঠেকাতে এটাই যথেষ্ট।
 *
 * লক্ষ্য করুন: গ্যালারিতে একই ছবি একাধিকবার (আলাদা আলাদা ফাইল হিসেবে, আলাদা URI নিয়ে)
 * থাকলে প্রতিটারই আলাদা রেকর্ড হবে এবং প্রতিটাই আলাদাভাবে আপলোড হবে —
 * এখানে কন্টেন্ট-হ্যাশ ভিত্তিক ডিডুপ ইচ্ছাকৃতভাবে করা হয়নি।
 */
@Entity(tableName = "uploaded_media")
data class UploadedMediaEntity(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val telegramFileId: String,
    val uploadedAtEpochMillis: Long,
    val capturedAtEpochMillis: Long,
    val deviceModel: String,
    val isVideo: Boolean
)

@Dao
interface UploadedMediaDao {
    @Query("SELECT EXISTS(SELECT 1 FROM uploaded_media WHERE uriString = :uriString)")
    suspend fun exists(uriString: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: UploadedMediaEntity)

    @Query("SELECT COUNT(*) FROM uploaded_media")
    suspend fun totalUploadedCount(): Int

    @Query("SELECT * FROM uploaded_media ORDER BY uploadedAtEpochMillis DESC LIMIT :limit")
    suspend fun recentUploads(limit: Int): List<UploadedMediaEntity>

    @Query("SELECT * FROM uploaded_media ORDER BY capturedAtEpochMillis ASC")
    suspend fun allUploads(): List<UploadedMediaEntity>

    // ফাইল ডিলিট হলে বা রি-সিঙ্ক দরকার হলে রেকর্ড মুছতে
    @Query("DELETE FROM uploaded_media WHERE uriString = :uriString")
    suspend fun delete(uriString: String)

    @Query("DELETE FROM uploaded_media")
    suspend fun clearAll()
}

@Database(entities = [UploadedMediaEntity::class], version = 1, exportSchema = false)
abstract class BackupDatabase : RoomDatabase() {
    abstract fun uploadedMediaDao(): UploadedMediaDao

    companion object {
        @Volatile private var instance: BackupDatabase? = null

        fun getInstance(context: Context): BackupDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BackupDatabase::class.java,
                    "backup_tracker.db"
                ).build().also { instance = it }
            }
        }
    }
}

/**
 * BackupService থেকে ব্যবহারের জন্য সহজ wrapper।
 */
class UploadTracker(context: Context) {
    private val dao = BackupDatabase.getInstance(context).uploadedMediaDao()

    suspend fun isAlreadyUploaded(uri: Uri): Boolean {
        return dao.exists(uri.toString())
    }

    suspend fun markUploaded(
        uri: Uri,
        telegramFileId: String,
        displayName: String = "",
        capturedAtEpochMillis: Long = 0L,
        deviceModel: String = "",
        isVideo: Boolean = false
    ) {
        dao.insert(
            UploadedMediaEntity(
                uriString = uri.toString(),
                displayName = displayName,
                telegramFileId = telegramFileId,
                uploadedAtEpochMillis = System.currentTimeMillis(),
                capturedAtEpochMillis = capturedAtEpochMillis,
                deviceModel = deviceModel,
                isVideo = isVideo
            )
        )
    }

    suspend fun totalUploaded(): Int = dao.totalUploadedCount()

    suspend fun allUploadedForManifest(): List<UploadedMediaEntity> = dao.allUploads()

    suspend fun forceReupload(uri: Uri) {
        dao.delete(uri.toString())
    }

    suspend fun resetAll() {
        dao.clearAll()
    }
}
