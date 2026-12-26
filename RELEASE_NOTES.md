# SmartDial Release Notes

All notable changes across SmartDial Android builds (`com.smartdial.app`).

---

## v1.5.9 — Self-Hosted Spam Feed, Auto-Block Fix & Security Hardening (`versionCode = 10`)
*December 26, 2026*
- **APK:** [SmartDial-v1.5.9-release.apk (6.85 MB)](https://github.com/sakhanamit/SmartDial/raw/main/SmartDial-v1.5.9-release.apk) (`7,182,831` bytes)
- **SHA-256:** `05BE6DBEF4D6F0B29254814436A3BD51F47943C86BF505CBF455F0CFF4459711`
- **Self-Hosted Open Blocklist Feed (`spam_list.json`):**
  - Daily Wi-Fi `WorkManager` sync (`SpamBlocklistSyncWorker`) downloads the static public feed from GitHub (`ETag` / `304 Not Modified`, 2 MB cap) and matches 100% locally on-device.
  - Added `source` column (`USER`, `REMOTE_FEED`, `USER_ALLOWED`) via Room `MIGRATION_5_6` so contacts and call logs are preserved.
- **Fixed Auto-Blocking Bug on Restart:**
  - `DeviceTelephonySync` now maps `CallLog.Calls.REJECTED_TYPE` (normal declined calls) to `MISSED` instead of `BLOCKED`.
  - Unblocking or marking **Not Spam** clears all matching formatting variants (`+91`, `0`, hyphens) and persists a `USER_ALLOWED` override honored across restarts, feed syncs, and incoming call screening.
- **Security Hardening:**
  - Disabled app backups (`android:allowBackup="false"`), enforced HTTPS-only (`network_security_config.xml`, `usesCleartextTraffic="false"`), pinned `raw.githubusercontent.com` with redirects disabled for the spam feed worker, added R8 keep rule for `SpamBlocklistSyncWorker`, and capped `tel:` intent length to 32 characters.
- **Verification:** `33/33` unit tests passed; R8-shrunk release build succeeded (`assembleRelease`, skipping `lintVitalAnalyzeRelease` due to JDK 25 lint bug). Built with debug fallback signing key (`keystore.properties` not present locally).

---

## v1.5.8 — Latest Signed Release APK
*December 26, 2026*
- **APK:** [SmartDial-v1.5.8-release.apk (6.9 MB)](https://github.com/sakhanamit/SmartDial/raw/main/SmartDial-v1.5.8-release.apk) (`7,198,767` bytes)
- **SHA-256:** `BE470E6A57A0DA20949B91CFBBB7A1BE297DA98AD2EA272AC149BC25A7678077`
- **Release Tag:** [SmartDial-v1.5.8](https://github.com/sakhanamit/SmartDial/releases/tag/SmartDial-v1.5.8)
- **Repository & Landing Page Updates:**
  - Published `SmartDial-v1.5.8-release.apk` directly to `main` and updated `README.md`, `index.html`, and `RELEASE_NOTES.md` download links.
  - Applied GitHub repository polish (`.github/` CI workflow, Dependabot, issue & PR templates, `assets/smartdial-banner.svg`, `CONTRIBUTING.md`, `LICENSE`, and `SECURITY.md`).
  - Removed legacy `SmartDial-v1.5.3-source.zip` and stale local duplicates.

---

## v1.5.3 — Block/Spam Safety & Cleaner Headers (`versionCode = 9`)
*December 24, 2026*
- **APK:** [SmartDial-v1.5.3-release.apk (6.9 MB)](https://github.com/sakhanamit/SmartDial/releases/download/SmartDial-v1.5.3/SmartDial-v1.5.3-release.apk)
- **Release Page:** [SmartDial-v1.5.3](https://github.com/sakhanamit/SmartDial/releases/tag/SmartDial-v1.5.3)
- **Reverse Block & Spam in Call History:**
  - Blocked call log entries now display **Unblock** (removes from spam list, clears contact blocked status, and restores direction to `INCOMING` or `MISSED`).
  - Spam-marked entries now display **Not Spam** (clears spam flag and removes from spam list unless still blocked).
- **Accidental-touch protection:**
  - Added warning confirmation dialogs before **Block** and **Mark as Spam**.
  - Added an **Undo** snackbar immediately after confirming Block or Spam.
- **Cleaner top bars:** Removed the redundant top-right Settings gear icon from Recents, Contacts, and Favorites since Settings lives in the bottom navigation bar.
- **Verification:** `28/28` unit tests passed; signed R8-shrunk release build succeeded.

---

## v1.5.2 — Settings Bottom Tab (`versionCode = 8`)
*December 24, 2026*
- Replaced **Favorites** in the bottom navigation bar with **Settings** (gear icon): **Recents • Contacts • Dialer • Settings**.
- Tapping **Settings** opens the Settings sheet directly and highlights the active tab.

## v1.5.1 — Cleaner Incoming Call Screen (`versionCode = 7`)
*December 24, 2026*
- Removed the visual **"Announcing in … • Tap to mute"** pill from the incoming call screen while keeping spoken Indian-language caller announcements active in the background.

## v1.5.0 — 9:16 Full-Screen Cropper & Layout Fixes (`versionCode = 6`)
*December 24, 2026*
- **9:16 portrait rectangle cropper:** Replaced the circular crop guide with a 9:16 rectangle (with rule-of-thirds overlay) matching the full-screen incoming caller ID display.
- **Fixed incoming call button layouts:**
  - **Horizontal Swipe Slider:** Clamped thumb travel using `BoxWithConstraints`, added bidirectional **swipe left to decline** + **swipe right to accept**, and moved drag listeners onto stationary touch zones.
  - **Vertical Swipe Up/Down:** Added **swipe down to decline** and fixed gesture tracking stability.
  - **Side-by-Side & Floating Pills:** Improved spacing and Light/Dark contrast.
- **Cleaner Contacts & Settings:**
  - Removed Gmail/account badges next to contact rows (top account filter dropdown retained).
  - Removed Google Photos Search/Sync UI options and Simulate Incoming/Spam Call buttons from Settings and Recents.
  - Replaced three-dot (`⋮`) icons with gear icons.
- **Verification:** Added 2 unit tests for 9:16 crop geometry (`28/28` total passed).

## v1.4.0 — Ongoing Call Notification, Multi-Account & Compression (`versionCode = 5`)
*December 24, 2026*
- **Ongoing call notification with controls:** Active calls stay in the notification panel when pressing Home (promoted as a `phoneCall` foreground service) with a live chronometer and **Speaker**, **Mute**, and **End** buttons.
- **Circular-only Record button:** Removed the long `Record Call` pill bar above `End Call`.
- **Merged multi-number contacts:** 2+ numbers belonging to the same contact merge into one row with a `+N` badge and full list inside Contact Card.
- **Separate Google accounts in filter menu:** Users with multiple Google accounts see each account separately in the Contacts provider filter.
- **Clean Dialer:** Removed the top search bar, hid contacts until typing, and moved typed hyphen-free digits directly above the keypad.
- **Contacts bottom spacing fix:** Removed nested `Scaffold` to eliminate empty space above the bottom bar.
- **Collapsible accordion Settings:** All options stay tucked inside expandable sections (Themes under **Theme**, 11 languages nested under **Language**).
- **Tap any contact photo → Contact Card** across Contacts, Recents, Favorites, and Dialer suggestions.
- **Image optimization engine:** Proportionally resizes and compresses contact photos (EXIF normalization, WebP lossy on API 30+ / JPEG fallback targeting `~180 KB`) inside a silent backend 300-photo LRU cache.
- **Verification:** `26/26` unit tests passed.

## v1.3.0 — Contact Card, Provider Filters & Real-Device Fixes (`versionCode = 4`)
- Tapping a contact opens their **Contact Card**; delete action moved inside with warning confirmation.
- Removed demo/test seeded contacts and top spam banner.
- Added Phone / SIM / Google account filter dropdown and hidden backend 300-photo LRU cache.
- Fixed hyphen number matching (`+91` / `0` / last-10-digit canonical matching) and Recents action strip layout.

## v1.2.0 — Delete Warnings & Signed Release Build (`versionCode = 3`)
- Added delete warning dialogs, raised device contact sync limit to 5,000, deduplicated call logs, and configured local release signing + R8 shrinking.

## v1.0.0–v1.1.0 — Initial SmartDial Release (`versionCode = 1–2`)
- Kotlin + Jetpack Compose + Material 3 dialer with 4 themes, localized 50% bottom tray blur, 5-frame horizontal answer animation, enlarged `64dp` in-call controls, T9 search, call recording indicator, spam screening, Indian-language caller announcements, and Welcome/Permissions/Default Dialer onboarding gate.
