package com.orchardbridge.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

private val Bg = Color(0xFF080E18)
private val Panel = Color(0xFF121E2D)
private val Accent = Color(0xFF65D9E8)
private val Muted = Color(0xFF9AAEC3)
private const val USB_PERMISSION_ACTION = "com.orchardbridge.app.USB_PERMISSION"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Accent, background = Bg, surface = Panel,
                onBackground = Color.White, onSurface = Color.White
            )) {
                Surface(Modifier.fillMaxSize(), color = Bg) { OrchardHome() }
            }
        }
    }
}

private data class PickedFile(val uri: Uri, val name: String)
private data class KernelCheck(
    val image: Boolean, val dtb: Boolean, val modules: Boolean,
    val buildInfo: Boolean, val checksums: Boolean, val details: String
) {
    val ready: Boolean get() = image && dtb && modules
}

@Composable
private fun OrchardHome() {
    val context = LocalContext.current
    var kernel by remember { mutableStateOf<PickedFile?>(null) }
    var iso by remember { mutableStateOf<PickedFile?>(null) }
    var kernelCheck by remember { mutableStateOf<KernelCheck?>(null) }
    var isoCheck by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Выбери архив ядра и Debian ISO, чтобы проверить комплект.") }
    var busy by remember { mutableStateOf(false) }
    val usbManager = remember { context.getSystemService(Context.USB_SERVICE) as UsbManager }
    var usbStatus by remember { mutableStateOf("iPhone пока не подключён или USB-разрешение не запрошено.") }
    var usbDevice by remember { mutableStateOf<UsbDevice?>(null) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == USB_PERMISSION_ACTION) {
                    val device = if (Build.VERSION.SDK_INT >= 33)
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    else @Suppress("DEPRECATION") intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    usbDevice = device
                    usbStatus = if (granted && device != null)
                        "USB-разрешение Android выдано для iPhone (VID 05AC, PID %04X). Это доступ к USB-интерфейсу, не управление iOS.".format(device.productId)
                    else "USB-разрешение не выдано. Проверь системный диалог Android."
                }
            }
        }
        val filter = IntentFilter(USB_PERMISSION_ACTION)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") context.registerReceiver(receiver, filter)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    fun requestIPhoneUsbPermission() {
        val device = usbManager.deviceList.values.firstOrNull {
            it.vendorId == 0x05AC && (it.productId == 0x1227 || it.productId == 0x1281)
        }
        if (device == null) {
            usbDevice = null
            usbStatus = "iPhone не найден. Подключи его кабелем USB-C—Lightning и нажми кнопку снова. Поддерживаются DFU (1227) и Recovery (1281)."
            return
        }
        usbDevice = device
        if (usbManager.hasPermission(device)) {
            usbStatus = "Android уже выдал USB-разрешение для iPhone (PID %04X). Это не даёт приложению контроль над iOS.".format(device.productId)
        } else {
            val intent = Intent(USB_PERMISSION_ACTION).setPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, 1001, intent, flags)
            usbManager.requestPermission(device, pending)
            usbStatus = "Ожидаю системное окно Android. Подтверди доступ к USB, если оно появится."
        }
    }

    fun fileName(uri: Uri): String {
        var name = uri.lastPathSegment ?: "Файл"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0) ?: name
        }
        return name
    }

    val kernelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            kernel = PickedFile(uri, fileName(uri))
            kernelCheck = null
            status = "Архив выбран. Нажми «Проверить Linux-комплект»."
        }
    }
    val isoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            iso = PickedFile(uri, fileName(uri))
            isoCheck = null
            status = "Debian ISO выбран. Нажми «Проверить Linux-комплект»."
        }
    }
    val reportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val report = buildString {
                appendLine("ORCHARD BRIDGE — Linux kit report")
                appendLine("Target: iPhone 7 Global / iPhone9,1 / D10 / Apple A10 (T8010)")
                appendLine("Kernel archive: ${kernel?.name ?: "not selected"}")
                appendLine("Debian ISO: ${iso?.name ?: "not selected"}")
                appendLine()
                appendLine("Kernel Image.gz: ${kernelCheck?.image == true}")
                appendLine("D10 DTB: ${kernelCheck?.dtb == true}")
                appendLine("Kernel modules: ${kernelCheck?.modules == true}")
                appendLine("BUILD-INFO.txt: ${kernelCheck?.buildInfo == true}")
                appendLine("SHA256SUMS: ${kernelCheck?.checksums == true}")
                appendLine("Debian ISO: ${isoCheck ?: "not checked"}")
                appendLine()
                appendLine("This is a validation manifest only. It does not install or boot Linux.")
                appendLine("No data was written to the connected iPhone.")
            }
            runCatching { context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(report) } }
                .onSuccess { status = "Отчёт Linux-комплекта сохранён." }
                .onFailure { status = "Не удалось сохранить отчёт: ${it.message}" }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        Text("ORCHARD BRIDGE", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text("Linux для iPhone 7", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Версия 1.7.0 • подготовка D10 / A10", color = Muted, fontSize = 13.sp)

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Целевое устройство", color = Accent, fontWeight = FontWeight.SemiBold)
                Text("iPhone 7 Global • iPhone9,1 • D10 • Apple A10 / T8010", color = Color.White, fontSize = 14.sp)
                Text("Это экран подготовки файлов. Он не обходит защиту Apple, не меняет загрузчик и не записывает данные на iPhone.", color = Muted, fontSize = 12.sp)
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://orchardlinux.org/devices/iphone-7-qualcomm/")))
                }, modifier = Modifier.fillMaxWidth()) { Text("Страница поддержки D10") }
            }
        }

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("USB-подключение iPhone", color = Accent, fontWeight = FontWeight.SemiBold)
                Text("Кнопка запрашивает у Android разрешение на USB-устройство Apple в DFU или Recovery. Это не разрешение на управление iOS и не снимает защиту Apple.", color = Color.White, fontSize = 13.sp)
                Text(usbStatus, color = Muted, fontSize = 12.sp)
                Button(onClick = { requestIPhoneUsbPermission() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Запросить USB-доступ к iPhone")
                }
            }
        }

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("1. Архив ядра D10", color = Accent, fontWeight = FontWeight.SemiBold)
                Text("Скачай ZIP-артефакт из GitHub Actions. Приложение принимает ZIP артефакта или TAR.GZ ядра и проверяет состав без установки файлов.", color = Color.White, fontSize = 13.sp)
                Text(kernel?.name ?: "Архив ещё не выбран", color = Muted, fontSize = 12.sp)
                Button(onClick = { kernelPicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Выбрать архив ядра")
                }
                kernelCheck?.let { check ->
                    Text("Image.gz: ${if (check.image) "найден" else "не найден"}")
                    Text("d10.dtb: ${if (check.dtb) "найден" else "не найден"}")
                    Text("Модули: ${if (check.modules) "найдены" else "не найдены"}")
                    Text("BUILD-INFO: ${if (check.buildInfo) "есть" else "нет"} • SHA256SUMS: ${if (check.checksums) "есть" else "нет"}", color = Muted, fontSize = 12.sp)
                    Text(check.details, color = Muted, fontSize = 11.sp)
                }
            }
        }

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("2. Debian 13 ISO", color = Accent, fontWeight = FontWeight.SemiBold)
                Text("Выбери уже скачанный debian-13.8.0-arm64-netinst.iso. Приложение проверит сигнатуру ISO-9660.", color = Color.White, fontSize = 13.sp)
                Text(iso?.name ?: "ISO ещё не выбран", color = Muted, fontSize = 12.sp)
                OutlinedButton(onClick = { isoPicker.launch(arrayOf("application/octet-stream", "application/x-iso9660-image", "*/*")) },
                    modifier = Modifier.fillMaxWidth()) { Text("Выбрать Debian ISO") }
                isoCheck?.let { Text(it, color = if (it.startsWith("ISO-9660")) Accent else Muted, fontSize = 12.sp) }
            }
        }

        Button(
            enabled = !busy && kernel != null && iso != null,
            onClick = {
                busy = true
                status = "Проверяю выбранные файлы…"
                val k = kernel!!
                val d = iso!!
                Thread {
                    val kResult = runCatching { inspectKernelArchive(context.contentResolver.openInputStream(k.uri) ?: error("Не удалось открыть архив"), context.cacheDir) }
                    val iResult = runCatching { inspectIso(context.contentResolver.openInputStream(d.uri) ?: error("Не удалось открыть ISO")) }
                    (context as? ComponentActivity)?.runOnUiThread {
                        kernelCheck = kResult.getOrNull()
                        isoCheck = iResult.getOrNull() ?: "Ошибка проверки ISO: ${iResult.exceptionOrNull()?.message}"
                        status = if (kResult.getOrNull()?.ready == true && isoCheck?.startsWith("ISO-9660") == true)
                            "Основные файлы ядра и ISO распознаны. Можно сохранить манифест комплекта."
                        else "Проверка завершена: посмотри, какие компоненты отсутствуют."
                        busy = false
                    }
                }.start()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Проверка…" else "Проверить Linux-комплект") }

        OutlinedButton(
            enabled = kernelCheck != null && isoCheck != null,
            onClick = { reportPicker.launch("Orchard-Linux-kit-report.txt") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Сохранить отчёт комплекта") }

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2A3B))) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Статус", color = Accent, fontWeight = FontWeight.Bold)
                Text(status, color = Color.White, fontSize = 13.sp)
                Text("Важно: проверка и отчёт не создают загрузочный образ и не запускают Linux на iPhone. Совместимость ядра с устройством требует отдельной проверки.", color = Muted, fontSize = 12.sp)
            }
        }
    }
}

private fun inspectIso(input: InputStream): String {
    input.use { stream ->
        var remaining = 32769L
        while (remaining > 0) {
            val skipped = stream.skip(remaining)
            if (skipped <= 0) {
                if (stream.read() == -1) return "Файл слишком короткий: ISO-9660 не найден."
                remaining--
            } else remaining -= skipped
        }
        val signature = ByteArray(5)
        var offset = 0
        while (offset < signature.size) {
            val count = stream.read(signature, offset, signature.size - offset)
            if (count < 0) break
            offset += count
        }
        return if (String(signature, Charsets.US_ASCII) == "CD001") "ISO-9660: сигнатура найдена."
        else "Сигнатура ISO-9660 не найдена в ожидаемом месте."
    }
}

private fun inspectKernelArchive(input: InputStream, cacheDir: File): KernelCheck {
    val source = File(cacheDir, "orchard-input-${System.nanoTime()}.bin")
    input.use { src ->
        FileOutputStream(source).use { out ->
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = src.read(buffer)
                if (n < 0) break
                total += n
                require(total <= 700L * 1024 * 1024) { "Архив больше безопасного лимита 700 MiB" }
                out.write(buffer, 0, n)
            }
        }
    }
    val names = linkedSetOf<String>()
    try {
        FileInputStream(source).use { raw ->
            val magic = ByteArray(4)
            val n = raw.read(magic)
            if (n >= 2 && magic[0] == 0x1f.toByte() && magic[1] == 0x8b.toByte()) {
                FileInputStream(source).use { inspectTar(GZIPInputStream(BufferedInputStream(it)), names) }
            } else if (n >= 4 && magic[0] == 0x50.toByte() && magic[1] == 0x4b.toByte()) {
                ZipInputStream(BufferedInputStream(FileInputStream(source))).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            names.add(entry.name)
                            if (entry.name.endsWith(".tar.gz", true) || entry.name.endsWith(".tgz", true)) {
                                val nested = File(cacheDir, "orchard-nested-${System.nanoTime()}.tgz")
                                FileOutputStream(nested).use { out ->
                                    val buffer = ByteArray(64 * 1024)
                                    var total = 0L
                                    while (true) {
                                        val count = zip.read(buffer)
                                        if (count < 0) break
                                        total += count
                                        require(total <= 700L * 1024 * 1024) { "Вложенный архив слишком большой" }
                                        out.write(buffer, 0, count)
                                    }
                                }
                                FileInputStream(nested).use { inspectTar(GZIPInputStream(BufferedInputStream(it)), names) }
                                nested.delete()
                            } else {
                                while (zip.read() != -1) { /* consume entry */ }
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } else error("Формат не ZIP и не GZIP/TAR.GZ")
        }
    } finally {
        source.delete()
    }
    val image = names.any { it.substringAfterLast('/').equals("Image.gz", true) || it.substringAfterLast('/').equals("Image", true) }
    val dtb = names.any { it.substringAfterLast('/').equals("d10.dtb", true) }
    val modules = names.any { it.contains("/lib/modules/") || it.startsWith("lib/modules/") || it.contains("/modules/") || it.startsWith("modules/") }
    val buildInfo = names.any { it.substringAfterLast('/').equals("BUILD-INFO.txt", true) }
    val checksums = names.any { it.substringAfterLast('/').equals("SHA256SUMS", true) }
    return KernelCheck(image, dtb, modules, buildInfo, checksums,
        "Просмотрено записей архива: ${names.size}. Файлы не распаковывались в общую память.")
}

private fun inspectTar(input: InputStream, names: MutableSet<String>) {
    input.use { stream ->
        val header = ByteArray(512)
        var countEntries = 0
        var totalData = 0L
        while (countEntries < 100000) {
            var offset = 0
            while (offset < 512) {
                val n = stream.read(header, offset, 512 - offset)
                if (n < 0) return
                offset += n
            }
            if (header.all { it == 0.toByte() }) return
            val name = header.copyOfRange(0, 100).toString(Charsets.US_ASCII).trimEnd('\u0000')
            val prefix = header.copyOfRange(345, 500).toString(Charsets.US_ASCII).trimEnd('\u0000')
            val fullName = if (prefix.isNotBlank()) "$prefix/$name" else name
            if (fullName.isNotBlank()) names.add(fullName)
            val sizeText = header.copyOfRange(124, 136).toString(Charsets.US_ASCII).trim('\u0000', ' ')
            val size = sizeText.toLongOrNull(8) ?: 0L
            require(size >= 0 && size <= 700L * 1024 * 1024) { "Некорректный размер записи TAR" }
            totalData += size
            require(totalData <= 1024L * 1024 * 1024) { "Распакованный архив превышает лимит проверки 1 GiB" }
            var toSkip = ((size + 511) / 512) * 512
            while (toSkip > 0) {
                val skipped = stream.skip(toSkip)
                if (skipped > 0) toSkip -= skipped
                else if (stream.read() == -1) return
                else toSkip--
            }
            countEntries++
        }
    }
}
