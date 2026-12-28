# Orchard Bridge 0.9.0

Android USB-host companion for Vivo Y03 → iPhone 7.

## 0.9.0 Recovery interface access test

- Reads Recovery interface and endpoint metadata from Android USB descriptors.
- Adds a controlled claim/release test for a vendor-specific interface exposing both bulk IN and bulk OUT endpoints.
- The test opens the USB connection, claims the interface, immediately releases it, and closes the connection.
- No bulk transfers, iBoot commands, restore, flashing, or device-state changes are performed.
- DFU GETSTATUS remains a read-only operation for Apple DFU PID `0x1227`.

This is not a completed upstream `libirecovery` integration and does not yet communicate using the iBoot protocol.

## Safety boundary

No restore, flashing, partitioning, jailbreak, bootloader modification, environment-variable writes, firmware upload, or boot commands are included.

## Linux image limitation

An arbitrary PC ISO cannot be natively booted on iPhone 7. Native boot requires an image adapted for iPhone 7's ARM64/A10 hardware and boot chain.
