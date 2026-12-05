package com.cleansaver.app.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.cleansaver.app.data.local.DownloadedMediaEntity
import com.cleansaver.app.domain.model.DownloadPreset
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class LibraryBackupEntry(
    val shortcode: String,
    val platform: String,
    val mediaType: String,
    val fileName: String,
    val creatorHandle: String,
    val caption: String,
    val sourceUrl: String,
    val isFavorite: Boolean,
    val tag: String,
    val createdAtMs: Long,
    val title: String = "",
    val slideIndex: Int = 0,
    val durationSec: Int = 0,
    val fileSizeBytes: Long = 0L
)

@Serializable
data class SettingsBackupPayload(
    val themeMode: String = "SYSTEM",
    val amoledDark: Boolean = false,
    val dynamicColor: Boolean = false,
    val clipboardAutoDetect: Boolean = false,
    val instantShareSave: Boolean = false,
    val wifiOnlyDownloads: Boolean = false,
    val chargingOnlyDownloads: Boolean = false,
    val qualityPreference: String = "BEST",
    val videoContainerPreference: String = "MP4",
    val fileNamingPattern: String = "DEFAULT",
    val filenameTemplate: String = "{title}",
    val customAlbumName: String = "Stow",
    val sortByPlatformSubfolder: Boolean = false,
    val ytDlpChannel: String = "NIGHTLY",
    val sponsorBlockEnabled: Boolean = false,
    val sponsorBlockCategories: String = "sponsor",
    val subtitleLang: String = "en",
    val includeAutoSubtitles: Boolean = true,
    val concurrentDownloads: Int = 2,
    val useAria2c: Boolean = false,
    val speedLimitKbps: Int = 0,
    val customYtDlpArgs: String = "",
    val presets: List<DownloadPreset> = DownloadPreset.DEFAULTS
)

@Serializable
data class StowFullBackup(
    val version: Int = 2,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val settings: SettingsBackupPayload? = null,
    val library: List<LibraryBackupEntry> = emptyList()
)

object LibraryBackupManager {
    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun exportToJson(items: List<DownloadedMediaEntity>): String {
        val payload = items.map { it.toBackupEntry() }
        return prettyJson.encodeToString(payload)
    }

    fun exportFullBackupJson(
        settings: SettingsBackupPayload,
        items: List<DownloadedMediaEntity>
    ): String {
        val bundle = StowFullBackup(
            version = 2,
            exportedAtMs = System.currentTimeMillis(),
            settings = settings,
            library = items.map { it.toBackupEntry() }
        )
        return prettyJson.encodeToString(bundle)
    }

    fun parseBackupJson(rawJson: String): Result<List<LibraryBackupEntry>> {
        val trimmed = rawJson.trim()
        return runCatching {
            if (trimmed.startsWith("{")) {
                prettyJson.decodeFromString<StowFullBackup>(trimmed).library
            } else {
                prettyJson.decodeFromString<List<LibraryBackupEntry>>(trimmed)
            }
        }
    }

    fun parseFullBackupJson(rawJson: String): Result<StowFullBackup> {
        val trimmed = rawJson.trim()
        return runCatching {
            if (trimmed.startsWith("{")) {
                prettyJson.decodeFromString<StowFullBackup>(trimmed)
            } else {
                val legacyItems = prettyJson.decodeFromString<List<LibraryBackupEntry>>(trimmed)
                StowFullBackup(version = 1, settings = null, library = legacyItems)
            }
        }
    }

    private fun shareJsonViaFileProvider(
        context: Context,
        fileName: String,
        subject: String,
        chooserTitle: String,
        jsonText: String
    ) {
        try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, fileName)
            outFile.writeText(jsonText)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(fileName, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, chooserTitle).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        } catch (_: Exception) {
            // Safe text fallback only when payload is well under Android's 1MB Binder limit
            if (jsonText.length < 200_000) {
                runCatching {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, subject)
                        putExtra(Intent.EXTRA_TEXT, jsonText)
                    }
                    context.startActivity(Intent.createChooser(intent, chooserTitle))
                }
            }
        }
    }

    fun shareBackupJson(context: Context, items: List<DownloadedMediaEntity>) {
        val jsonText = exportToJson(items)
        shareJsonViaFileProvider(
            context = context,
            fileName = "stow_library_backup.json",
            subject = "Stow Library Backup (${items.size} items)",
            chooserTitle = "Export Stow Library JSON",
            jsonText = jsonText
        )
    }

    fun shareFullBackupJson(context: Context, settings: SettingsBackupPayload, items: List<DownloadedMediaEntity>) {
        val jsonText = exportFullBackupJson(settings, items)
        shareJsonViaFileProvider(
            context = context,
            fileName = "stow_full_backup.json",
            subject = "Stow Full Backup (Settings + ${items.size} items)",
            chooserTitle = "Export Stow Settings & History",
            jsonText = jsonText
        )
    }

    private fun DownloadedMediaEntity.toBackupEntry() = LibraryBackupEntry(
        shortcode = shortcode,
        platform = platform,
        mediaType = mediaType,
        fileName = fileName,
        creatorHandle = creatorHandle,
        caption = caption,
        sourceUrl = sourceUrl,
        isFavorite = isFavorite,
        tag = tag,
        createdAtMs = createdAtMs,
        title = title,
        slideIndex = slideIndex,
        durationSec = durationSec,
        fileSizeBytes = fileSizeBytes
    )
}
