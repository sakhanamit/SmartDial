# Contributing to SmartDial

Thank you for contributing to **SmartDial**! Contributions, bug reports, and UI/UX polish ideas are welcome.

## Development Setup

1. **Fork & clone** the repository:
   ```bash
   git clone https://github.com/<your-username>/SmartDial.git
   cd SmartDial
   ```
2. **Requirements:**
   - Android Studio Ladybug+ (or JDK 17+)
   - Android SDK 35 (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`)
3. **Build & run unit tests:**
   ```bash
   ./gradlew testDebugUnitTest assembleDebug --no-daemon
   ```

## Guidelines

- Follow standard **Kotlin + Jetpack Compose + Material 3** conventions and keep state inside `DialerViewModel` (`StateFlow`).
- Support both **Light** and **Dark OLED** themes with accessible contrast (`onBackground`, `onSurface`, `LocalSmartDialColors`).
- Do **not** commit `local.properties`, `keystore.properties`, `*.jks`, `*.keystore`, or personal contact/call-log data.
- Keep pull requests focused and include unit tests in `app/src/test/` for any new pure-Kotlin logic (matching, formatting, crop math, image optimization).

## Submitting a Pull Request

1. Create a feature branch: `git checkout -b feat/short-description`
2. Verify `./gradlew testDebugUnitTest assembleDebug --no-daemon` passes locally.
3. Open a pull request describing what changed, why, and screenshots for UI changes.
