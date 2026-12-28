# Orchard Bridge 1.0.0

Android USB-host companion for Vivo Y03 → iPhone 7.

## 1.0.0 — first read-only iBoot query

- Adds a fixed iBoot `getenv build-version` request in Recovery mode.
- Uses the USB control-transfer sequence used by upstream libirecovery: OUT request carrying the NUL-terminated command, then IN request for the response.
- The UI does not accept arbitrary iBoot commands.
- Displays USB descriptor index, interface number, and alternate setting separately to avoid confusing repeated interface numbers.
- Keeps the existing Recovery interface claim/release test and DFU GETSTATUS read.

## What this does not do

This is a small Android-native read-only protocol step, **not a complete upstream libirecovery port**. It does not upload files, boot Linux, write environment variables, reboot, restore, flash, repartition, or modify the boot chain. The iBoot query is performed only when the user taps its button.

## Linux image limitation

An arbitrary PC ISO cannot be natively booted on iPhone 7. Native boot requires an image adapted for iPhone 7's ARM64/A10 hardware and boot chain.
