package com.cleansaver.app.domain.repository

import com.cleansaver.app.data.local.DownloadedMediaEntity
import com.cleansaver.app.util.LibraryBackupEntry
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    fun observeAllMedia(): Flow<List<DownloadedMediaEntity>>
    fun observeMediaByType(type: String): Flow<List<DownloadedMediaEntity>>
    suspend fun deleteMedia(id: Long, mediaStoreUri: String): Result<Unit>
    suspend fun deleteMultiple(items: List<DownloadedMediaEntity>): Result<Unit>
    suspend fun setFavorite(id: Long, isFavorite: Boolean)
    suspend fun setTag(id: Long, tag: String)
    suspend fun clearHistory(): Result<Unit>
    suspend fun pruneDeletedEntries()
    suspend fun findMissingFileIds(): Set<Long>
    suspend fun importBackupEntries(entries: List<LibraryBackupEntry>): Result<Int>
}
