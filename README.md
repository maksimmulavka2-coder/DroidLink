# DroidLink 0.6.0

Native Android ↔ iPhone companion app for local Wi-Fi.

## Current features
- Local network device discovery with Bonjour / DNS-SD.
- Direct TCP transfer without Safari or browser pages.
- iPhone to Android photo transfer.
- Local two-way text chat while both apps are open.
- Android received-photo gallery and full-screen viewer.

## Current limitations
- Chat history is currently in app memory and is not synchronized to cloud.
- Generic document/video sending, clipboard sync, and screen mirroring are not implemented yet.
- The iOS IPA is unsigned and requires a compatible installation/signing method.
- Both phones must be on the same local Wi-Fi network, and DroidLink must remain open.

Android APK and unsigned iOS IPA are built by separate GitHub Actions workflows.
