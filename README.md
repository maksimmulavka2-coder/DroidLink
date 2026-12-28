# Orchard Bridge 0.6.0

Android USB-host companion for Vivo Y03 → iPhone 7.

## 0.6.0 read-only DFU status probe

- Uses Android UsbManager and UsbDeviceConnection.
- Reads the standard USB device descriptor and reports VID, PID, and configuration count.
- Adds a standard USB DFU class GETSTATUS request for an Apple iPhone 7 detected in DFU mode.
- GETSTATUS is an IN status query. The app does not send firmware data, claim the interface, or issue state-changing DFU/iBoot requests.
- No libirecovery integration is claimed yet. Upstream libirecovery relies on libusb throughout its device discovery and transport code; Android requires a dedicated transport adaptation.

## Safety boundary

No restore, flashing, partitioning, jailbreak, bootloader modification, environment-variable writes, firmware upload, or boot commands are included.

## Linux image limitation

An arbitrary PC ISO cannot be natively booted on iPhone 7. Native boot requires an image adapted for iPhone 7's ARM64/A10 hardware and boot chain.
