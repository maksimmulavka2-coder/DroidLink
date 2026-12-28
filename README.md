# Orchard Bridge 1.5.0

Android USB-host companion and automatic Linux ISO inspection tool for the iPhone 7 project.

## New in 1.5.0

- Inspects GZIP-compressed initrd candidates using a bounded in-memory scan (up to 32 MiB expanded data).
- Reports whether Linux modules, firmware paths, init scripts and DTB-like entries appear in the inspected CPIO archive.
- Does not extract files to storage, modify the ISO, or send anything to the iPhone.

- Select a Linux ISO from Android storage; no separate kernel download is needed just to inspect the image.
- Reads the ISO-9660 directory tree without extracting the image.
- Searches common paths and filenames for kernel candidates (vmlinuz, Image, zImage, bzImage), initrd/initramfs and DTB files.
- Reads small boot configuration text files for architecture hints such as ARM64/AArch64 or x86-64.
- Reports candidate paths and warns when the image appears to target a regular x86-64 PC.
- File access is read-only; the ISO is not modified or unpacked.

## Recognized hardware

CPID 0x8010 + BDID 0x08 is identified as iPhone 7 Global (iPhone9,1), board D10AP, SoC T8010 / A10.

## Current capabilities

- Apple USB VID/PID detection for DFU and Recovery.
- DFU GETSTATUS read-only query.
- Recovery interface and endpoint metadata inspection.
- Fixed read-only iBoot build-version query.
- CPID/BDID extraction with privacy filtering.
- Automatic ISO directory scan for kernel, initrd and DTB candidates.
- Bounded read-only inspection of GZIP/CPIO initrd contents.

## Important limitations

This app does **not** boot Linux or modify the iPhone. It does not upload boot payloads, change iBoot or the boot chain, repartition, restore, flash or reboot the device. Most desktop Linux ISOs are x86-64 and cannot be booted natively on the ARM64 iPhone 7.

The ISO scanner only locates likely files and reads architecture hints. It does not prove that a kernel or DTB supports D10AP. Native Linux still requires an iPhone-7-compatible ARM64 kernel, device tree, initramfs/root filesystem and a supported boot path.

All iPhone USB operations remain read-only. No firmware or boot-chain changes are performed.
