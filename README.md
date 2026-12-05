<div align="center">

<img src="docs/assets/stow-logo.svg" alt="Stow — Open-Source Android Video & Audio Downloader Logo" width="112" height="112" />

# Stow®

### Free, Open-Source, 100% On-Device Universal Media Downloader for Android

**Save videos, Reels, Shorts, photos, and MP3/M4A audio from 1,000+ platforms — powered by on-device `yt-dlp` + `FFmpeg`, with zero ads, zero logins, zero tracking, and zero cloud servers.**

[![Website](https://img.shields.io/badge/Website-omkarspace.github.io%2Fstow-FF4D1C?style=for-the-badge&labelColor=111214)](https://omkarspace.github.io/stow/)
[![Latest Release](https://img.shields.io/github/v/release/omkarspace/stow?style=for-the-badge&color=FF4D1C&labelColor=111214)](https://github.com/omkarspace/stow/releases/latest)
[![Android CI](https://img.shields.io/github/actions/workflow/status/omkarspace/stow/ci.yml?style=for-the-badge&label=CI&color=3CD08C&labelColor=111214)](https://github.com/omkarspace/stow/actions)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/omkarspace/stow/badge?style=for-the-badge)](https://scorecard.dev/viewer/?uri=github.com/omkarspace/stow)
[![License: MIT](https://img.shields.io/github/license/omkarspace/stow?style=for-the-badge&color=F2F0E9&labelColor=111214)](LICENSE)
[![Downloads](https://img.shields.io/github/downloads/omkarspace/stow/total?style=for-the-badge&color=FF4D1C&labelColor=111214)](https://github.com/omkarspace/stow/releases)
[![Android API](https://img.shields.io/badge/Android-10--15%20(API%2029--35)-F2F0E9?style=for-the-badge&labelColor=111214)](https://github.com/omkarspace/stow/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0%20%2B%20Compose-FF4D1C?style=for-the-badge&labelColor=111214)](https://kotlinlang.org)

<br /><br />

<a href="https://www.producthunt.com/products/stow-4?embed=true&amp;utm_source=badge-featured&amp;utm_medium=badge&amp;utm_campaign=badge-stow-4" target="_blank" rel="noopener noreferrer"><img alt="Stow - 100% on-device Android downloader for 1,000+ sites | Product Hunt" width="250" height="54" src="https://api.producthunt.com/widgets/embed-image/v1/featured.svg?post_id=1344993&amp;theme=dark&amp;t=1796494530154" /></a>

<br />

[**🌐 Official Website**](https://omkarspace.github.io/stow/) · [**↓ Download Latest APK**](https://github.com/omkarspace/stow/releases/latest) · [Supported Sites](https://omkarspace.github.io/stow/supported-sites/) · [Privacy Audit](https://omkarspace.github.io/stow/privacy/) · [FAQ](https://omkarspace.github.io/stow/faq/)

</div>

---

> **TL;DR — What is Stow?**
> **Stow** is a free, open-source Android video and audio downloader built with **Kotlin** and **Jetpack Compose**. Unlike ad-heavy downloader apps or web-based downloaders that route your links through remote servers, Stow runs **`yt-dlp`**, **`FFmpeg`**, and **`Aria2c`** **100% locally on your Android device**. It supports **1,000+ websites** (YouTube, Instagram, TikTok, X/Twitter, Reddit, Threads, Pinterest, Vimeo, SoundCloud, Twitch, and more), lets you pick exact video resolutions (`1080p`, `720p`, `480p`) or audio formats (`M4A`, `MP3 320 kbps`), embeds subtitles & album cover art, and organizes everything inside an optional biometrically locked **Library**.

---

## Interface Showcase

<div align="center">
  <a href="https://omkarspace.github.io/stow/">
    <img src="docs/assets/og-card.jpg" alt="Stow® — Tactile Hardware Open-Source Android Video & Audio Downloader" width="100%" />
  </a>
</div>

<br />

### App Screens

<div align="center">
  <img src="docs/assets/producthunt/02-quality-deck-1270x760.png" alt="Stow Thumb-First Dropzone and Visual Quality Deck — 4K HDR MKV, 1080p MP4, MP3 320k, FLAC, Clip Trim, Subtitles" width="100%" />
  <p><em><strong>Thumb-First Dropzone &amp; Visual Quality Deck</strong> — Clipboard link detection, quick format chips, native 4K HDR MKV / 1080p MP4 / MP3 320k / FLAC selection, clip trim, subtitles, and SponsorBlock.</em></p>
</div>

<br />

<div align="center">
  <img src="docs/assets/producthunt/03-stacks-vault-1270x760.png" alt="Stow Activity Stacks Queue and Biometric Media Vault with Docked Audio Mini-Player" width="100%" />
  <p><em><strong>Activity Stacks Queue &amp; Media Vault</strong> — Live throughput telemetry, grouped carousel/highlight stacks, full-bleed masonry Media Vault, docked audio mini-player, and biometric vault lock.</em></p>
</div>

*Designed with a **Tactile Hardware** visual identity (Ceramic `#F2F0E9`, Matte Charcoal `#111214`, Signal Vermilion `#FF4D1C`, dot-matrix canvas) using bundled offline **Space Grotesk**, **Plus Jakarta Sans**, and **JetBrains Mono** typography.*

---

## Why Stow?

| Capability | **Stow** | Typical Play Store Downloaders | Cloud / Web Downloaders |
| :--- | :---: | :---: | :---: |
| **100% On-Device (`yt-dlp` + `FFmpeg`)** | ✅ | ❌ | ❌ |
| **1,000+ Supported Websites** | ✅ | ❌ (1–3 sites) | ⚠️ Varies |
| **Zero Ads, Zero Popups, Zero Paywalls** | ✅ | ❌ | ❌ |
| **No Account / Login Required** | ✅ | ⚠️ Often | ✅ |
| **Resolution Picker + MP3/M4A Audio** | ✅ | ⚠️ Paid | ⚠️ Limited |
| **Subtitles & Cover Art Embedding** | ✅ | ❌ | ❌ |
| **1-Tap In-App `yt-dlp` Updates** | ✅ | ❌ | N/A |
| **Biometric Private Library Vault** | ✅ | ❌ | ❌ |
| **Open Source & Reproducible Checksums** | ✅ | ❌ | ❌ |

---

## Key Features

### Universal On-Device Engine (1,000+ Sites)
- **Embedded `yt-dlp` + `FFmpeg` + `Aria2c`:** Powered by `youtubedl-android`, extracting streams and muxing high-bitrate video + audio directly on your phone.
- **Smart Fallback for Photos & Carousels:** Automatically falls back to Stow's native photo/carousel extractor when a post contains static images (such as Instagram photo carousels).
- **1-Tap Engine Updates:** When a platform changes its API, tap **Update yt-dlp Engine** in **Settings** to pull the latest extractors directly inside the app — no APK reinstall required.

### Format & Quality Picker Bottom Sheet
- Preview the media thumbnail, real title, creator `@handle`, duration, and platform before downloading.
- Switch between **VIDEO** (`1080p`, `720p`, `480p` MP4 with estimated file sizes) and **AUDIO** (`M4A Original` or `MP3 320 kbps`).
- Toggle **Embed Subtitles** and **Embed Cover Art / Metadata** before hitting **Download Now**.

### Dedicated Concurrent Download Queue
- Up to **2 concurrent downloads** with live segmented progress bars, real-time download speed (`MB/s`), and ETA.
- **Cancel**, **1-tap Retry** on failures, **Clear Done**, and instant **Open** or **Share** once saved.
- Paste **multiple URLs** (one per line) to batch-queue downloads automatically.

### Full-Bleed Media Library & Biometric Vault
- Clean **2-column `4:5` full-bleed grid** displaying duration badges, real titles, `@creator`, and file size.
- Filter by **All**, **Video**, **Audio**, **Photo**, **Favorites**, or custom `#collection` tags.
- Search instantly by **title**, **caption**, **`@creator`**, **platform**, or **tag**.
- Long-press for **multi-select bulk Share or Delete** (with Undo snackbar), plus optional **Fingerprint / Face / PIN Vault Lock**.

### Zero-Friction Android Integrations
- **Android Share Sheet:** Share any link from YouTube, Instagram, TikTok, X, or Reddit directly to **Stow** to open the Format Picker overlay (or enable **Instant 1-Tap Share Save** in Settings).
- **Clipboard Auto-Detect & Quick Settings Tile:** Detect copied links on focus or use the Android Quick Settings tile (*"Paste & Save"*).
- **Power-User Controls:** Custom Gallery album subfolder (`Movies/Stow`, `Music/Stow`), custom file naming (`Stow_Title` / `Creator_Title`), **Wi-Fi Only** guard, JSON library metadata backup, and an in-app **Extraction Log**.

---

## Supported Platforms

Stow supports **1,000+ websites** via `yt-dlp` plus native photo/carousel fallback, including:

- **Video & Shorts:** YouTube, YouTube Shorts, Vimeo, Twitch clips, Dailymotion, Bilibili, Loom
- **Social Media:** Instagram (Reels, Posts, Carousels), TikTok, X (Twitter), Reddit (auto-muxed video + audio), Threads, Facebook, Pinterest, Bluesky
- **Audio & Music:** SoundCloud, Bandcamp, Mixcloud, YouTube Music (extractable as `.m4a` or `.mp3`)

---

## Installation

1. Go to the [**Latest GitHub Release**](https://github.com/omkarspace/stow/releases/latest).
2. Download the APK matching your phone's architecture:
   - **`stow-v3.2.1-arm64-v8a.apk`** — Recommended for almost all modern Android phones (2018+).
   - **`stow-v3.2.1-armeabi-v7a.apk`** — Older 32-bit Android devices.
   - **`stow-v3.2.1-x86_64.apk`** — Android emulators / Chromebooks.
3. Open the downloaded `.apk` and allow *"Install from this source"* if prompted.
4. *(Optional)* Verify APK authenticity before installing:
   ```bash
   # Verify SHA-256 checksum
   sha256sum -c checksums.txt

   # Verify cryptographic GitHub Build Provenance (Sigstore)
   gh attestation verify stow-v3.2.1-arm64-v8a.apk --repo omkarspace/stow
   ```

### Auto-Updates via Obtainium
Track Stow directly from GitHub Releases in [**Obtainium**](https://github.com/ImranR98/Obtainium) by adding `https://github.com/omkarspace/stow` — Obtainium automatically picks your device's ABI APK (`arm64-v8a` / `armeabi-v7a` / `x86_64`).

### ReVanced External Downloader Integration
In **YouTube ReVanced**: go to **Settings → ReVanced → Player → External downloads → Downloader package name** and enter:
```text
com.cleansaver.app
```
Tapping the download button in ReVanced will open Stow's Format Picker overlay directly.

> **Requirements:** Android 10 or higher (`minSdk 29`, `targetSdk 35`).

---

## Architecture & Tech Stack

> See **[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)** for the full folder structure, API layer, error handling, state management, and contributor guide.

```mermaid
flowchart LR
    U[User / Share Sheet / Clipboard] --> UI[Jetpack Compose UI\nHome · Queue · Library · Settings]
    UI --> VM[ViewModels + StateFlow]
    VM --> Q[DownloadQueueManager\n2-Slot Semaphore]
    Q --> YT[YtDlpEngine\nyt-dlp + FFmpeg + Aria2c]
    VM --> FB[Legacy Photo/Carousel\nExtractor Chain]
    YT --> MS[MediaStoreWriter\nMovies / Music / Pictures]
    FB --> MS
    MS --> DB[(Room SQLite v3\nLibrary + Metadata)]
```

- **Language & UI:** Kotlin 2.0, Jetpack Compose (Material 3), bundled offline fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`)
- **Media Engine:** `io.github.junkfood02.youtubedl-android:0.18.1` (`library`, `ffmpeg`, `aria2c`), AndroidX Media3 ExoPlayer
- **Storage & Persistence:** Android Scoped Storage (`MediaStore`), Room Database, Jetpack DataStore Preferences
- **Networking & Images:** OkHttp 4, Kotlinx Serialization, Coil + `coil-video`
- **Security:** AndroidX Biometric (`BiometricPrompt`), ProGuard/R8 shrinking

---

## Building from Source

```bash
# 1. Clone the repository
git clone https://github.com/omkarspace/stow.git
cd stow

# 2. Run unit tests
./gradlew test

# 3. Build split Debug APKs (arm64-v8a, armeabi-v7a, x86_64)
./gradlew assembleDebug
```

Generated APKs will be located in `app/build/outputs/apk/debug/`.

---

## Privacy, Security & Permissions

- **100% Client-Side:** Every link is resolved and downloaded directly between your device and the public media host (using your own residential IP — never routed through cloud servers).
- **Zero Telemetry & Zero Trackers:** No Firebase Analytics, no Crashlytics, no ad SDKs, no Google Play Services, and Google's encrypted `dependenciesInfo` APK metadata blob is stripped at build time.
- **Zero Logins Required:** Works immediately on install. Optional local `cookies.txt` import stays 100% on-device with 1-tap deletion.
- **Incognito Mode & Hardened Biometric Vault:** Save directly to Gallery without logging history, and lock the Library behind biometrics with `FLAG_SECURE` screen-capture protection and automatic background re-lock.
- **Scoped Storage Only:** Uses Android's official `MediaStore` API — no `MANAGE_EXTERNAL_STORAGE` permission.
- **Verifiable Releases & Security Policy:** Every release is built transparently in GitHub Actions with SHA-256 checksums and Sigstore build provenance attestations. See [SECURITY.md](SECURITY.md) for verification commands and vulnerability disclosure.

| Permission | Why Stow Needs It |
| :--- | :--- |
| `INTERNET` | Download media streams and optional in-app `yt-dlp` updates directly on-device. |
| `ACCESS_NETWORK_STATE` | Enforce your **Wi-Fi Only** preference before starting downloads. |
| `POST_NOTIFICATIONS` | Show live download progress and completion Open/Share actions (Android 13+). |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_DATA_SYNC` | Keep active downloads alive in the background without Android killing them (with Android 15 `onTimeout()` safety). |

---

## Frequently Asked Questions

<details>
<summary><strong>Is Stow free and open-source?</strong></summary>

Yes. Stow is 100% free, open-source, and ad-free. You can inspect the entire Kotlin/Compose codebase in this repository or build the APK yourself from source.
</details>

<details>
<summary><strong>Which APK file should I download from GitHub Releases?</strong></summary>

Download **`stow-v3.2.1-arm64-v8a.apk`** (the `arm64-v8a` build from the latest release) for virtually any Android phone released in the last 7+ years. Use `armeabi-v7a` only for older 32-bit devices, or `x86_64` for Android emulators.
</details>

<details>
<summary><strong>Why does a link fail to download on a specific site?</strong></summary>

Social platforms frequently update their web endpoints. Open **Settings → Engine & maintenance → Update yt-dlp Engine** to pull the latest `yt-dlp` extractors directly inside Stow without waiting for a new app release. Note that private accounts, login-walled posts, and ephemeral Instagram Stories are intentionally not supported.
</details>

<details>
<summary><strong>Can Stow download audio-only MP3 or M4A files?</strong></summary>

Yes. After pasting or sharing a link, switch to the **AUDIO** tab in the Format Picker Bottom Sheet and choose either **M4A (Original)** or **MP3 (320 kbps)** with optional embedded cover art. Files are saved to `Music/Stow`.
</details>

<details>
<summary><strong>Does Stow send my pasted URLs to any third-party server?</strong></summary>

No. All extraction and downloading runs locally on your Android device via embedded `yt-dlp` and `FFmpeg`.
</details>

---

## Contributing

Contributions, bug reports, and pull requests are welcome!
1. Fork the repository and create a feature branch (`git checkout -b feat/my-feature`).
2. Run `./gradlew test` to make sure unit tests pass.
3. Open a Pull Request describing your changes.

## Disclaimer

Stow is an independent open-source utility and is not affiliated with, endorsed by, or connected to YouTube, Google, Meta (Instagram/Threads/Facebook), TikTok, X, Reddit, Pinterest, or any other platform. Please respect content creators' intellectual property, copyright laws, and platform terms of service, and only save media you have permission to use.
