# Orchard Bridge 0.4.0

Android USB-host companion for Vivo Y03 → iPhone 7.

## 0.4.0 native transport foundation

- Adds an Android NDK ARM64 target.
- Builds upstream libusb 1.0.27 from source with CMake.
- Adds JNI code that attempts to wrap the already-authorized Android UsbDeviceConnection file descriptor with libusb_wrap_sys_device().
- Adds a separate **Проверить native libusb** action.
- Sends no USB control, bulk, interrupt, DFU, or iBoot commands.

## Important status

This is the native USB transport compatibility milestone, **not a completed libirecovery integration**. Android's UsbDeviceConnection descriptor may not be accepted by libusb's usbfs backend on the Vivo firmware. A successful CI build validates compilation only; runtime compatibility must be established on the actual phone.

## Safety boundary

No restore, flashing, partitioning, jailbreak, bootloader modification, environment-variable writes, firmware upload, or boot commands are included. The original read-only Android open/close probe remains.

## Linux image limitation

An arbitrary PC ISO cannot be natively boot on iPhone 7. Native boot requires an image adapted for iPhone 7's ARM64/A10 hardware and boot chain.
