# SmartDial — Android Phone Dialer

A modern, fast, production-ready Android phone dialer built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **DataStore**, and the **Android Telecom framework** (`InCallService` + `CallScreeningService`).

**Latest Release:** `v1.5.3` (`versionCode = 9`, signed R8-shrunk APK, `6.9 MB`)
- **Direct APK Download:** [SmartDial-v1.5.3-release.apk (Google Drive)](https://drive.google.com/file/d/1IsSiQrY95UnyGGPUGckKGzWo4SYVuGoP/view?usp=drivesdk)
- **Project Folder Backup:** [SmartDial Project Folder (Google Drive)](https://drive.google.com/drive/folders/158PRLr982dAVFbcUDxCdiJ5nSvMfgybP)
- **Release Notes:** [RELEASE_NOTES.md](RELEASE_NOTES.md)
- **Landing Page:** [index.html](index.html)

---

## Highlights & Features

### Incoming & Active Call Experience (`CallScreen.kt`, `CallButtonLayouts.kt`)
- **Full-screen caller ID** with crisp, unblurred 9:16 portrait photos (no announcement banner clutter on the incoming screen).
- **50% opacity glassmorphic blur strictly confined to the bottom control tray** (`BlurredBottomTray.kt`), plus optional full-screen blur comparison mode in Settings.
- **4 working incoming call button layouts** with stationary touch containers so gestures never jitter:
  - Side-by-Side Circular (with pulsing Accept ring)
  - Horizontal Swipe Slider (swipe right to accept, swipe left to decline, or tap either)
  - Vertical Swipe Up/Down (swipe up to accept, swipe down to decline, or tap either)
  - Floating Pill Buttons
- **5-frame horizontal call-connection transition** (`INCOMING` → `ANSWERING` → `MORPHING` → `CONNECTING` → `CONNECTED`).
- **Enlarged `64dp` in-call control buttons**: Mute, Keypad (DTMF sheet), Speaker, Hold, Add Call, circular Record button, Video, Block, and prominent End Call pill. (Long `Record Call` bar removed for a cleaner tray.)
- **Ongoing call notification with controls** (`CallNotificationManager.kt`, `CallNotificationActionReceiver.kt`): Pressing Home during a call keeps it visible in the notification panel (foreground `phoneCall` service for Telecom calls) with a live chronometer timer and **Speaker**, **Mute**, and **End** buttons.

### Call History & Spam Safety (`RecentsScreen.kt`)
- Filter chips (`All`, `Missed`, `Spam`, `Recorded`) with clean direction icons, duration, timestamps, `REC` badges, and quick callback.
- **Warning confirmation dialogs** before **Block** or **Spam** to prevent accidental touches.
- **Undo snackbar** right after blocking or marking spam.
- **Persistent reverse actions** (`Unblock` / `Not Spam`) inside the expanded action strip so any entry can be reversed later.
- Full-width equal-weight 4-column action strip (`Recording`, `Block`/`Unblock`, `Spam`/`Not Spam`, `Delete`).
- Tap any contact photo to open their Contact Card (or save an unsaved number directly).

### Contacts & 9:16 Full-Screen Photo Cropper (`ContactsScreen.kt`, `ContactCardSheet.kt`, `PhotoCropDialog.kt`)
- **Merged multi-number contacts**: Contacts with 2+ phone numbers appear under one name (with a `+N` badge); all numbers are shown inside the Contact Card with individual Call & Message actions.
- **Multi-Google-account filtering**: Dynamic account filter dropdown (`All`, `Phone`, `SIM`, plus each Google account separately) without cluttering individual contact rows with Gmail/account badges.
- **Contact Card editing**: Tapping a contact row or photo opens their Contact Card. Deleting a contact lives strictly inside the Contact Card with a confirmation warning dialog.
- **In-app 9:16 portrait cropper**: Selecting a contact photo opens a full-screen 9:16 rectangle cropper with rule-of-thirds guides, pinch-to-zoom, slider zoom, and pan so what you frame matches the full-screen incoming caller ID display.
- **Image optimization engine** (`ImageOptimizationEngine.kt`): Compresses synced and cropped photos proportionally (EXIF orientation normalization, `1080px` long edge cap, adaptive WebP lossy on API 30+ / JPEG fallback targeting `~180 KB`) inside a silent backend LRU cache (capped at 300 photos).

### Smart T9 Dialer (`DialerScreen.kt`, `T9Matcher.kt`)
- Clean keypad with **no top search bar** and contacts hidden until you start typing.
- Typed digits displayed **hyphen-free** directly above the keypad numbers.
- Instant T9 name and multi-number matching (`+91` / `0` / last-10-digit aware) appearing cleanly above the typed number.

### Indian-Language Caller Name Announcements (`AnnouncementLanguage.kt`, `CallerAnnouncer.kt`)
- Spoken incoming caller announcements via Android `TextToSpeech` with audio ducking and automatic stop on answer/decline/end.
- Supports **English (India)** plus **10 Indian languages**: Hindi, Bengali, Telugu, Marathi, Tamil, Gujarati, Kannada, Malayalam, Punjabi, and Odia.
- Runs cleanly in the background during incoming calls with no visual announcement banner blocking the caller photo.

### Navigation & Settings (`BottomNavBar.kt`, `SettingsSheet.kt`)
- Clean 4-tab bottom navigation bar: **Recents • Contacts • Dialer • Settings** (no top-right Settings gear clutter on individual screens).
- **Neat collapsible accordion Settings**: All options stay hidden inside expandable sections (**Caller Name Announcement** with nested **Language** list, **Theme**, **Incoming Call Layout**, **Glassmorphic Blur**, **Calling & Spam**, and **Device Sync & Setup**).
- **4 adaptive themes**: Light, Dark OLED, Gradient / Aurora, and Minimalist Material You (persisted with DataStore).
- **Onboarding gate** (`OnboardingScreen.kt`): Welcome screen → runtime permissions → mandatory Default Dialer (`ROLE_DIALER`) prompt before entering the main app.

---

## Architecture

| Layer | Key Files |
|---|---|
| **UI (Compose + Material 3)** | `MainActivity.kt`, `CallActivity.kt`, `DialerScreen.kt`, `ContactsScreen.kt`, `RecentsScreen.kt`, `ContactCardSheet.kt`, `PhotoCropDialog.kt`, `SettingsSheet.kt`, `CallScreen.kt`, `OnboardingScreen.kt` |
| **ViewModel & State** | `DialerViewModel.kt` (`StateFlow` + `combine` over Room, DataStore, and `T9Matcher`) |
| **Local Storage** | `SmartDialDatabase.kt` (Room v5), `Entities.kt`, `Daos.kt`, `UserPreferencesRepository.kt` (DataStore) |
| **Media & Optimization** | `ImageOptimizationEngine.kt`, `ContactPhotoCacheManager.kt` (silent 300-photo backend LRU cache) |
| **Telephony & Notifications** | `SmartDialInCallService.kt`, `SmartDialScreeningService.kt`, `CallManager.kt`, `CallNotificationManager.kt`, `CallNotificationActionReceiver.kt`, `CallerAnnouncer.kt`, `DeviceTelephonySync.kt` |
| **Search & Formatting** | `T9Matcher.kt`, `Formatters.kt` (hyphen-free number display & matching) |

---

## Build & Test

Requires **JDK 17+** and **Android SDK 35** (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`).

```bash
# Run unit tests + build debug APK
./gradlew testDebugUnitTest assembleDebug --no-daemon

# Build signed release APK (requires local keystore.properties + *.jks — gitignored)
./gradlew testDebugUnitTest assembleRelease --no-daemon
```

**Verified test suite (`v1.5.3`):** **28/28 unit tests passed**
- `CallerAnnouncementTest` (3/3)
- `FormattersTest` (4/4)
- `ImageOptimizationEngineTest` (7/7 — aspect ratio, non-upscaling, sampling, savings, 9:16 crop guide & clamped bounds)
- `SmartPhotoMatcherTest` (6/6)
- `T9MatcherTest` (8/8 — including hyphen-free, `+91`/`0`, and merged additional numbers)

> Note: Private signing files (`smartdial-release.jks`, `keystore.properties`) and `local.properties` are excluded from git via `.gitignore`.
