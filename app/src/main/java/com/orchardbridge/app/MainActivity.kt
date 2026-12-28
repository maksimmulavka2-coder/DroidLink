package com.orchardbridge.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import java.io.FileInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.nio.ByteBuffer
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val ACTION_USB_PERMISSION = "com.orchardbridge.app.USB_PERMISSION"
private const val APPLE_VID = 0x05AC
private const val IPHONE7_DFU_PID = 0x1227
private const val IPHONE_RECOVERY_PID = 0x1281

private val Bg = Color(0xFF080E18)
private val Panel = Color(0xFF121E2D)
private val Accent = Color(0xFF65D9E8)
private val Muted = Color(0xFF9AAEC3)

data class UsbRow(
    val device: UsbDevice,
    val title: String,
    val detail: String,
    val isApple: Boolean,
    val hasPermission: Boolean,
    val interfaceSummary: String
)

class MainActivity : ComponentActivity() {
    private lateinit var usbManager: UsbManager
    private val rows = mutableStateListOf<UsbRow>()
    private val imageNames = mutableStateListOf<String>()
    private val imageReports = mutableStateListOf<String>()
    private val diagnosticLog = mutableStateListOf<String>()
    private var status by mutableStateOf("Подключи iPhone кабелем USB‑C → Lightning.")
    private var selectedImageStatus by mutableStateOf("Пока нет добавленных образов.")
    private var permissionMessage by mutableStateOf("Ожидание USB-разрешения Android.")
    private var probeResult by mutableStateOf("Проверка USB-канала ещё не запускалась.")
    private var permissionAudit by mutableStateOf("Ожидание iPhone.")
    private var hardwareProfile by mutableStateOf("Модель iPhone пока не определена. Подключи устройство в Recovery и нажми «Определить CPID / BDID».")

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    status = if (granted) "Android разрешил доступ к USB-устройству." else "Android не разрешил доступ к USB-устройству."
                    addLog(if (granted) "USB permission: granted" else "USB permission: denied")
                    refreshDevices()
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    addLog("USB device attached")
                    refreshDevices()
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    addLog("USB device detached")
                    probeResult = "Устройство отключено."
                    refreshDevices()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(usbReceiver, filter, RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(usbReceiver, filter)
        refreshDevices()

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Accent, background = Bg, surface = Panel,
                onBackground = Color.White, onSurface = Color.White
            )) {
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                    if (uri != null) {
                        val name = displayName(uri) ?: "Образ без имени"
                        imageNames.add(name)
                        val report = inspectLinuxFile(uri, name)
                        imageReports.add(0, report)
                        selectedImageStatus = "Проверка завершена: $name"
                        addLog("Linux image inspection completed: $name")
                    }
                }
                Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("ORCHARD BRIDGE", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Linux для iPhone 7", fontSize = 27.sp, fontWeight = FontWeight.Bold)
                                Text("Версия 1.5.0 • анализ ядра и initrd", color = Muted, fontSize = 13.sp)
                            }
                        }
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Cable, contentDescription = null, tint = Accent)
                                        Text(" USB-соединение", fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.weight(1f))
                                        OutlinedButton(onClick = { refreshDevices() }) {
                                            Icon(Icons.Filled.Refresh, contentDescription = null)
                                            Text(" Обновить")
                                        }
                                    }
                                    Text(status, color = Color.White, fontSize = 14.sp)
                                    Text(permissionMessage, color = Muted, fontSize = 12.sp)
                                    Text(permissionAudit, color = Accent, fontSize = 12.sp)
                                    if (rows.isEmpty()) {
                                        Text("USB-устройства не обнаружены. Проверь OTG и кабель с передачей данных.", color = Muted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Профиль устройства", fontWeight = FontWeight.SemiBold, color = Accent)
                                    Text(hardwareProfile, color = Color.White, fontSize = 13.sp)
                                    Text("Цель проекта: подготовка ARM64-окружения для A10. Распознавание платы ещё не означает, что загрузка Linux уже поддерживается.", color = Muted, fontSize = 12.sp)
                                }
                            }
                        }
                        items(rows, key = { it.device.deviceName }) { row ->
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(row.title, fontWeight = FontWeight.SemiBold)
                                    Text(row.detail, color = Muted, fontSize = 12.sp)
                                    Text(row.interfaceSummary, color = Muted, fontSize = 11.sp)
                                    if (row.isApple && !row.hasPermission) {
                                        Button(onClick = { requestUsbPermission(row.device) }) { Text("Разрешить доступ к iPhone") }
                                    } else if (row.isApple && row.device.productId == IPHONE7_DFU_PID) {
                                        Text("USB-доступ разрешён.", color = Accent, fontSize = 12.sp)
                                        Button(onClick = { runReadOnlyUsbProbe(row.device) }) { Text("Проверить USB-канал") }
                                        OutlinedButton(onClick = { runAndroidDescriptorProbe(row.device) }) { Text("Прочитать USB-дескриптор") }
                                        OutlinedButton(onClick = { runDfuGetStatus(row.device) }) { Text("Запросить статус DFU") }
                                    } else if (row.isApple && row.device.productId == IPHONE_RECOVERY_PID) {
                                        Text("Обнаружен Recovery-режим. Доступ разрешён.", color = Accent, fontSize = 12.sp)
                                        Button(onClick = { runRecoveryInterfaceInspection(row.device) }) {
                                            Text("Проверить Recovery-интерфейсы")
                                        }
                                        OutlinedButton(onClick = { runRecoveryInterfaceClaimTest(row.device) }) {
                                            Text("Проверить открытие интерфейса")
                                        }
                                        OutlinedButton(onClick = { runRecoveryBuildVersionQuery(row.device) }) {
                                            Text("Прочитать build-version iBoot")
                                        }
                                        OutlinedButton(onClick = { runRecoveryHardwareIdentity(row.device) }) {
                                            Text("Определить CPID / BDID")
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    Text("Безопасная диагностика", fontWeight = FontWeight.SemiBold)
                                    Text("Обычная проверка читает USB-дескрипторы. Кнопка GETSTATUS отдельно отправляет только стандартный запрос чтения состояния DFU; прошивка и изменение состояния устройства не выполняются.", color = Muted, fontSize = 12.sp)
                                    Text(probeResult, color = Accent, fontSize = 13.sp)
                                }
                            }
                        }
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Журнал событий", fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.weight(1f))
                                        OutlinedButton(onClick = { diagnosticLog.clear(); addLog("Журнал очищен") }) { Text("Очистить") }
                                    }
                                    Text("События показаны в обратном хронологическом порядке.", color = Muted, fontSize = 11.sp)
                                    if (diagnosticLog.isEmpty()) {
                                        Text("Записи появятся после подключения и проверки.", color = Muted, fontSize = 12.sp)
                                    } else {
                                        diagnosticLog.asReversed().forEach { entry ->
                                            Text("• $entry", color = Muted, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Storage, contentDescription = null, tint = Accent)
                                        Text(" Образы систем", fontWeight = FontWeight.SemiBold)
                                    }
                                    Text("Выбери Linux ISO — приложение само просмотрит его каталоги и найдёт файлы ядра и initrd. Ничего отдельно искать не нужно. Файл только читается.", color = Muted, fontSize = 12.sp)
                                    Button(onClick = { picker.launch(arrayOf("application/octet-stream", "application/x-iso9660-image", "*/*")) }) {
                                        Text("Выбрать ISO — найти ядро автоматически")
                                    }
                                    Text(selectedImageStatus, color = Accent, fontSize = 12.sp)
                                    imageReports.forEach { report ->
                                        Divider(color = Color(0xFF26384D))
                                        Text(report, color = Color.White, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2A3B)), shape = RoundedCornerShape(18.dp)) {
                                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Следующий этап", fontWeight = FontWeight.Bold, color = Accent)
                                    Text("Android iRecovery transport использует UsbManager напрямую. Сейчас поддержан только стандартный DFU GETSTATUS (чтение состояния); команды записи, прошивка и изменение загрузчика не реализованы.", color = Muted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun requestUsbPermission(device: UsbDevice) {
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(packageName)
        val pending = PendingIntent.getBroadcast(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        usbManager.requestPermission(device, pending)
    }

    private fun runAndroidDescriptorProbe(device: UsbDevice) {
        if (!usbManager.hasPermission(device)) {
            probeResult = "Сначала требуется разрешение Android USB."
            return
        }
        val connection = try {
            usbManager.openDevice(device)
        } catch (error: Exception) {
            probeResult = "Android USB: " + (error.message ?: error.javaClass.simpleName)
            return
        }
        if (connection == null) {
            probeResult = "Android не смог открыть USB-соединение."
            return
        }
        try {
            // Read descriptors already obtained by Android's USB host stack.
            // No interface is claimed and no USB transfer is sent.
            val raw = connection.rawDescriptors
            if (raw == null || raw.size < 18) {
                probeResult = "Android не вернул полный стандартный USB device descriptor."
                addLog("Android raw descriptors unavailable or shorter than 18 bytes")
                return
            }
            fun u8(index: Int): Int = raw[index].toInt() and 0xFF
            fun u16(index: Int): Int = u8(index) or (u8(index + 1) shl 8)
            val length = u8(0)
            val descriptorType = u8(1)
            if (length < 18 || descriptorType != 1) {
                probeResult = "Полученные данные не похожи на стандартный USB device descriptor."
                addLog("Raw descriptor header unexpected: length=$length type=$descriptorType")
                return
            }
            val vid = u16(8)
            val pid = u16(10)
            val configurations = u8(17)
            probeResult = "Android USB descriptor OK: VID=0x%04X PID=0x%04X configurations=%d. USB-команды не отправлялись.".format(vid, pid, configurations)
            addLog("Android raw device descriptor: VID=0x%04X PID=0x%04X configurations=%d".format(vid, pid, configurations))
        } catch (error: Exception) {
            probeResult = "Чтение Android USB descriptor: " + (error.message ?: error.javaClass.simpleName)
            addLog("Android descriptor read error: " + error.javaClass.simpleName)
        } finally {
            connection.close()
        }
    }



    private fun runRecoveryInterfaceClaimTest(device: UsbDevice) {
        val transport = AndroidIRecoveryTransport(usbManager)
        when (val result = transport.testRecoveryInterfaceClaim(device)) {
            is AndroidIRecoveryTransport.Result.Success -> {
                val info = result.value
                probeResult = "Recovery interface ${info.interfaceId} (descriptor #${info.descriptorIndex}, alt ${info.alternateSetting}): claim/release OK. Bulk-передачи не выполнялись."
                addLog(
                    "Recovery interface claim/release OK: descriptor #${info.descriptorIndex}, if${info.interfaceId}, alt=${info.alternateSetting} " +
                    "bulk IN=0x%02X (%d), bulk OUT=0x%02X (%d)".format(
                        info.bulkInAddress, info.bulkInMaxPacketSize,
                        info.bulkOutAddress, info.bulkOutMaxPacketSize
                    )
                )
            }
            is AndroidIRecoveryTransport.Result.Failure -> {
                probeResult = "Recovery interface access: ${result.message}"
                addLog("Recovery interface claim test: ${result.message}")
            }
        }
    }


    private fun runRecoveryBuildVersionQuery(device: UsbDevice) {
        val transport = AndroidIRecoveryTransport(usbManager)
        when (val result = transport.queryRecoveryBuildVersion(device)) {
            is AndroidIRecoveryTransport.Result.Success -> {
                val info = result.value
                probeResult = if (info.value.isBlank()) {
                    "iBoot ответил на getenv build-version, но вернул пустое значение."
                } else {
                    "iBoot build-version: ${info.value}"
                }
                addLog("Read-only iBoot getenv build-version: '${info.value}' (${info.rawByteCount} bytes)")
            }
            is AndroidIRecoveryTransport.Result.Failure -> {
                probeResult = "iBoot read-only query: ${result.message}"
                addLog("iBoot getenv build-version failed: ${result.message}")
            }
        }
    }

    private fun runRecoveryHardwareIdentity(device: UsbDevice) {
        val transport = AndroidIRecoveryTransport(usbManager)
        when (val result = transport.readRecoveryHardwareIdentity(device)) {
            is AndroidIRecoveryTransport.Result.Success -> {
                val info = result.value
                val fields = buildList {
                    info.chipId?.let { add("CPID=0x$it") }
                    info.boardId?.let { add("BDID=0x$it") }
                }.joinToString(", ")
                val chip = info.chipId?.removePrefix("0x")?.removePrefix("0X")?.uppercase()
                val board = info.boardId?.removePrefix("0x")?.removePrefix("0X")?.uppercase()
                hardwareProfile = if (chip == "8010" && board == "08") {
                    "Apple iPhone 7 Global\niPhone9,1 • Board D10AP • SoC T8010 (A10)\nСовпадение CPID/BDID подтверждено. Это аппаратная идентификация, не проверка возможности загрузки Linux."
                } else {
                    "Обнаружены $fields, но комбинация пока отсутствует в проверенной таблице. Автоматически назначать модель нельзя."
                }
                probeResult = "Аппаратные поля Recovery: $fields"
                addLog("Read-only USB identity fields: $fields (raw descriptor not retained)")
                addLog("Hardware profile: " + if (chip == "8010" && board == "08") "iPhone9,1 / D10AP / T8010" else "unknown combination")
            }
            is AndroidIRecoveryTransport.Result.Failure -> {
                probeResult = "Чтение аппаратных полей: ${result.message}"
                addLog("USB identity read failed: ${result.message}")
            }
        }
    }

    private fun runRecoveryInterfaceInspection(device: UsbDevice) {
        val transport = AndroidIRecoveryTransport(usbManager)
        when (val result = transport.inspectRecoveryInterfaces(device)) {
            is AndroidIRecoveryTransport.Result.Success -> {
                val info = result.value
                val summary = info.interfaces.joinToString(" | ") { intf ->
                    val endpoints = intf.endpoints.joinToString(", ") { ep ->
                        "addr=0x%02X %s type=%d max=%d".format(
                            ep.address,
                            if (ep.direction == android.hardware.usb.UsbConstants.USB_DIR_IN) "IN" else "OUT",
                            ep.type,
                            ep.maxPacketSize
                        )
                    }
                    "descriptor #${intf.descriptorIndex}, if${intf.id}, alt=${intf.alternateSetting} class=0x%02X sub=0x%02X proto=0x%02X endpoints=[%s]".format(
                        intf.interfaceClass, intf.interfaceSubclass, intf.interfaceProtocol, endpoints
                    )
                }
                probeResult = "Recovery USB metadata прочитаны. Передачи данных не было."
                addLog("Recovery interface inspection: ${summary.ifEmpty { "interfaces present, no endpoints" }}")
            }
            is AndroidIRecoveryTransport.Result.Failure -> {
                probeResult = "Recovery inspection: ${result.message}"
                addLog("Recovery inspection: ${result.message}")
            }
        }
    }

    private fun runDfuGetStatus(device: UsbDevice) {
        val transport = AndroidIRecoveryTransport(usbManager)
        when (val result = transport.getDfuStatus(device)) {
            is AndroidIRecoveryTransport.Result.Success -> {
                val s = result.value
                probeResult = "Android iRecovery transport: GETSTATUS OK — status=${s.status}, state=${s.state}, pollTimeout=${s.pollTimeoutMs}ms, iString=${s.stringIndex}. Только чтение."
                addLog("iRecovery Android transport: DFU GETSTATUS status=${s.status} state=${s.state} pollTimeout=${s.pollTimeoutMs}ms iString=${s.stringIndex}")
            }
            is AndroidIRecoveryTransport.Result.Failure -> {
                probeResult = "Android iRecovery transport: ${result.message}"
                addLog("iRecovery transport: ${result.message}")
            }
        }
    }

    private fun runReadOnlyUsbProbe(device: UsbDevice) {
        if (!usbManager.hasPermission(device)) {
            probeResult = "Нет USB-разрешения. Сначала разреши доступ к устройству."
            return
        }
        try {
            val connection = usbManager.openDevice(device)
            if (connection == null) {
                probeResult = "Android не смог открыть USB-канал. Переподключи кабель и повтори."
                addLog("USB open failed: openDevice returned null")
                return
            }
            connection.close()
            val summary = describeInterfaces(device)
            probeResult = "Успешно: Android открыл и закрыл USB-соединение. Данные iBoot не запрашивались."
            addLog("USB channel open/close: OK")
            addLog("USB permission currently granted")
            addLog("Interfaces: $summary")
        } catch (error: SecurityException) {
            probeResult = "Android отклонил доступ: " + (error.message ?: "SecurityException")
            addLog("USB probe security error")
        } catch (error: Exception) {
            probeResult = "Ошибка USB: " + (error.message ?: error.javaClass.simpleName)
            addLog("USB probe error: " + error.javaClass.simpleName)
        }
    }

    private fun describeInterfaces(device: UsbDevice): String {
        if (device.interfaceCount == 0) return "интерфейсов нет"
        return (0 until device.interfaceCount).joinToString("; ") { index ->
            val usbInterface = device.getInterface(index)
            val endpoints = (0 until usbInterface.endpointCount).joinToString(",") { epIndex ->
                val ep = usbInterface.getEndpoint(epIndex)
                "addr=0x%02X dir=%s type=%s max=%d".format(
                    ep.address,
                    if (ep.direction == android.hardware.usb.UsbConstants.USB_DIR_IN) "IN" else "OUT",
                    when (ep.type) {
                        android.hardware.usb.UsbConstants.USB_ENDPOINT_XFER_CONTROL -> "CONTROL"
                        android.hardware.usb.UsbConstants.USB_ENDPOINT_XFER_ISOC -> "ISO"
                        android.hardware.usb.UsbConstants.USB_ENDPOINT_XFER_BULK -> "BULK"
                        android.hardware.usb.UsbConstants.USB_ENDPOINT_XFER_INT -> "INTERRUPT"
                        else -> "UNKNOWN"
                    },
                    ep.maxPacketSize
                )
            }
            "if$index class=0x%02X subclass=0x%02X protocol=0x%02X endpoints=%d [%s]".format(
                usbInterface.interfaceClass, usbInterface.interfaceSubclass,
                usbInterface.interfaceProtocol, usbInterface.endpointCount, endpoints
            )
        }
    }

    private fun addLog(message: String) {
        diagnosticLog.add(message)
        while (diagnosticLog.size > 30) diagnosticLog.removeAt(0)
    }

    private fun refreshDevices() {
        rows.clear()
        for (device in usbManager.deviceList.values) {
            val apple = device.vendorId == APPLE_VID
            val mode = when {
                apple && device.productId == IPHONE7_DFU_PID -> "Apple iPhone — DFU mode"
                apple && device.productId == IPHONE_RECOVERY_PID -> "Apple iPhone — Recovery"
                apple -> "Устройство Apple"
                else -> "USB-устройство"
            }
            val details = "VID 0x%04X • PID 0x%04X • %d интерфейс(ов) • %d конфигурация(й)".format(
                device.vendorId, device.productId, device.interfaceCount, device.configurationCount
            )
            rows.add(
                UsbRow(
                    device, mode, details, apple, usbManager.hasPermission(device),
                    describeInterfaces(device)
                )
            )
        }
        val appleFound = rows.any { it.isApple }
        status = when {
            appleFound -> "iPhone обнаружен через USB."
            rows.isNotEmpty() -> "USB работает: обнаружено " + rows.size + " устройство(а), но iPhone пока не найден."
            else -> "Ожидание USB-устройства…"
        }
        permissionMessage = when {
            !appleFound -> "Для iPhone 7 в DFU ожидается Apple VID 0x05AC / PID 0x1227."
            rows.any { it.isApple && it.hasPermission } -> "USB-разрешение выдано. Можно выполнить безопасную проверку открытия канала."
            else -> "Android обнаружил Apple USB. Нажми «Разрешить доступ к iPhone»."
        }
        permissionAudit = when {
            !appleFound -> "Текущее разрешение: iPhone не подключён."
            rows.any { it.isApple && it.hasPermission } -> {
                if (!diagnosticLog.contains("USB permission currently granted")) addLog("USB permission currently granted")
                "Текущее разрешение Android: GRANTED."
            }
            else -> "Текущее разрешение Android: NOT GRANTED."
        }
    }

    private fun inspectLinuxFile(uri: Uri, name: String): String {
        val size = try {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L } ?: -1L
        } catch (_: Exception) { -1L }
        val sample = try {
            contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(65536); var count = 0
                while (count < buffer.size) { val n = input.read(buffer, count, buffer.size - count); if (n <= 0) break; count += n }
                buffer.copyOf(count)
            } ?: ByteArray(0)
        } catch (error: Exception) { return name + "\nНе удалось прочитать файл: " + (error.message ?: error.javaClass.simpleName) }
        fun u8(i: Int) = sample.getOrNull(i)?.toInt()?.and(255) ?: -1
        fun ascii(offset: Int, value: String) = offset >= 0 && offset + value.length <= sample.size && value.indices.all { u8(offset + it) == value[it].code }
        if (sample.size > 32774 && ascii(32769, "CD001")) {
            val sizeText = if (size >= 0) "%.2f MiB".format(size / 1048576.0) else "неизвестен"
            return name + "\nТип: Linux ISO (ISO-9660)\nРазмер: " + sizeText + "\n\n" + scanIsoContents(uri)
        }
        val kind = when {
            sample.size >= 64 && u8(0) == 0x7F && ascii(1, "ELF") -> if (u8(4) == 2 && (u8(18) or (u8(19) shl 8)) == 183) "ELF AArch64" else "ELF (архитектура не подтверждена)"
            sample.size >= 64 && u8(0x38) == 0x41 && u8(0x39) == 0x52 && u8(0x3A) == 0x4D && u8(0x3B) == 0x64 -> "Linux ARM64 Image"
            sample.size >= 4 && u8(0) == 0xD0 && u8(1) == 0x0D && u8(2) == 0xFE && u8(3) == 0xED -> "Device Tree (DTB)"
            sample.size >= 6 && ascii(0, "070701") -> "CPIO initramfs"
            sample.size >= 2 && u8(0) == 0x1F && u8(1) == 0x8B -> "GZIP archive (возможный initramfs)"
            else -> "Неизвестный формат"
        }
        val sizeText = if (size >= 0) "%.2f MiB".format(size / 1048576.0) else "неизвестен"
        return name + "\nТип: " + kind + "\nРазмер: " + sizeText + "\nЭто отдельный компонент, а не ISO. Выбери Linux ISO — приложение попробует найти ядро внутри."
    }

    private fun scanIsoContents(uri: Uri): String {
        val sector = 2048L
        data class IsoFile(val path: String, val offset: Long, val size: Long)
        return try {
            contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).channel.use { channel ->
                    fun readAt(position: Long, length: Int): ByteArray? {
                        if (position < 0 || length < 0 || position + length > channel.size()) return null
                        val buffer = ByteBuffer.allocate(length)
                        var pos = position
                        while (buffer.hasRemaining()) {
                            val n = channel.read(buffer, pos)
                            if (n <= 0) return null
                            pos += n
                        }
                        return buffer.array()
                    }
                    fun le32(v: ByteArray, p: Int): Long =
                        (v[p].toLong() and 255) or ((v[p + 1].toLong() and 255) shl 8) or
                        ((v[p + 2].toLong() and 255) shl 16) or ((v[p + 3].toLong() and 255) shl 24)

                    val pvd = readAt(16 * sector, 2048) ?: return@use "Не удалось прочитать таблицу ISO."
                    if (pvd[0].toInt() != 1 || String(pvd, 1, 5, Charsets.US_ASCII) != "CD001")
                        return@use "Формат каталога ISO не распознан."
                    val rootLen = pvd[156].toInt() and 255
                    if (rootLen < 34) return@use "В ISO не найдена корневая папка."
                    val root = pvd.copyOfRange(156, 156 + rootLen)
                    val dirs = ArrayDeque<Pair<String, Pair<Long, Long>>>()
                    dirs.add("" to (le32(root, 2) to le32(root, 10).coerceAtMost(8L * 1024 * 1024)))
                    val files = mutableListOf<IsoFile>()
                    val hints = StringBuilder()
                    var visited = 0

                    while (dirs.isNotEmpty() && visited < 5000) {
                        val (parent, bounds) = dirs.removeFirst()
                        val (extent, length) = bounds
                        var offset = 0L
                        while (offset < length && visited < 5000) {
                            val pos = extent * sector + offset
                            val recLen = readAt(pos, 1)?.get(0)?.toInt()?.and(255) ?: break
                            if (recLen == 0) {
                                offset = ((offset / sector) + 1) * sector
                                continue
                            }
                            if (recLen < 34) break
                            val r = readAt(pos, recLen) ?: break
                            val idLen = r[32].toInt() and 255
                            if (33 + idLen > r.size) break
                            val id = r.copyOfRange(33, 33 + idLen)
                            val special = id.size == 1 && (id[0].toInt() == 0 || id[0].toInt() == 1)
                            val isDir = (r[25].toInt() and 2) != 0
                            val name = String(id, Charsets.US_ASCII).substringBefore(";").trimEnd('.')
                            if (!special && name.isNotBlank()) {
                                val path = if (parent.isEmpty()) name else parent + "/" + name
                                val childExtent = le32(r, 2)
                                val childSize = le32(r, 10)
                                if (isDir && parent.count { it == '/' } < 7 && childSize > 0) {
                                    dirs.add(path to (childExtent to childSize.coerceAtMost(8L * 1024 * 1024)))
                                } else if (!isDir) {
                                    val low = path.lowercase()
                                    val candidate = listOf("vmlinuz", "zimage", "bzimage", "initrd", "initramfs").any { low.contains(it) } ||
                                        low.endsWith("/image") || low.endsWith(".dtb")
                                    if (candidate) files.add(IsoFile(path, childExtent * sector, childSize))
                                    if (childSize in 1..65536 &&
                                        (low.endsWith("grub.cfg") || low.endsWith("isolinux.cfg") || low.endsWith("/info"))) {
                                        readAt(childExtent * sector, childSize.toInt())?.let {
                                            hints.append(String(it, Charsets.UTF_8).lowercase()).append("\n")
                                        }
                                    }
                                }
                            }
                            offset += recLen.toLong()
                            visited++
                        }
                    }

                    val allNames = (files.joinToString("\n") { it.path } + "\n" + hints).lowercase()
                    val arm = allNames.contains("arm64") || allNames.contains("aarch64")
                    val x86 = allNames.contains("amd64") || allNames.contains("x86_64")
                    val kernels = files.filter {
                        val s = it.path.lowercase()
                        s.contains("vmlinuz") || s.contains("zimage") || s.contains("bzimage") || s.endsWith("/image")
                    }
                    val initrds = files.filter {
                        it.path.lowercase().contains("initrd") || it.path.lowercase().contains("initramfs")
                    }
                    val dtbs = files.filter { it.path.lowercase().endsWith(".dtb") }

                    fun describe(file: IsoFile): String {
                        val head = readAt(file.offset, minOf(4096L, file.size).toInt()) ?: ByteArray(0)
                        fun b(i: Int) = head.getOrNull(i)?.toInt()?.and(255) ?: -1
                        val format = when {
                            head.size >= 4 && b(0) == 0x1F && b(1) == 0x8B -> "GZIP-сжатый поток"
                            head.size >= 4 && b(0) == 0xD0 && b(1) == 0x0D && b(2) == 0xFE && b(3) == 0xED -> "DTB/FDT"
                            head.size >= 6 && String(head, 0, 6, Charsets.US_ASCII) == "070701" -> "CPIO newc"
                            head.size >= 0x3C && b(0x38) == 0x41 && b(0x39) == 0x52 && b(0x3A) == 0x4D && b(0x3B) == 0x64 -> "Linux ARM64 Image"
                            else -> "формат по заголовку не определён"
                        }
                        return file.path + " — " + "%.2f".format(file.size / 1048576.0) + " MiB; " + format
                    }

                    fun inspectInitrd(file: IsoFile): String {
                        if (file.size <= 0L || file.size > 64L * 1024 * 1024) {
                            return file.path + ": пропущен — сжатый файл больше безопасного лимита 64 MiB."
                        }
                        val compressed = readAt(file.offset, file.size.toInt())
                            ?: return file.path + ": не удалось прочитать initrd."
                        if (compressed.size < 2 || compressed[0].toInt() and 255 != 0x1F ||
                            compressed[1].toInt() and 255 != 0x8B) {
                            return file.path + ": это не GZIP; содержимое не распаковывалось."
                        }
                        val expanded = ByteArrayOutputStream()
                        var capped = false
                        try {
                            GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
                                val chunk = ByteArray(8192)
                                var total = 0
                                while (total < 32 * 1024 * 1024) {
                                    val n = gzip.read(chunk, 0, minOf(chunk.size, 32 * 1024 * 1024 - total))
                                    if (n <= 0) break
                                    expanded.write(chunk, 0, n)
                                    total += n
                                }
                                if (total == 32 * 1024 * 1024) capped = true
                            }
                        } catch (error: Exception) {
                            return file.path + ": GZIP прочитан не полностью (" +
                                (error.message ?: error.javaClass.simpleName) + ")."
                        }
                        val data = expanded.toByteArray()
                        fun hex(pos: Int, count: Int): Long {
                            if (pos < 0 || pos + count > data.size) return -1
                            val value = String(data, pos, count, Charsets.US_ASCII)
                            return value.toLongOrNull(16) ?: -1
                        }
                        fun align4(value: Int) = (value + 3) and -4
                        var pos = 0
                        var entries = 0
                        var modules = false
                        var firmware = false
                        var deviceTree = false
                        var initScript = false
                        val interesting = mutableListOf<String>()
                        while (pos + 110 <= data.size && entries < 50000) {
                            val magic = String(data, pos, 6, Charsets.US_ASCII)
                            if (magic != "070701" && magic != "070702") break
                            val fileSize = hex(pos + 54, 8)
                            val nameSize = hex(pos + 94, 8)
                            if (fileSize < 0 || nameSize < 1 || nameSize > 4096) break
                            val nameStart = pos + 110
                            val nameEnd = nameStart + nameSize.toInt()
                            if (nameEnd > data.size) break
                            val name = String(data, nameStart, (nameSize - 1).toInt(), Charsets.UTF_8)
                            val payloadStart = align4(nameEnd)
                            val payloadEndLong = payloadStart.toLong() + fileSize
                            if (payloadEndLong > data.size || payloadEndLong < payloadStart) break
                            val lower = name.lowercase()
                            if (lower.contains("/lib/modules/") || lower.startsWith("lib/modules/")) modules = true
                            if (lower.contains("firmware/")) firmware = true
                            if (lower.endsWith(".dtb") || lower.contains("devicetree")) deviceTree = true
                            if (lower == "init" || lower.endsWith("/init")) initScript = true
                            if (interesting.size < 12 && (
                                lower.contains("/lib/modules/") || lower.contains("firmware/") ||
                                lower.endsWith(".dtb") || lower.contains("devicetree") ||
                                lower == "init" || lower.endsWith("/init")
                            )) interesting.add(name)
                            entries++
                            if (name == "TRAILER!!!") break
                            pos = align4(payloadEndLong.toInt())
                        }
                        val status = if (entries == 0) "CPIO newc не распознан в начале распакованных данных."
                            else "CPIO-записей просмотрено: $entries."
                        return buildString {
                            append(file.path).append(": распаковано до ")
                            append("%.1f".format(data.size / 1048576.0)).append(" MiB; ")
                            append(status).append("\n")
                            append("Модули ядра: ").append(if (modules) "найдены" else "не найдены в просмотренной части")
                            append("; firmware: ").append(if (firmware) "есть" else "не найдено")
                            append("; DTB: ").append(if (deviceTree) "есть" else "не найден")
                            append("; init: ").append(if (initScript) "есть" else "не найден")
                            if (interesting.isNotEmpty()) append("\n").append(interesting.joinToString("\n"))
                            if (capped) append("\nДостигнут лимит распаковки 32 MiB; остаток initrd не просмотрен.")
                        }
                    }

                    val initrdChecks = initrds.filter {
                        val head = readAt(it.offset, minOf(2L, it.size).toInt()) ?: ByteArray(0)
                        head.size == 2 && head[0].toInt() and 255 == 0x1F && head[1].toInt() and 255 == 0x8B
                    }.take(3).map { inspectInitrd(it) }

                    val output = mutableListOf(
                        "Каталоги ISO просмотрены без распаковки.",
                        "Архитектура: " + when {
                            arm && x86 -> "есть смешанные подсказки ARM64 и x86-64"
                            arm -> "похоже на ARM64 / AArch64"
                            x86 -> "x86-64 — образ для ПК, не для iPhone 7"
                            else -> "не удалось определить"
                        },
                        "Найдено: ядро — " + kernels.size + ", initrd — " + initrds.size + ", DTB — " + dtbs.size + "."
                    )
                    if (kernels.isNotEmpty()) output.add("Проверка заголовков ядра:\n" + kernels.take(10).joinToString("\n") { describe(it) })
                    else output.add("Файл ядра по стандартным именам не найден.")
                    if (initrds.isNotEmpty()) output.add("Проверка заголовков initrd:\n" + initrds.take(10).joinToString("\n") { describe(it) })
                    if (initrdChecks.isNotEmpty()) output.add("Содержимое initrd (ограниченная проверка без извлечения файлов):\n" + initrdChecks.joinToString("\n\n"))
                    if (dtbs.isNotEmpty()) output.add("DTB внутри ISO:\n" + dtbs.take(10).joinToString("\n") { describe(it) })
                    else output.add("DTB: не найден. Для iPhone 7 потребуется отдельно подтвердить наличие совместимого device tree.")
                    if (visited >= 5000) output.add("Достигнут лимит просмотра каталогов; список может быть неполным.")
                    output.add(
                        if (x86 && !arm) "Итог: нужен ARM64-образ, этот ISO предназначен для ПК."
                        else if (arm) "Итог: ARM64-компоненты найдены. Проверка заголовков не подтверждает совместимость или возможность загрузки на iPhone 7."
                        else "Итог: совместимость с iPhone 7 не подтверждена."
                    )
                    output.joinToString("\n")
                }
            } ?: "Android не смог открыть ISO для чтения."
        } catch (error: Exception) {
            "Ошибка чтения ISO: " + (error.message ?: error.javaClass.simpleName)
        }
    }

    private fun displayName(uri: Uri): String? {
        return contentResolver.query(
            uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { if (it.moveToFirst()) it.getString(0) else null }
    }

    override fun onResume() {
        super.onResume()
        if (::usbManager.isInitialized) refreshDevices()
    }

    override fun onDestroy() {
        try { unregisterReceiver(usbReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }
}
