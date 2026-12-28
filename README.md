# Orchard Bridge 0.3.0

Android USB-host diagnostic companion for testing a Vivo Y03 → iPhone 7 connection before bootloader integration.

## 0.3.0

- Detects Apple USB VID 0x05AC, DFU PID 0x1227 and Recovery PID 0x1281.
- Shows current Android USB permission separately from event history.
- Adds a clear-log control so old denied events are not confused with current permission.
- Expands interface diagnostics with endpoint address, direction, transfer type and maximum packet size.
- Retains the read-only Android USB open/close probe.
- Keeps ISO/IMG selection as a catalogue only.

## Safety boundary

The probe only calls Android UsbManager.openDevice() and closes the connection. It does not claim interfaces, send control/bulk transfers, communicate with iBoot, send DFU commands, flash, repartition, jailbreak, or modify iOS.

libirecovery is not integrated yet. Its upstream implementation is a native C library with additional dependencies and a USB backend. Android support requires a separately built NDK/JNI and USB-backend port; this app does not claim that iBoot communication is implemented.

## Hardware

- Host: Vivo Y03 / Android 16 / USB OTG.
- Target: iPhone 7 / Apple A10.
- Cable: USB-C to Lightning with data support.

## Linux image limitation

An arbitrary PC ISO cannot be natively booted on iPhone 7. Native boot needs an image adapted for the iPhone's ARM64/A10 hardware and boot chain. x86/x64 images require emulation and may be very slow.

## Next milestone

Port and build the native communication layer, then validate a strictly read-only device-information query on the test iPhone. No boot, restore, flashing, partitioning, or environment-variable writes are included.
