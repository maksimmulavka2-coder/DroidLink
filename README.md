# Orchard Bridge 0.7.0

Android USB-host companion for Vivo Y03 → iPhone 7.

## 0.7.0 Android iRecovery transport foundation

- Adds `AndroidIRecoveryTransport`, a dedicated Android USB transport layer.
- Routes the DFU GETSTATUS read through this transport class.
- Uses Android `UsbManager` / `UsbDeviceConnection` directly.
- Does not pass Android's `fileDescriptor` to libusb: Android USB connection descriptors are not guaranteed to be usbfs file descriptors.
- Current supported operation is read-only DFU GETSTATUS for Apple VID `0x05AC`, DFU PID `0x1227`.
- This is the transport foundation for a future libirecovery port, not a completed upstream libirecovery integration. iBoot protocol support is not implemented yet.

## Safety boundary

No restore, flashing, partitioning, jailbreak, bootloader modification, environment-variable writes, firmware upload, or boot commands are included.

## Linux image limitation

An arbitrary PC ISO cannot be natively booted on iPhone 7. Native boot requires an image adapted for iPhone 7's ARM64/A10 hardware and boot chain.
