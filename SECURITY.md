# Security Policy

## Supported Versions

| Version | Supported |
| --- | --- |
| `1.5.x` | :white_check_mark: Active security & bug fixes |
| `< 1.5.0` | :x: Please upgrade to the latest release |

## Reporting a Vulnerability

If you discover a security or privacy vulnerability in **SmartDial**, please **do not** open a public issue with sensitive details or exploit steps.

1. Use **GitHub Private Vulnerability Reporting** (`Security` → `Report a vulnerability`) on [sakhanamit/SmartDial](https://github.com/sakhanamit/SmartDial/security), **or**
2. Contact the maintainer privately via GitHub profile `@sakhanamit`.

Please include:
- A clear description of the issue and affected Android version / device model.
- Steps to reproduce or a minimal proof of concept.
- Potential impact (permissions, call logs, contacts, local storage, notifications).

We aim to acknowledge reports within **72 hours** and share a remediation timeline as soon as verified.

## Privacy & Security Architecture

- **On-device storage only:** Contacts, call history, spam lists, and call recording metadata live locally in Room (`SmartDialDatabase`), and preferences live in Jetpack DataStore.
- **No ads or analytics SDKs:** SmartDial contains zero ad networks or third-party tracking SDKs.
- **Minimal runtime permissions:** Requested transparently during onboarding only for core dialer, contacts, call history, audio, and ongoing call notification features.
- **Protected signing credentials:** Release keystores (`*.jks`, `*.keystore`) and `keystore.properties` are strictly gitignored and never committed to the repository.
- **Hardened release builds:** Signed release APKs enable R8 minification and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`).
