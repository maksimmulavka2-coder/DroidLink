# Orchard Bridge 1.2.0

Android USB-host companion for Vivo Y03 → iPhone 7.

## 1.2.0 — hardware profile recognition

- Recognizes the verified hardware identity CPID 0x8010 + BDID 0x08 as iPhone 7 Global (iPhone9,1), board D10AP, SoC T8010 / A10.
- Shows the detected hardware profile in the main screen.
- Unknown CPID/BDID combinations remain explicitly unknown; the app does not guess a model.
- Keeps the existing read-only Recovery and DFU inspection functions.

## Project direction

The target is a lightweight ARM64 Linux environment for the iPhone 7 A10 platform. The next engineering work is platform feasibility: kernel/device-tree support, display, storage, USB and power management. The Android app is the host/controller; it is not itself an iPhone Linux bootloader.

## Current capabilities

- Apple USB VID/PID detection for DFU and Recovery.
- DFU GETSTATUS read-only query.
- Recovery interface and endpoint metadata inspection.
- Recovery interface claim/release check without bulk transfers.
- Fixed read-only iBoot build-version query.
- CPID/BDID extraction with privacy filtering.
- Verified recognition for CPID 0x8010 + BDID 0x08 only.

## Important limitations

This release does **not** boot Linux, install an operating system, upload a boot payload, modify iBoot, change the boot chain, repartition, restore, flash or reboot the iPhone. It does not claim that an arbitrary ISO can run on the iPhone.

A normal PC ISO (typically x86/x64) cannot be natively booted on the iPhone 7. The target needs a purpose-built ARM64 image and hardware-specific kernel/device-tree support. The recognized board identity is only the first hardware fact, not proof that a Linux boot path exists.

All device communication remains read-only. Do not use the app to experiment with firmware or boot-chain modifications.
