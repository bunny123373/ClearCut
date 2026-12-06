<div align="center">

<img src="app/src/main/res/drawable/ic_clearcut_logo_1796521938028.jpg" alt="ClearCut App Icon" width="112" height="112" style="border-radius: 24px;" />

# ClearCut

**On-Device Copyright Audio & Video Studio for Android**

*Real native `MediaCodec`, `MediaMuxer`, and 16-bit PCM DSP processing — zero cloud uploads, zero broad storage permissions, and lossless video stream preservation.*

<br />

![Platform](https://img.shields.io/badge/Android-API%2024%2B-1CE8B5?style=for-the-badge&logo=android&logoColor=080A0F)
![Language](https://img.shields.io/badge/Kotlin-2.4-6366F1?style=for-the-badge&logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-0EA5E9?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![Build](https://img.shields.io/badge/Gradle-9.3.1-02303A?style=for-the-badge&logo=gradle&logoColor=white)
![Processing](https://img.shields.io/badge/Engine-100%25%20On--Device-FF3B5C?style=for-the-badge)

<br />

<img src="app/src/main/res/drawable/img_studio_hero_1796521939201.jpg" alt="ClearCut Mastering Console" width="100%" />

</div>

---

## Overview

**ClearCut** is a native Android creator studio built with Kotlin and Jetpack Compose for cleaning copyrighted audio segments from local video (`MP4`, `MOV`, `MKV`) and audio (`MP3`, `M4A`, `WAV`, `AAC`, `OGG`, `FLAC`) files directly on your device.

Paste timestamps from YouTube Studio, mark ranges live while scrubbing the decoded PCM waveform, audition your edits in real time with the in-app **Edit-Preview Player**, and export clean **MP4**, **M4A (AAC 192 kbps)**, or **WAV (Lossless 16-bit PCM)** files ready for re-uploading.

---

## Core Capabilities

| Capability | Engine & Implementation |
| :--- | :--- |
| **Mute Claimed Ranges** | Silences exact copyright timestamp intervals with smooth 40 ms cosine fade-out/fade-in ramps to eliminate clicks while copying video streams losslessly. |
| **Remove Music (Voice DSP)** | Real stereo Mid-Side center-channel dominance gating paired with 2nd-order Butterworth speech bandpass EQ (`185 Hz – 4.2 kHz`) to attenuate stereo background music while keeping center-panned speech. |
| **Cut Out Claimed Ranges** | Physically removes copyrighted intervals and stitches clean video & audio segments together with re-anchored presentation timestamps and 12 ms splice fades. |
| **Strip Entire Audio Track** | Instant lossless remux via `MediaExtractor` → `MediaMuxer` producing a silent video with orientation metadata preserved. |
| **Replace Audio Track** | Swaps a video's copyrighted audio track with any user-selected clean `MP3`/`M4A`/`WAV` track while keeping the original video stream intact. |
| **Live Edit-Preview Player** | Dual-layer interactive timeline (decoded PCM waveform + dedicated crimson claim lane + timecode ruler) with real-time pre-export muting, cut auto-skipping, synchronized replacement audio playback, and **Prev / Next Claim** audition jumps. |
| **Media & Metadata Audit** | Extracts embedded container/ID3 tags (`Title`, `Artist`, `Album`, `Author`, `Composer`, `Bitrate`) and scans decoded PCM loudness & stereo width to flag high-music-energy intervals with one-tap import into claim ranges. |
| **Real-Time Export Telemetry** | Animated gradient shimmer progress bar with a 4-stage pipeline stepper (**Decode → Clean DSP → Mux / Encode → Save**) plus live timecode, speed (`x`), ETA, and output bytes written. |

---

## Signal Processing Pipeline

```mermaid
flowchart LR
    A[Local Video / MP3 Uri] --> B[MediaInspector & RealWaveformExtractor]
    B --> C[EditPreviewVideoPlayer<br/>Live Mute / Cut-Skip / Audio Sync]
    C --> D[RealMediaProcessor]
    D --> E[MediaExtractor + MediaCodec Decoder]
    E --> F[AudioDspEngine<br/>Cosine Mute · Mid-Side Vocal DSP · Splice Trim]
    F --> G{Output Target}
    G -->|Video| H[AAC 192k + Lossless Video MediaMuxer<br/>Clean MP4]
    G -->|Audio| I[AAC 192k M4A or 16-bit RIFF WAV]
    H --> J[MediaStore Movies/ClearCut + Share]
    I --> K[MediaStore Music/ClearCut + Share]
```

---

## Privacy & Zero-Permission Storage

ClearCut complies with modern Android Scoped Storage and Google Play policies — **no broad storage permissions** (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`) are requested:

- **Import:** Android Photo Picker (`PickVisualMedia.VideoOnly`) and Storage Access Framework (`OpenDocument`).
- **Export:** Public `MediaStore` (`Movies/ClearCut` & `Music/ClearCut` on Android 10+), app-scoped library storage, and SAF `CreateDocument` (**Save Copy**).
- **Share:** Scoped `FileProvider` URIs for sharing directly to YouTube, video editors, or cloud drives.

---

## Project Architecture

```text
app/src/main/java/com/example/
├── MainActivity.kt                        # Adaptive SaaS shell (NavigationBar / Tablet NavigationRail)
├── media/
│   ├── MediaModels.kt                     # Domain models, RemovalMode, ProcessingProgress, TimecodeUtils
│   ├── MediaInspector.kt                  # Real stream, codec, duration, rotation & thumbnail inspection
│   ├── RealWaveformExtractor.kt           # MediaExtractor + MediaCodec PCM RMS waveform decoder
│   ├── RealAudioAuditScanner.kt           # Embedded metadata extractor & stereo-width loudness scanner
│   ├── AudioDspEngine.kt                  # Biquad Butterworth EQ, Mid-Side vocal DSP, mute/trim & WAV writer
│   ├── RealMediaProcessor.kt              # Native Android decode → DSP → encode → remux export pipelines
│   └── MediaExportRepository.kt           # Local library, MediaStore publishing, SAF copy & FileProvider share
├── viewmodel/
│   └── StudioViewModel.kt                 # Unidirectional StateFlow state management & coroutine jobs
└── ui/
    ├── theme/                             # Slate-Obsidian SaaS palette & Space Grotesk / Plus Jakarta / JetBrains Mono
    ├── components/
    │   ├── MediaPlayerDeck.kt             # Real MediaPlayer controller with synchronized secondary audio track
    │   ├── EditPreviewVideoPlayer.kt      # In-app video player with copyright timeline & live edit preview
    │   ├── ExportProgressCard.kt          # Animated shimmer progress bar, 4-stage stepper & live telemetry
    │   └── StudioEditorControls.kt        # Mode selector, claim range manager, DSP slider & timestamp parser
    └── screens/
        ├── StudioScreen.kt                # SaaS Workspace dashboard (KPIs, dropzone) & active mastering workbench
        ├── AuditScreen.kt                 # Real metadata table & music-energy pattern detector
        └── ExportsScreen.kt               # Filterable Export Library with inline player, Share, Save Copy & Delete
```

---

## Building Locally

### Requirements
- **JDK 21** (Temurin / OpenJDK)
- **Gradle 9.3.1**
- **Android SDK** (`compileSdk 36.1`, `minSdk 24`, `targetSdk 36`)

### Run Unit & Robolectric Tests
```bash
gradle :app:testDebugUnitTest
```

### Build Debug APK
```bash
gradle :app:assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

### Build Signed Release APK
```bash
KEYSTORE_PATH=/path/to/my-upload-key.jks \
STORE_PASSWORD="your-store-password" \
KEY_PASSWORD="your-key-password" \
gradle :app:assembleRelease
```
Output: `app/build/outputs/apk/release/app-release.apk`

---

## GitHub Actions CI/CD

The included workflow (`.github/workflows/build-apk.yml`) automatically runs unit tests and builds a downloadable **Release APK** on every push to `main`/`master`, pull request, or manual **Run workflow** trigger.

### Downloading the Built APK
1. Open your GitHub repository home page and tap **Releases** on the right sidebar (or below the file list on mobile).
2. Download **`ClearCut-release.apk`** directly from the latest release (also available under **Actions → Build Release APK → Artifacts**).

### Configuring Production Release Signing (Optional)
To sign CI builds with your own permanent upload key instead of an ephemeral CI keystore, add these repository secrets under **Settings → Secrets and variables → Actions**:

| Secret | Description |
| :--- | :--- |
| `KEYSTORE_BASE64` | Base64-encoded `.jks` upload keystore (alias `upload`): `base64 -w 0 my-upload-key.jks` |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password for the `upload` alias |

---

<div align="center">
<sub>Built with Kotlin, Jetpack Compose, Material 3, and native Android MediaCodec / MediaMuxer APIs.</sub>
</div>
