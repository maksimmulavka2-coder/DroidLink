# Orchard Bridge 1.3.0

Android USB-host companion and Linux ARM64 image inspection tool for the iPhone 7 project.

## New in 1.3.0

- Inspects selected files through Android's Storage Access Framework.
- Identifies common signatures: Linux ARM64 Image header, AArch64 ELF, Flattened Device Tree (DTB), CPIO newc, gzip/xz/zstd archives, ISO-9660 and ext2/3/4.
- Reads only a small prefix of each selected file; does not unpack archives or write to the source.
- Reports file size and a practical interpretation of what component may be present.
- A detected signature is not proof that the kernel, DTB or root filesystem is compatible with iPhone 7.

## Recognized hardware

CPID 0x8010 + BDID 0x08 is identified as iPhone 7 Global (iPhone9,1), board D10AP, SoC T8010 / A10.

## Current capabilities

- Apple USB VID/PID detection for DFU and Recovery.
- DFU GETSTATUS read-only query.
- Recovery interface and endpoint metadata inspection.
- Recovery interface claim/release check without bulk transfers.
- Fixed read-only iBoot build-version query.
- CPID/BDID extraction with privacy filtering.
- Linux image/component signature inspection on Android.

## Important limitations

This app does **not** boot Linux or modify the iPhone. It does not upload boot payloads, change iBoot or the boot chain, repartition, restore, flash or reboot the device. Arbitrary PC ISO files (usually x86/x64) are not native iPhone 7 boot images.

The target requires a purpose-built ARM64 kernel, a device tree compatible with D10AP, an initramfs/root filesystem and a supported boot path. This release helps inspect candidate files; it does not claim that such a complete boot path is already available.

All iPhone USB operations remain read-only. No firmware or boot-chain changes are performed.
