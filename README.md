# Orchard Bridge 0.1.0

Android USB host companion for testing a direct Vivo Y03 → iPhone 7 connection before attempting a native Linux boot workflow.

## Current milestone

- Native Android USB Host API device discovery.
- Apple USB vendor detection and DFU/recovery product identification.
- Android USB permission request.
- ISO/IMG file picker catalogue (catalogue only; no arbitrary image booting yet).
- No writes, flashing, repartitioning, jailbreak changes, or iOS modifications.

## Hardware target

- Android host: Vivo Y03 (USB-C, OTG required).
- Target: iPhone 7 (Apple A10).
- Cable: USB-C to Lightning with data support.

## Important limitations

An arbitrary PC ISO cannot simply be booted natively on iPhone 7. Native boot requires an image adapted for the iPhone's ARM64/A10 hardware and its boot chain. x86/x64 images would need emulation and may be very slow.

This first build only checks whether Android can enumerate the iPhone over USB. The host-side boot protocol is a separate engineering milestone and must be validated before any installer is added.

## Build

GitHub Actions workflow: .github/workflows/android.yml
