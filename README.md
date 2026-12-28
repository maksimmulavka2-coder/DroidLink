# Orchard Bridge 1.1.0

Android USB-host companion for Vivo Y03 → iPhone 7.

## 1.1.0 — read-only hardware identity

- Adds extraction of CPID and BDID from Android's Recovery USB string descriptor.
- Only non-unique hardware-family fields are displayed. The raw descriptor is not logged or retained because it may also contain unique identifiers.
- Keeps the fixed, read-only iBoot getenv build-version request.
- No arbitrary iBoot command input is exposed.

## Existing read-only checks

- Apple USB VID/PID detection for DFU and Recovery.
- DFU GETSTATUS.
- Recovery interface and endpoint metadata.
- Recovery interface claim/release check (no bulk data transfer).
- Fixed iBoot build-version query.
- CPID/BDID extraction from the USB string descriptor.

## Safety and limitations

This remains a small Android-native read-only protocol investigation, not a complete upstream libirecovery port. It does not upload files, boot Linux, write environment variables, reboot, restore, flash, repartition, or modify the boot chain. Each query runs only when the user taps its button.

An arbitrary PC ISO cannot be natively booted on iPhone 7. Native boot requires an image adapted for iPhone 7's ARM64/A10 hardware and boot chain.
