<p align="center">
  <img src="assets/smartdial-banner.svg" alt="SmartDial — Modern Android Phone Dialer" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/sakhanamit/SmartDial/releases">
    <img src="https://img.shields.io/badge/release-v1.5.9-0f766e?style=for-the-badge&logo=android&logoColor=white" alt="Latest Release v1.5.9" />
  </a>
  <a href="https://sakhanamit.github.io/SmartDial/">
    <img src="https://img.shields.io/badge/website-live-14b8a6?style=for-the-badge&logo=githubpages&logoColor=white" alt="Live Website" />
  </a>
  <img src="https://img.shields.io/badge/API-26--35-2dd4bf?style=for-the-badge&logo=android&logoColor=062120" alt="Android API 26 to 35" />
  <img src="https://img.shields.io/badge/Kotlin-2.0.21-7f52ff?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.0.21" />
  <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285f4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/license-MIT-0f766e?style=for-the-badge" alt="MIT License" />
  </a>
</p>

<p align="center">
  <strong>A modern, fast, privacy-first Android phone dialer</strong> built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, and Android Telecom.<br />
  <a href="https://github.com/sakhanamit/SmartDial/raw/main/SmartDial-v1.5.9-release.apk"><strong>Download APK (v1.5.9)</strong></a>
  &bull;
  <a href="https://sakhanamit.github.io/SmartDial/"><strong>Live Website</strong></a>
  &bull;
  <a href="RELEASE_NOTES.md"><strong>Release Notes</strong></a>
  &bull;
  <a href="SECURITY.md"><strong>Security</strong></a>
</p>

---

## Why SmartDial?

| Feature | What You Get |
| --- | --- |
| **9:16 Full-Screen Caller ID** | Crisp, unblurred portrait incoming calls with a built-in **9:16 rectangle cropper** (rule-of-thirds guides, pinch zoom & pan) and automatic WebP/JPEG size optimization. |
| **Glassmorphic Bottom Tray** | Real 50% opacity frosted blur **strictly confined to the bottom control tray** (`RenderEffect` on Android 12+), keeping the caller photo sharp. |
| **4 Working Call Layouts** | Side-by-Side Circular (pulsing Accept ring), bidirectional Horizontal Swipe Slider, Vertical Swipe Up/Down, and Floating Pills — built with stationary gesture zones. |
| **Ongoing Call Notification** | Pressing Home during a call keeps it visible in the notification panel (foreground `phoneCall` service) with a live chronometer timer and **Speaker**, **Mute**, and **End** buttons. |
| **Enlarged In-Call Controls** | Easy-to-tap `64dp` circular buttons (Mute, Keypad/DTMF, Speaker, Hold, Add Call, circular Record, Video, Block) + prominent End Call pill. |
| **Reversible Spam & Block** | Warning confirmation dialogs prevent accidental touches, an **Undo** snackbar reverses immediately, and **Unblock** / **Not Spam** stay available anytime in Call History. |
| **Smart T9 Dialer** | Zero top search bar clutter, contacts stay hidden until you dial, and hyphen-free numbers (`+91` / `0` / last-10-digit matching) sit cleanly above the keypad. |
| **Merged Multi-Number Contacts** | Multiple numbers for the same contact merge under one name (`+N` badge, full list inside Contact Card). Dynamic account filter supports multiple Google accounts separately. |
| **11 Indian TTS Languages** | Spoken incoming caller name announcements in **English (India)** + Hindi, Bengali, Telugu, Marathi, Tamil, Gujarati, Kannada, Malayalam, Punjabi, and Odia — with no banner clutter on the call screen. |
| **4 Adaptive Themes** | **Light**, **Dark OLED**, **Gradient / Aurora**, and **Minimalist Material You**, persisted with DataStore. |

---

## Architecture

```mermaid
flowchart LR
    UI["Jetpack Compose UI (Material 3)"] --> VM["DialerViewModel (StateFlow)"]
    VM --> Repo["DialerRepository"]
    VM --> Prefs["UserPreferencesRepository (DataStore)"]
    VM --> T9["T9Matcher"]
    VM --> CallMgr["CallManager"]
    Repo --> Room["SmartDialDatabase (Room v5)"]
    Repo --> Sync["DeviceTelephonySync"]
    CallMgr --> Telecom["SmartDialInCallService"]
    CallMgr --> Notif["CallNotificationManager"]
    CallMgr --> TTS["CallerAnnouncer (TTS)"]
    CallMgr --> Rec["CallRecorderManager"]
    Photos["ImageOptimizationEngine"] --> Cache["ContactPhotoCacheManager (LRU)"]
```

| Layer | Key Components |
| --- | --- |
| **UI** | `MainActivity.kt`, `CallActivity.kt`, `RecentsScreen.kt`, `ContactsScreen.kt`, `DialerScreen.kt`, `ContactCardSheet.kt`, `PhotoCropDialog.kt`, `CallScreen.kt`, `SettingsSheet.kt`, `OnboardingScreen.kt` |
| **Navigation** | Clean 4-tab bottom bar: **Recents &bull; Contacts &bull; Dialer &bull; Settings** |
| **Data & Cache** | `SmartDialDatabase.kt` (Room v5), `Entities.kt`, `Daos.kt`, `UserPreferencesRepository.kt`, `ImageOptimizationEngine.kt`, `ContactPhotoCacheManager.kt` |
| **Telephony** | `SmartDialInCallService.kt`, `SmartDialScreeningService.kt`, `CallManager.kt`, `CallNotificationManager.kt`, `CallNotificationActionReceiver.kt`, `CallerAnnouncer.kt` |

---

## Quick Start

### Install Release APK
1. Download **[SmartDial-v1.5.9-release.apk](https://github.com/sakhanamit/SmartDial/raw/main/SmartDial-v1.5.9-release.apk)** (`6.87 MB`, `versionCode = 15`, Android 8.0+, SHA-256: `6EBA3248E7015B88B9A413744FCF7FF37873AF52F5285B0DD0EAAF83A251F87E`).
2. Open the APK on your Android device and allow installation if prompted.
3. Complete the onboarding screen: grant permissions and set **SmartDial** as your default phone app.

### Build from Source
Requires **JDK 17+** and **Android SDK 35** (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`).

```bash
git clone https://github.com/sakhanamit/SmartDial.git
cd SmartDial

# Run unit tests and build debug APK
./gradlew testDebugUnitTest assembleDebug --no-daemon

# Build signed release APK (requires local keystore.properties + *.jks — gitignored)
./gradlew testDebugUnitTest assembleRelease --no-daemon
```

**Verified Test Suite (`v1.5.9`):** **47 / 47 unit tests passing**
- `CallerAnnouncementTest` (`3/3`) — Indian-language normal & spam announcement formatting
- `CallLogDeduplicationTest` (`4/4`) — call log deduplication across syncs
- `ContactDeduplicationTest` (`4/4`) — multi-account contact merging & duplicate prevention
- `ContactPhotoPersistenceTest` (`3/3`) — user-picked contact photo persistence
- `FormattersTest` (`4/4`) — hyphen-free number formatting & durations
- `ImageOptimizationEngineTest` (`7/7`) — proportional scaling, non-upscaling, sampling, savings, and 9:16 crop geometry
- `SmartPhotoMatcherTest` (`6/6`) — contact matching, account classification, and LRU cache trimming
- `SpamEngineTest` (`8/8`) — on-device spam scoring, TRAI series protection & `spam_blocklist.json` parsing
- `T9MatcherTest` (`8/8`) — name prefixes, initials, `+91`/`0`, hyphen-free & merged additional numbers

---

## Privacy & Security

- **100% local storage:** Contacts, call logs, spam lists, and preferences stay on your device (Room + DataStore).
- **Zero ads or telemetry SDKs.**
- **Hardened release builds:** R8 minification & resource shrinking enabled; signing keys strictly excluded via `.gitignore`.
- See [SECURITY.md](SECURITY.md) for responsible disclosure guidelines.

## Contributing & License

Contributions are welcome — read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.  
Released under the **[MIT License](LICENSE)** &copy; 2026 Amit Kumar (`sakhanamit`).
