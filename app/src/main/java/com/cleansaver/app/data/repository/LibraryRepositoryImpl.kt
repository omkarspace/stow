package com.cleansaver.app.data.repository

import android.app.RecoverableSecurityException
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.cleansaver.app.data.local.DownloadedMediaDao
import com.cleansaver.app.data.local.DownloadedMediaEntity
import com.cleansaver.app.domain.repository.LibraryRepository
import com.cleansaver.app.util.LibraryBackupEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class LibraryRepositoryImpl(
    private val context: Context,
    private val downloadedMediaDao: DownloadedMediaDao
) : LibraryRepository {

    override fun observeAllMedia(): Flow<List<DownloadedMediaEntity>> {
        return downloadedMediaDao.observeAll()
    }

    override fun observeMediaByType(type: String): Flow<List<DownloadedMediaEntity>> {
        return downloadedMediaDao.observeByType(type)
    }

    private fun deleteUriSafely(uriString: String) {
        if (uriString.isBlank()) return
        val uri = Uri.parse(uriString)
        try {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            } else {
                context.contentResolver.delete(uri, null, null)
            }
        } catch (sec: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                com.cleansaver.app.util.ExtractionLogger.log("LIBRARY", "MediaStore file owned by prior install; removed from Stow index")
            }
        } catch (_: Exception) {}
    }

    private fun uriExists(uriString: String): Boolean {
        if (uriString.isBlank()) return false
        return try {
            context.contentResolver.openAssetFileDescriptor(Uri.parse(uriString), "r")?.use { true } ?: false
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun deleteMedia(id: Long, mediaStoreUri: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            deleteUriSafely(mediaStoreUri)
            downloadedMediaDao.deleteById(id)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteMultiple(items: List<DownloadedMediaEntity>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            items.forEach { item -> deleteUriSafely(item.mediaStoreUri) }
            downloadedMediaDao.deleteByIds(items.map { it.id })
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setFavorite(id: Long, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        downloadedMediaDao.setFavorite(id, isFavorite)
    }

    override suspend fun setTag(id: Long, tag: String) = withContext(Dispatchers.IO) {
        downloadedMediaDao.setTag(id, tag.trim().take(24))
    }

    override suspend fun clearHistory(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            downloadedMediaDao.clearAll()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun pruneDeletedEntries() = withContext(Dispatchers.IO) {
        try {
            val allItems = downloadedMediaDao.observeAll().first()
            // Only prune entries that have NO sourceUrl to re-download from;
            // entries with a sourceUrl stay visible with a one-tap "Re-download" badge!
            val toDeleteIds = mutableListOf<Long>()
            for (item in allItems) {
                if (item.mediaStoreUri.isBlank() || item.sourceUrl.isNotBlank()) continue
                if (!uriExists(item.mediaStoreUri)) {
                    toDeleteIds.add(item.id)
                }
            }
            if (toDeleteIds.isNotEmpty()) {
                downloadedMediaDao.deleteByIds(toDeleteIds)
            }
        } catch (_: Exception) {}
    }

    override suspend fun findMissingFileIds(): Set<Long> = withContext(Dispatchers.IO) {
        val missing = HashSet<Long>()
        try {
            val allItems = downloadedMediaDao.observeAll().first()
            for (item in allItems) {
                if (!uriExists(item.mediaStoreUri)) {
                    missing.add(item.id)
                }
            }
        } catch (_: Exception) {}
        missing
    }

    override suspend fun importBackupEntries(entries: List<LibraryBackupEntry>): Result<Int> = withContext(Dispatchers.IO) {
        try {
            var restoredCount = 0
            for (entry in entries) {
                val resolvedType = entry.mediaType.ifBlank { "VIDEO" }
                val existing = downloadedMediaDao.findExistingByType(entry.shortcode, entry.slideIndex, resolvedType)
                if (existing != null) {
                    if (entry.isFavorite) downloadedMediaDao.setFavorite(existing.id, true)
                    if (entry.tag.isNotBlank()) downloadedMediaDao.setTag(existing.id, entry.tag)
                    restoredCount++
                } else {
                    downloadedMediaDao.upsert(
                        DownloadedMediaEntity(
                            shortcode = entry.shortcode,
                            slideIndex = entry.slideIndex,
                            mediaType = resolvedType,
                            mediaStoreUri = "",
                            fileName = entry.fileName,
                            fileSizeBytes = entry.fileSizeBytes,
                            sourceUrl = entry.sourceUrl,
                            createdAtMs = entry.createdAtMs,
                            title = entry.title.ifBlank { entry.fileName },
                            durationSec = entry.durationSec,
                            caption = entry.caption,
                            creatorHandle = entry.creatorHandle,
                            platform = entry.platform.ifBlank { "WEB" },
                            isFavorite = entry.isFavorite,
                            tag = entry.tag
                        )
                    )
                    restoredCount++
                }
            }
            Result.success(restoredCount)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
