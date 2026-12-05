# Stow Architecture Guide

Stow follows a clean, layered Android architecture (**MVVM + Unidirectional Data Flow + Clean Layer Separation**) built with **Kotlin 2.0**, **Jetpack Compose**, **Room**, **DataStore**, **OkHttp**, and on-device **`yt-dlp` + `FFmpeg` + `Aria2c`**.

---

## 1. High-Level Layer Diagram

```mermaid
flowchart TD
    UI["UI Layer (Jetpack Compose)\nScreens + Modular Components + UiEffect"] --> VM["ViewModels\nStateFlow (UiState) + SharedFlow (UiEffect)"]
    VM --> UC["Domain Layer\nModels · Repositories · Use Cases"]
    VM --> Q["DownloadQueueManager\nMutex FIFO Dispatcher + FGS"]
    UC --> REPO["Data Layer\nRepositories · Extractors · Room DB · MediaStore"]
    Q --> ENG["YtDlpEngine\n--load-info-json · FFmpeg · Aria2c"]
    REPO --> API["Scalable API Layer\nHttpApiClient · ApiResult · GitHubReleaseApi · RemoteConfigApi"]
    ENG --> CORE["Core Layer\nAppConfig · AppErrorMapper · FormatUtils · AndroidIntentHelper"]
    REPO --> CORE
    UI --> CORE
```

---

## 2. Folder Structure (`app/src/main/java/com/cleansaver/app/`)

```text
com.cleansaver.app/
├── CleanSaverApplication.kt          # App entrypoint, sequential engine init gates & Coil ImageLoader
├── core/                             # Shared, framework-light foundation (zero circular deps)
│   ├── config/
│   │   └── AppConfig.kt              # Environment URLs (from BuildConfig), timeouts, limits, domains
│   ├── error/
│   │   └── AppErrorMapper.kt         # Single source of truth: Throwable/stderr -> AppError -> UI copy
│   └── util/
│       ├── FormatUtils.kt            # Pure unit-tested byte/duration/ETA/URL/platform formatters
│       └── AndroidIntentHelper.kt    # Safe Android Intent & Clipboard wrappers (kept out of Compose)
├── data/
│   ├── engine/
│   │   ├── YtDlpEngine.kt            # On-device yt-dlp + --load-info-json + FFmpeg + Aria2c
│   │   └── DownloadQueueManager.kt   # Mutex FIFO queue dispatcher + Room persistence + Wi-Fi resume
│   ├── extractor/                    # Fallback native photo/carousel extractor chain
│   ├── local/                        # Room DB (v4 + MIGRATION_3_4), MediaStoreWriter, AudioTrackExtractor
│   ├── remote/
│   │   ├── api/                      # Scalable typed HTTP API layer
│   │   │   ├── ApiResult.kt          # Sealed Success / NotModified / HttpError / NetworkError / ParseError
│   │   │   ├── HttpApiClient.kt      # OkHttp + Kotlinx Serialization wrapper with ETag (304) support
│   │   │   ├── GitHubReleaseApi.kt   # GitHub Releases update API
│   │   │   └── RemoteConfigApi.kt    # Multi-endpoint fallback config API
│   │   └── dto/                      # Serializable DTOs (ParserConfigDto)
│   └── repository/                   # Concrete Repository implementations (Library, Media, RemoteConfig, UserPrefs)
├── di/
│   └── AppContainer.kt               # Lightweight manual DI container (lazy singletons)
├── domain/
│   ├── model/                        # AppError, DownloadProgress, MediaModels
│   ├── repository/                   # Repository interfaces & DownloadPrefsSnapshot
│   └── usecase/                      # ValidateUrl, ExtractMedia, DownloadMedia, EnqueuePlaylist, RefreshConfig
├── service/
│   ├── StowDownloadService.kt        # Foreground Service (Android 15 onTimeout safe)
│   ├── DownloadCancelReceiver.kt     # Notification Cancel action receiver
│   └── QuickSaveTileService.kt       # Android Quick Settings Tile
├── ui/
│   ├── common/
│   │   └── UiEffect.kt               # One-shot SharedFlow side effects (snackbars, navigation)
│   ├── components/                   # App-wide shared composables (StowDesignComponents, FormatPicker, PlaylistPicker, MediaPreview)
│   ├── home/                         # HomeScreen, HomeViewModel, MainActivity + home/components/
│   ├── queue/                        # QueueScreen + queue/components/
│   ├── library/                      # LibraryScreen, LibraryViewModel + library/components/
│   ├── settings/                     # SettingsScreen, SettingsViewModel + settings/components/
│   ├── share/                        # ShareReceiverActivity, ShareReceiverViewModel
│   ├── state/                        # Immutable UiState models
│   └── theme/                        # Color, Type, Theme (Swiss Light, Dark, AMOLED, Material You)
├── util/                             # AppUpdateChecker, ExtractionLogger, LibraryBackupManager, NotificationHelper
└── widget/                           # CleanSaverWidgetProvider
```

---

## 3. Core Architectural Principles

1. **Zero Business Logic in UI Screens:** Composables render immutable `StateFlow<*UiState>`, emit user intents to ViewModels, collect one-shot `SharedFlow<UiEffect>`, and delegate platform Intents/Clipboard calls to `AndroidIntentHelper`.
2. **Environment Config Separated from Code:** External endpoints live in Gradle `buildConfigField` (`app/build.gradle.kts`) and runtime thresholds/limits live in `core/config/AppConfig.kt`.
3. **Centralized Typed Error Handling:** All raw exceptions and `yt-dlp` stderr strings flow through `AppErrorMapper` into sealed `AppError` types, guaranteeing consistent, actionable error messages everywhere.
4. **Scalable API Layer:** New HTTP integrations should extend `data/remote/api/` by injecting `HttpApiClient` and returning `ApiResult<T>`.
5. **100% On-Device Privacy:** Zero startup network calls, zero trackers, zero Play Services, `dependenciesInfo` stripped, and explicit user triggers for all GitHub API requests.

---

## 4. Adding a New Feature

1. **Config / Constants:** Add any limits or endpoints to `core/config/AppConfig.kt` (and `app/build.gradle.kts` `buildConfigField` if environment-specific).
2. **Domain:** Add/extend models in `domain/model/`, repository interfaces in `domain/repository/`, and business logic in `domain/usecase/`.
3. **Data / API:** If calling an HTTP API, create a typed service in `data/remote/api/` using `HttpApiClient` + `ApiResult<T>`, and wire it lazily in `di/AppContainer.kt`.
4. **UI:** Put reusable Compose widgets in `ui/<feature>/components/`, keep screen files thin, emit one-shot feedback via `UiEffect`, and add JUnit tests under `app/src/test/`.
