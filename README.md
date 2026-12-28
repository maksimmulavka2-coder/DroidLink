# Orchard Bridge 0.2.0

Android USB-host diagnostic companion for testing a Vivo Y03 → iPhone 7 connection before any bootloader integration.

## 0.2.0

- Detects Apple USB vendor ID 0x05AC.
- Identifies DFU PID 0x1227 and Recovery PID 0x1281.
- Requests Android USB permission.
- Shows USB interface class/subclass/protocol and endpoint counts from Android device descriptors.
- Runs a read-only Android USB open/close probe.
- Keeps a short in-app diagnostic log.
- Keeps the ISO/IMG picker as a catalogue only.

## Safety boundary

The USB probe only calls Android UsbManager.openDevice() and closes the connection. It does not claim interfaces, send control/bulk transfers, communicate with iBoot, send DFU commands, flash, repartition, jailbreak, or modify iOS.

libirecovery is NOT included yet. Its upstream project is a C library for communication with iBoot/iBSS over USB and has native build dependencies. Android integration requires a separate NDK/JNI and USB-backend implementation; it must not be represented as complete until built and tested on the Vivo host.

## Hardware

- Host: Vivo Y03 / Android 16 / USB OTG.
- Target: iPhone 7 / Apple A10.
- Cable: USB-C to Lightning with data support.

## Linux image limitation

An arbitrary PC ISO cannot be natively booted on iPhone 7. Native boot needs an image adapted for the iPhone's ARM64/A10 hardware and boot chain. x86/x64 images require emulation and may be very slow.

## Next milestone

Investigate and implement a safe, read-only libirecovery device-information query over Android USB. No boot, restore, flashing, partitioning, or environment-variable writes are part of this milestone.
