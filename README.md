# Orchard Bridge 0.8.0

Android USB-host companion for Vivo Y03 → iPhone 7.

## 0.8.0 read-only Recovery inspection

- Adds Recovery-mode detection for Apple VID `0x05AC`, PID `0x1281`.
- Reads interface and endpoint metadata already exposed by Android's USB host stack.
- Does not open or claim a Recovery interface and does not send USB transfers or iBoot commands.
- DFU GETSTATUS remains available for Apple DFU PID `0x1227`.
- This is still not a completed upstream `libirecovery` integration and does not yet query iBoot device information.

## Safety boundary

No restore, flashing, partitioning, jailbreak, bootloader modification, environment-variable writes, firmware upload, or boot commands are included.

## Linux image limitation

An arbitrary PC ISO cannot be natively booted on iPhone 7. Native boot requires an image adapted for iPhone 7's ARM64/A10 hardware and boot chain.
