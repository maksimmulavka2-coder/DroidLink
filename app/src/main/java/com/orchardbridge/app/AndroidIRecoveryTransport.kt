package com.orchardbridge.app

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager

/**
 * Android USB transport foundation for the future libirecovery port.
 *
 * This deliberately exposes read-only operations only. It does not implement
 * iBoot commands, firmware upload, restore, reboot, environment writes, or
 * boot-chain modification. Android UsbDeviceConnection is used directly;
 * its fileDescriptor is NOT passed to libusb.
 */
class AndroidIRecoveryTransport(private val usbManager: UsbManager) {

    data class DfuStatus(
        val status: Int,
        val pollTimeoutMs: Int,
        val state: Int,
        val stringIndex: Int
    )

    sealed class Result<out T> {
        data class Success<T>(val value: T) : Result<T>()
        data class Failure(val message: String) : Result<Nothing>()
    }

    fun getDfuStatus(device: UsbDevice): Result<DfuStatus> {
        if (!usbManager.hasPermission(device)) {
            return Result.Failure("USB permission is not granted")
        }
        if (device.vendorId != 0x05AC || device.productId != 0x1227) {
            return Result.Failure("Device is not an Apple iPhone 7 in DFU mode")
        }
        if (device.interfaceCount < 1) {
            return Result.Failure("DFU interface is missing")
        }

        val intf = device.getInterface(0)
        if (intf.interfaceClass != 0xFE || intf.interfaceSubclass != 0x01) {
            return Result.Failure("USB interface is not DFU class 0xFE/0x01")
        }

        val connection = try {
            usbManager.openDevice(device)
        } catch (e: Exception) {
            return Result.Failure("Could not open USB device: ${e.message ?: e.javaClass.simpleName}")
        } ?: return Result.Failure("Android returned a null USB connection")

        return try {
            val bytes = ByteArray(6)
            // USB DFU GETSTATUS: device-to-host, class, interface.
            // Recipient-interface is the USB request recipient value 0x01.
            val count = connection.controlTransfer(
                UsbConstants.USB_DIR_IN or UsbConstants.USB_TYPE_CLASS or 0x01,
                0x03,
                0,
                intf.id,
                bytes,
                bytes.size,
                1500
            )
            if (count != 6) {
                Result.Failure("DFU GETSTATUS returned $count bytes; expected 6")
            } else {
                val timeout = (bytes[1].toInt() and 0xFF) or
                    ((bytes[2].toInt() and 0xFF) shl 8) or
                    ((bytes[3].toInt() and 0xFF) shl 16)
                Result.Success(
                    DfuStatus(
                        status = bytes[0].toInt() and 0xFF,
                        pollTimeoutMs = timeout,
                        state = bytes[4].toInt() and 0xFF,
                        stringIndex = bytes[5].toInt() and 0xFF
                    )
                )
            }
        } catch (e: Exception) {
            Result.Failure("DFU GETSTATUS failed: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            connection.close()
        }
    }

    data class RecoveryEndpoint(
        val address: Int,
        val direction: Int,
        val type: Int,
        val maxPacketSize: Int
    )

    data class RecoveryInterface(
        val descriptorIndex: Int,
        val id: Int,
        val alternateSetting: Int,
        val interfaceClass: Int,
        val interfaceSubclass: Int,
        val interfaceProtocol: Int,
        val endpoints: List<RecoveryEndpoint>
    )

    data class RecoveryInfo(val interfaces: List<RecoveryInterface>)

    /**
     * Reads interface/endpoint metadata already exposed by Android's USB host
     * stack. It does not open a connection, claim an interface, or send iBoot
     * commands or any USB transfer.
     */
    fun inspectRecoveryInterfaces(device: UsbDevice): Result<RecoveryInfo> {
        if (!usbManager.hasPermission(device)) {
            return Result.Failure("USB permission is not granted")
        }
        if (device.vendorId != 0x05AC || device.productId != 0x1281) {
            return Result.Failure("Device is not an Apple device in Recovery mode (PID 0x1281)")
        }
        if (device.interfaceCount < 1) {
            return Result.Failure("Recovery device exposes no USB interfaces")
        }

        val interfaces = (0 until device.interfaceCount).map { index ->
            val intf = device.getInterface(index)
            val endpoints = (0 until intf.endpointCount).map { endpointIndex ->
                val endpoint = intf.getEndpoint(endpointIndex)
                RecoveryEndpoint(
                    address = endpoint.address,
                    direction = endpoint.direction,
                    type = endpoint.type,
                    maxPacketSize = endpoint.maxPacketSize
                )
            }
            RecoveryInterface(
                descriptorIndex = index,
                id = intf.id,
                alternateSetting = intf.alternateSetting,
                interfaceClass = intf.interfaceClass,
                interfaceSubclass = intf.interfaceSubclass,
                interfaceProtocol = intf.interfaceProtocol,
                endpoints = endpoints
            )
        }
        return Result.Success(RecoveryInfo(interfaces))
    }


    data class RecoveryClaimInfo(
        val descriptorIndex: Int,
        val interfaceId: Int,
        val alternateSetting: Int,
        val bulkInAddress: Int,
        val bulkOutAddress: Int,
        val bulkInMaxPacketSize: Int,
        val bulkOutMaxPacketSize: Int
    )

    /**
     * Opens the Android USB connection and temporarily claims the vendor
     * interface that exposes both bulk IN and bulk OUT endpoints. No endpoint
     * transfers or iBoot commands are sent. The interface is released before
     * the connection is closed.
     */
    fun testRecoveryInterfaceClaim(device: UsbDevice): Result<RecoveryClaimInfo> {
        if (!usbManager.hasPermission(device)) {
            return Result.Failure("USB permission is not granted")
        }
        if (device.vendorId != 0x05AC || device.productId != 0x1281) {
            return Result.Failure("Device is not Apple Recovery mode (PID 0x1281)")
        }

        var selected: android.hardware.usb.UsbInterface? = null
        var selectedDescriptorIndex = -1
        var bulkIn: android.hardware.usb.UsbEndpoint? = null
        var bulkOut: android.hardware.usb.UsbEndpoint? = null

        for (index in 0 until device.interfaceCount) {
            val intf = device.getInterface(index)
            if (intf.interfaceClass != 0xFF) continue
            var candidateIn: android.hardware.usb.UsbEndpoint? = null
            var candidateOut: android.hardware.usb.UsbEndpoint? = null
            for (epIndex in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(epIndex)
                if (ep.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
                if (ep.direction == UsbConstants.USB_DIR_IN) candidateIn = ep
                if (ep.direction == UsbConstants.USB_DIR_OUT) candidateOut = ep
            }
            if (candidateIn != null && candidateOut != null) {
                selected = intf
                selectedDescriptorIndex = index
                bulkIn = candidateIn
                bulkOut = candidateOut
                break
            }
        }

        val intf = selected ?: return Result.Failure(
            "No vendor-specific interface with both bulk IN and bulk OUT endpoints was found"
        )
        val input = bulkIn ?: return Result.Failure("Bulk IN endpoint is missing")
        val output = bulkOut ?: return Result.Failure("Bulk OUT endpoint is missing")

        val connection = try {
            usbManager.openDevice(device)
        } catch (e: Exception) {
            return Result.Failure("Could not open Recovery USB device: ${e.message ?: e.javaClass.simpleName}")
        } ?: return Result.Failure("Android returned a null Recovery USB connection")

        var claimed = false
        return try {
            claimed = connection.claimInterface(intf, false)
            if (!claimed) {
                Result.Failure("Android could not claim Recovery interface ${intf.id}")
            } else {
                Result.Success(
                    RecoveryClaimInfo(
                        descriptorIndex = selectedDescriptorIndex,
                        interfaceId = intf.id,
                        alternateSetting = intf.alternateSetting,
                        bulkInAddress = input.address,
                        bulkOutAddress = output.address,
                        bulkInMaxPacketSize = input.maxPacketSize,
                        bulkOutMaxPacketSize = output.maxPacketSize
                    )
                )
            }
        } catch (e: Exception) {
            Result.Failure("Recovery interface claim failed: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            if (claimed) {
                try { connection.releaseInterface(intf) } catch (_: Exception) {}
            }
            connection.close()
        }
    }

    data class RecoveryBuildVersion(val value: String, val rawByteCount: Int)

    /**
     * Performs the fixed, read-only iBoot getenv query documented by
     * upstream libirecovery: OUT control transfer with "getenv build-version\0",
     * followed by an IN control transfer for the response.
     *
     * No arbitrary command input is accepted. No environment writes, boot
     * commands, reset, restore, or firmware operations are exposed.
     */
    fun queryRecoveryBuildVersion(device: UsbDevice): Result<RecoveryBuildVersion> {
        if (!usbManager.hasPermission(device)) {
            return Result.Failure("USB permission is not granted")
        }
        if (device.vendorId != 0x05AC || device.productId != 0x1281) {
            return Result.Failure("Device is not Apple Recovery mode (PID 0x1281)")
        }

        val connection = try {
            usbManager.openDevice(device)
        } catch (e: Exception) {
            return Result.Failure("Could not open Recovery USB device: ${e.message ?: e.javaClass.simpleName}")
        } ?: return Result.Failure("Android returned a null Recovery USB connection")

        return try {
            val command = "getenv build-version".toByteArray(Charsets.US_ASCII) + byteArrayOf(0)
            val sent = connection.controlTransfer(
                0x40, 0x00, 0, 0, command, command.size, 5000
            )
            if (sent != command.size) {
                return Result.Failure("iBoot command transfer returned $sent bytes; expected ${command.size}")
            }

            val response = ByteArray(256)
            val received = connection.controlTransfer(
                0xC0, 0x00, 0, 0, response, response.size, 5000
            )
            if (received < 0) {
                Result.Failure("iBoot response transfer failed: $received")
            } else {
                val value = if (received == 0) "" else {
                    String(response, 0, received, Charsets.UTF_8)
                        .trim('\u0000', '\r', '\n', ' ', '\t')
                        .filter { it == '\t' || it.code in 0x20..0x7E }
                }
                Result.Success(RecoveryBuildVersion(value, received))
            }
        } catch (e: Exception) {
            Result.Failure("Read-only iBoot query failed: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            connection.close()
        }
    }

    data class RecoveryHardwareIdentity(
        val chipId: String?,
        val boardId: String?
    )

    /**
     * Reads Android's USB serial descriptor and extracts only non-unique
     * hardware-family fields (CPID and BDID). The raw descriptor is never
     * returned, logged, or retained because it may contain unique identifiers.
     */
    fun readRecoveryHardwareIdentity(device: UsbDevice): Result<RecoveryHardwareIdentity> {
        if (!usbManager.hasPermission(device)) {
            return Result.Failure("USB permission is not granted")
        }
        if (device.vendorId != 0x05AC || device.productId != 0x1281) {
            return Result.Failure("Device is not Apple Recovery mode (PID 0x1281)")
        }

        val descriptor = try {
            device.serialNumber ?: ""
        } catch (e: SecurityException) {
            return Result.Failure("Android denied access to the USB string descriptor")
        } catch (e: Exception) {
            return Result.Failure("Could not read USB string descriptor: ${e.message ?: e.javaClass.simpleName}")
        }
        if (descriptor.isBlank()) {
            return Result.Failure("Recovery USB string descriptor is empty or unavailable")
        }

        fun field(tag: String): String? {
            val pattern = "(?:^|\\s)" + tag + ":((?:0[xX])?[0-9A-Fa-f]+)(?:\\s|$)"
            val match = Regex(pattern).find(descriptor) ?: return null
            return match.groupValues[1].removePrefix("0x").removePrefix("0X").uppercase()
        }

        val chipId = field("CPID")
        val boardId = field("BDID")
        if (chipId == null && boardId == null) {
            return Result.Failure("Descriptor was readable, but CPID/BDID fields were not present")
        }
        return Result.Success(RecoveryHardwareIdentity(chipId, boardId))
    }

}
