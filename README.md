# Orchard Bridge 0.5.0

Android USB-host companion for Vivo Y03 → iPhone 7.

## 0.5.0 Android USB descriptor probe

- Removes the libusb/JNI experiment because an Android UsbDeviceConnection file descriptor is not guaranteed to be a Linux usbfs descriptor.
- Uses Android's UsbManager and UsbDeviceConnection.
- Reads the raw USB device descriptor already exposed by Android and reports VID, PID, and configuration count.
- Does not claim the iPhone interface and does not send USB control, bulk, interrupt, DFU, or iBoot transfers.
- Builds as a regular Android APK without NDK or CMake.

## Important status

This is a read-only Android USB descriptor milestone, **not a libirecovery integration and not a Linux boot implementation**. The raw descriptor is supplied by Android's USB host stack; it is not a custom iBoot query. Device-specific compatibility must be confirmed on the Vivo Y03.

## Safety boundary

No restore, flashing, partitioning, jailbreak, bootloader modification, environment-variable writes, firmware upload, or boot commands are included.

## Linux image limitation

An arbitrary PC ISO cannot be natively booted on iPhone 7. Native boot requires an image adapted for iPhone 7's ARM64/A10 hardware and boot chain.
