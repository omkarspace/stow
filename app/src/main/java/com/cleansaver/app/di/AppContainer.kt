package com.cleansaver.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.cleansaver.app.core.config.AppConfig
import com.cleansaver.app.data.engine.DownloadQueueManager
import com.cleansaver.app.data.engine.YtDlpEngine
import com.cleansaver.app.data.extractor.EmbedHttpExtractor
import com.cleansaver.app.data.extractor.EphemeralWebViewExtractor
import com.cleansaver.app.data.extractor.MediaExtractorChain
import com.cleansaver.app.data.extractor.MultiPlatformExtractor
import com.cleansaver.app.data.local.CleanSaverDatabase
import com.cleansaver.app.data.local.DownloadedMediaDao
import com.cleansaver.app.data.local.MIGRATION_3_4
import com.cleansaver.app.data.local.MIGRATION_4_5
import com.cleansaver.app.data.local.MediaStoreWriter
import com.cleansaver.app.data.local.QueueTaskDao
import com.cleansaver.app.data.player.AudioPlayerController
import com.cleansaver.app.data.remote.api.GitHubReleaseApi
import com.cleansaver.app.data.remote.api.HttpApiClient
import com.cleansaver.app.data.remote.api.RemoteConfigApi
import com.cleansaver.app.data.repository.LibraryRepositoryImpl
import com.cleansaver.app.data.repository.MediaRepositoryImpl
import com.cleansaver.app.data.repository.RemoteConfigRepositoryImpl
import com.cleansaver.app.data.repository.UserPrefsRepositoryImpl
import com.cleansaver.app.domain.repository.LibraryRepository
import com.cleansaver.app.domain.repository.MediaRepository
import com.cleansaver.app.domain.repository.RemoteConfigRepository
import com.cleansaver.app.domain.repository.UserPrefsRepository
import com.cleansaver.app.domain.usecase.DownloadMediaUseCase
import com.cleansaver.app.domain.usecase.EnqueuePlaylistUseCase
import com.cleansaver.app.domain.usecase.ExtractMediaUseCase
import com.cleansaver.app.domain.usecase.RefreshConfigUseCase
import com.cleansaver.app.domain.usecase.ValidateUrlUseCase
import com.cleansaver.app.util.AppUpdateChecker
import com.cleansaver.app.util.ExtractionLogger
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "stow_prefs")

/**
 * Manual dependency injection container for Stow.
 * Keeps startup lightweight via lazy singletons with clear layer separation:
 * Core/Network -> API -> Persistence/Engine -> Repositories -> Use Cases.
 */
class AppContainer(private val context: Context) {

    val applicationScope: CoroutineScope by lazy {
        val handler = CoroutineExceptionHandler { _, throwable ->
            ExtractionLogger.log("APP", "Background error: ${throwable.javaClass.simpleName}: ${throwable.message}")
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO + handler)
    }

    val appVersionName: String by lazy {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    }

    val json: Json by lazy {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            encodeDefaults = true
        }
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(AppConfig.HTTP_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(AppConfig.HTTP_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
    }

    // Scalable API Layer
    val httpApiClient: HttpApiClient by lazy {
        HttpApiClient(okHttpClient, json)
    }

    val gitHubReleaseApi: GitHubReleaseApi by lazy {
        GitHubReleaseApi(httpApiClient)
    }

    val remoteConfigApi: RemoteConfigApi by lazy {
        RemoteConfigApi(httpApiClient)
    }

    val appUpdateChecker: AppUpdateChecker by lazy {
        AppUpdateChecker(gitHubReleaseApi)
    }

    // Local Persistence
    val database: CleanSaverDatabase by lazy {
        Room.databaseBuilder(
            context.applicationContext,
            CleanSaverDatabase::class.java,
            "stow.db"
        )
            .addMigrations(MIGRATION_3_4, MIGRATION_4_5)
            .fallbackToDestructiveMigrationFrom(1, 2)
            .build()
    }

    val downloadedMediaDao: DownloadedMediaDao by lazy {
        database.downloadedMediaDao()
    }

    val queueTaskDao: QueueTaskDao by lazy {
        database.queueTaskDao()
    }

    val dataStore: DataStore<Preferences> by lazy {
        context.dataStore
    }

    // Repositories
    val userPrefsRepository: UserPrefsRepository by lazy {
        UserPrefsRepositoryImpl(dataStore)
    }

    val remoteConfigRepository: RemoteConfigRepository by lazy {
        RemoteConfigRepositoryImpl(context, dataStore, remoteConfigApi, json)
    }

    val libraryRepository: LibraryRepository by lazy {
        LibraryRepositoryImpl(context, downloadedMediaDao)
    }

    // Extractors & Media Engine
    val embedHttpExtractor: EmbedHttpExtractor by lazy {
        EmbedHttpExtractor(
            baseOkHttpClient = okHttpClient,
            instagramCookiesProvider = {
                val prefs = userPrefsRepository.getDownloadPrefsSnapshot()
                if (prefs.cookiesEnabled && ytDlpEngine.hasCookies()) {
                    com.cleansaver.app.util.NetscapeCookieFormatter.extractCookieHeaderForDomain(
                        ytDlpEngine.readCookiesText(),
                        "instagram.com"
                    )
                } else {
                    null
                }
            }
        )
    }

    val ephemeralWebViewExtractor: EphemeralWebViewExtractor by lazy {
        EphemeralWebViewExtractor(context)
    }

    val multiPlatformExtractor: MultiPlatformExtractor by lazy {
        MultiPlatformExtractor(okHttpClient, json)
    }

    val mediaExtractorChain: MediaExtractorChain by lazy {
        MediaExtractorChain(
            remoteConfigRepository = remoteConfigRepository,
            strategies = mapOf(
                embedHttpExtractor.id to embedHttpExtractor,
                ephemeralWebViewExtractor.id to ephemeralWebViewExtractor
            ),
            multiPlatformExtractor = multiPlatformExtractor
        )
    }

    val mediaStoreWriter: MediaStoreWriter by lazy {
        MediaStoreWriter(context, okHttpClient)
    }

    val audioPlayerController: AudioPlayerController by lazy {
        AudioPlayerController(context.applicationContext)
    }

    val ytDlpEngine: YtDlpEngine by lazy {
        YtDlpEngine(
            context = context.applicationContext,
            mediaStoreWriter = mediaStoreWriter,
            downloadedMediaDao = downloadedMediaDao,
            userPrefsRepository = userPrefsRepository
        )
    }

    val downloadQueueManager: DownloadQueueManager by lazy {
        DownloadQueueManager(
            context = context.applicationContext,
            ytDlpEngine = ytDlpEngine,
            queueTaskDao = queueTaskDao,
            userPrefsRepository = userPrefsRepository,
            json = json,
            applicationScope = applicationScope,
            mediaStoreWriter = mediaStoreWriter,
            downloadedMediaDao = downloadedMediaDao
        )
    }

    val mediaRepository: MediaRepository by lazy {
        MediaRepositoryImpl(
            context = context,
            extractorChain = mediaExtractorChain,
            mediaStoreWriter = mediaStoreWriter,
            downloadedMediaDao = downloadedMediaDao,
            userPrefsRepository = userPrefsRepository,
            okHttpClient = okHttpClient,
            validateUrlUseCase = validateUrlUseCase,
            applicationScope = applicationScope
        )
    }

    // Domain Use Cases
    val validateUrlUseCase: ValidateUrlUseCase by lazy {
        ValidateUrlUseCase()
    }

    val extractMediaUseCase: ExtractMediaUseCase by lazy {
        ExtractMediaUseCase(mediaRepository)
    }

    val downloadMediaUseCase: DownloadMediaUseCase by lazy {
        DownloadMediaUseCase(mediaRepository)
    }

    val enqueuePlaylistUseCase: EnqueuePlaylistUseCase by lazy {
        EnqueuePlaylistUseCase(downloadQueueManager)
    }

    val refreshConfigUseCase: RefreshConfigUseCase by lazy {
        RefreshConfigUseCase(remoteConfigRepository)
    }
}
