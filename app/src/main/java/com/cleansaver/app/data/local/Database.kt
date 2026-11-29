package com.cleansaver.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "downloaded_media",
    indices = [Index(value = ["shortcode", "slide_index", "media_type"], unique = true)]
)
data class DownloadedMediaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "shortcode") val shortcode: String,
    @ColumnInfo(name = "slide_index") val slideIndex: Int,
    @ColumnInfo(name = "media_type") val mediaType: String,
    @ColumnInfo(name = "mediastore_uri") val mediaStoreUri: String,
    @ColumnInfo(name = "file_name") val fileName: String,
    @ColumnInfo(name = "file_size_bytes") val fileSizeBytes: Long,
    @ColumnInfo(name = "source_url") val sourceUrl: String,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "title") val title: String = "",
    @ColumnInfo(name = "duration_sec") val durationSec: Int = 0,
    @ColumnInfo(name = "caption") val caption: String = "",
    @ColumnInfo(name = "creator_handle") val creatorHandle: String = "",
    @ColumnInfo(name = "platform") val platform: String = "INSTAGRAM",
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean = false,
    @ColumnInfo(name = "tag") val tag: String = ""
)

@Entity(tableName = "queue_tasks")
data class QueueTaskEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "media_info_json") val mediaInfoJson: String,
    @ColumnInfo(name = "format_json") val formatJson: String,
    @ColumnInfo(name = "embed_subtitles") val embedSubtitles: Boolean,
    @ColumnInfo(name = "embed_thumbnail") val embedThumbnail: Boolean,
    @ColumnInfo(name = "incognito") val incognito: Boolean = false,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "percent") val percent: Int = 0,
    @ColumnInfo(name = "saved_uri") val savedUri: String? = null,
    @ColumnInfo(name = "saved_file_name") val savedFileName: String? = null,
    @ColumnInfo(name = "error_message") val errorMessage: String? = null,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long = System.currentTimeMillis()
)

@Dao
interface DownloadedMediaDao {
    @Query("SELECT * FROM downloaded_media ORDER BY created_at_ms DESC")
    fun observeAll(): Flow<List<DownloadedMediaEntity>>

    @Query("SELECT * FROM downloaded_media WHERE media_type = :type ORDER BY created_at_ms DESC")
    fun observeByType(type: String): Flow<List<DownloadedMediaEntity>>

    @Query("SELECT * FROM downloaded_media WHERE shortcode = :shortcode AND slide_index = :slideIndex LIMIT 1")
    suspend fun findExisting(shortcode: String, slideIndex: Int): DownloadedMediaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadedMediaEntity): Long

    @Query("UPDATE downloaded_media SET is_favorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    @Query("UPDATE downloaded_media SET tag = :tag WHERE id = :id")
    suspend fun setTag(id: Long, tag: String)

    @Query("DELETE FROM downloaded_media WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloaded_media WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM downloaded_media")
    suspend fun clearAll()
}

@Dao
interface QueueTaskDao {
    @Query("SELECT * FROM queue_tasks ORDER BY created_at_ms DESC")
    suspend fun getAll(): List<QueueTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: QueueTaskEntity)

    @Query("DELETE FROM queue_tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM queue_tasks WHERE status NOT IN ('QUEUED', 'DOWNLOADING', 'WAITING_WIFI')")
    suspend fun clearFinished()
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS queue_tasks (
                id TEXT NOT NULL PRIMARY KEY,
                media_info_json TEXT NOT NULL,
                format_json TEXT NOT NULL,
                embed_subtitles INTEGER NOT NULL,
                embed_thumbnail INTEGER NOT NULL,
                incognito INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL,
                percent INTEGER NOT NULL DEFAULT 0,
                saved_uri TEXT,
                saved_file_name TEXT,
                error_message TEXT,
                created_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }
}

@Database(
    entities = [DownloadedMediaEntity::class, QueueTaskEntity::class],
    version = 4,
    exportSchema = false
)
abstract class CleanSaverDatabase : RoomDatabase() {
    abstract fun downloadedMediaDao(): DownloadedMediaDao
    abstract fun queueTaskDao(): QueueTaskDao
}
