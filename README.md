# Orchard Bridge 1.6.0

Android companion for preparing Linux components for the iPhone 7 Qualcomm (D10).

## 1.6.0

- Replaced the diagnostic-first home screen with a Linux preparation dashboard.
- Added a dedicated GitHub Actions workflow that builds Orchard's Apple 16K kernel platform for device D10.
- The workflow compiles the kernel image, D10 device tree, and kernel modules from the official OrchardLinux source lock.
- Publishes a tar.gz artifact with build information and SHA-256 checksums.

## Target

- Device: iPhone 7 Qualcomm, iPhone9,1
- Board: D10
- SoC: Apple A10 / T8010
- Kernel platform: apple-16k
- Device tree: t8010-d10

## Build the Linux kernel components

Open the **Orchard D10 Linux kernel** workflow in GitHub Actions. The workflow builds the kernel and D10 device tree from the official Orchard recipes and publishes the artifact **Orchard-D10-Linux-kernel**.

The artifact contains:
- `Image.gz` — ARM64 Linux kernel image
- `d10.dtb` — device tree for iPhone 7 Qualcomm
- `dtbs/` — platform device trees
- `lib/modules/` — staged kernel modules
- `config`, `kernel.release`, `BUILD-INFO.txt`, `SHA256SUMS`

## Debian ISO

Keep the existing Debian 13 ARM64 ISO. It is a possible userspace/root-filesystem base; it does not need to be downloaded again. The Debian installer kernel in that ISO is generic and is not a replacement for the D10-specific Orchard kernel.

## Important limits

This project currently prepares Linux kernel components only. The artifact is not a complete bootable installation and does not include an installer or boot payload. The Android app does not repartition, flash, restore, reboot, or modify the iPhone's boot chain. Building a kernel and DTB does not by itself prove that Linux can be installed or started from this app.

Orchard's device documentation and source recipes are maintained by OrchardLinux:
- https://orchardlinux.org/devices/iphone-7-qualcomm/
- https://github.com/OrchardLinux/orchard
- https://github.com/OrchardLinux/linux
