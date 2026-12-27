package com.droidlink.app

import android.os.Bundle
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

private val Navy = Color(0xFF08111F)
private val Panel = Color(0xFF111F32)
private val Cyan = Color(0xFF39D6E8)
private val Muted = Color(0xFF91A4BA)
private val Green = Color(0xFF62D6A5)

class MainActivity : ComponentActivity() {
    private var transferServer: LocalTransferServer? = null
    private var serverUrl by mutableStateOf<String?>(null)
    private var connectionStatus by mutableStateOf("Не подключено")
    private var transferMessage by mutableStateOf("Нажми кнопку, чтобы запустить Wi-Fi-подключение.")
    private val receivedFiles = mutableStateListOf<File>()
    private var selectedPhoto by mutableStateOf<File?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshReceivedFiles()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Cyan, background = Navy, surface = Panel,
                onBackground = Color.White, onSurface = Color.White
            )) {
                DroidLinkHome(
                    serverUrl = serverUrl,
                    connectionStatus = connectionStatus,
                    transferMessage = transferMessage,
                    receivedFiles = receivedFiles,
                    selectedPhoto = selectedPhoto,
                    onOpenPhoto = { selectedPhoto = it },
                    onClosePhoto = { selectedPhoto = null },
                    onStart = { startWifiConnection() },
                    onStop = { stopWifiConnection() }
                )
            }
        }
    }

    private fun startWifiConnection() {
        if (transferServer != null) return
        try {
            val ip = findWifiIpv4()
            if (ip == null) {
                connectionStatus = "Нет активного Wi-Fi"
                transferMessage = "Подключи Vivo к Wi-Fi и повтори попытку."
                return
            }
            val server = LocalTransferServer(filesDir) { message ->
                runOnUiThread {
                    transferMessage = message
                    if (message.startsWith("Получен файл:")) refreshReceivedFiles()
                }
            }
            // Bind the port BEFORE showing a ready state. Previously the UI displayed
            // an address while the background thread might still be failing to bind.
            server.start()
            transferServer = server
            serverUrl = "http://$ip:8765"
            connectionStatus = "Сервер запущен"
            transferMessage = "Открой DroidLink на iPhone и подключись к этому Vivo."
        } catch (e: Exception) {
            transferServer = null
            serverUrl = null
            connectionStatus = "Ошибка запуска сервера"
            transferMessage = e.localizedMessage ?: "Не удалось открыть порт 8765."
        }
    }

    private fun refreshReceivedFiles() {
        val dir = File(filesDir, "received")
        receivedFiles.clear()
        receivedFiles.addAll(dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList())
    }

    private fun stopWifiConnection() {
        transferServer?.stop()
        transferServer = null
        serverUrl = null
        connectionStatus = "Не подключено"
        transferMessage = "Wi-Fi-подключение остановлено."
    }

    private fun findWifiIpv4(): String? {
        return try {
            val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = manager.activeNetwork ?: return null
            val capabilities = manager.getNetworkCapabilities(network) ?: return null
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
            val properties = manager.getLinkProperties(network) ?: return null
            properties.linkAddresses
                .mapNotNull { it.address as? Inet4Address }
                .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                ?.hostAddress
        } catch (_: Exception) { null }
    }

    override fun onDestroy() {
        transferServer?.stop()
        transferServer = null
        super.onDestroy()
    }
}

@Composable
private fun DroidLinkHome(
    serverUrl: String?,
    connectionStatus: String,
    transferMessage: String,
    receivedFiles: List<File>,
    selectedPhoto: File?,
    onOpenPhoto: (File) -> Unit,
    onClosePhoto: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    var showMirrorInfo by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = Navy) {
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF10243A), Navy)))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(Cyan.copy(alpha = 0.14f), RoundedCornerShape(15.dp)).padding(12.dp)) {
                    Icon(Icons.Filled.Devices, contentDescription = null, tint = Cyan)
                }
                Column(Modifier.padding(start = 12.dp)) {
                    Text("DroidLink", fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    Text("ANDROID  ↔  IPHONE", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
                }
                Spacer(Modifier.weight(1f))
                Text("0.4.0", color = Muted, fontSize = 11.sp)
            }

            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Wifi, tint = Cyan, contentDescription = null)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("Подключение по Wi-Fi", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                            Text(connectionStatus, color = if (serverUrl != null) Green else Muted, fontSize = 13.sp)
                        }
                        if (serverUrl != null) {
                            Icon(Icons.Filled.CheckCircle, tint = Green, contentDescription = "Сервер запущен")
                        }
                    }
                    Button(
                        onClick = if (serverUrl == null) onStart else onStop,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (serverUrl == null) Cyan else Color(0xFFB85C64),
                            contentColor = Navy
                        )
                    ) {
                        Icon(if (serverUrl == null) Icons.Filled.Link else Icons.Filled.LinkOff, contentDescription = null)
                        Text(if (serverUrl == null) "  Подключить iPhone по Wi-Fi" else "  Отключить", fontWeight = FontWeight.Bold)
                    }
                    Text(transferMessage, color = Muted, fontSize = 12.sp)
                    if (serverUrl != null) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                        Text("Адрес Vivo в локальной сети", color = Muted, fontSize = 12.sp)
                        Text(serverUrl, color = Cyan, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("1. Подключи оба устройства к одной Wi-Fi сети.\n2. Открой адрес выше в Safari на iPhone.\n3. Выбери фото или видео и нажми «Отправить».",
                            color = Color.White, fontSize = 13.sp, lineHeight = 20.sp)
                    }
                }
            }

            Text("ВОЗМОЖНОСТИ", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            FeatureCard(Icons.Filled.Folder, "Передача файлов", "Приём фото, видео и документов с iPhone по Wi-Fi")
            ReceivedGallery(files = receivedFiles, onOpenPhoto = onOpenPhoto)
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.ScreenShare, contentDescription = null, tint = Cyan)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text("Трансляция экрана iPhone", fontWeight = FontWeight.SemiBold)
                        Text("Приём AirPlay — отдельный модуль, пока не реализован", color = Muted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { showMirrorInfo = true }) { Text("Подробнее") }
                }
            }
            FeatureCard(Icons.Filled.LocationSearching, "Найти iPhone", "Для звукового поиска используй Apple «Локатор»")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallFeature(Icons.Filled.Wifi, "Wi-Fi")
                SmallFeature(Icons.Filled.BluetoothDisabled, "Без Bluetooth")
            }
            Text("Передача работает в пределах одной локальной Wi-Fi сети. Это не удалённое управление iPhone.",
                color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (showMirrorInfo) {
                AlertDialog(
                    onDismissRequest = { showMirrorInfo = false },
                    title = { Text("Зеркалирование экрана") },
                    text = { Text("Для показа живого экрана iPhone на Android нужен полноценный AirPlay-приёмник. Обычная Wi-Fi-связь сама по себе не передаёт экран. В этой версии доступна передача фото и видео через Safari; живое зеркалирование пока не работает.") },
                    confirmButton = { TextButton(onClick = { showMirrorInfo = false }) { Text("Понятно") } }
                )
            }
            if (selectedPhoto != null) FullScreenPhoto(file = selectedPhoto, onClose = onClosePhoto)
            Text("DroidLink 0.3.0 • Wi-Fi + Photo Gallery", color = Muted, fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
    }
}


@Composable
private fun ReceivedGallery(files: List<File>, onOpenPhoto: (File) -> Unit) {
    val photos = files.filter { it.extension.lowercase() in listOf("jpg","jpeg","png","webp","gif","bmp") }
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = Cyan)
                Text("Галерея DroidLink", modifier = Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("${photos.size} фото", color = Muted, fontSize = 12.sp)
            }
            if (photos.isEmpty()) {
                Text("Полученные фотографии появятся здесь. Нажми на фото, чтобы открыть его во весь экран.", color = Muted, fontSize = 12.sp)
            } else {
                photos.take(12).forEach { file ->
                    Row(Modifier.fillMaxWidth().clickable { onOpenPhoto(file) }.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Image, contentDescription = null, tint = Cyan)
                        Text(file.name, modifier = Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1, fontSize = 13.sp)
                        Text("Открыть", color = Cyan, fontSize = 12.sp)
                    }
                }
                Text("Нажми на фотографию для полноэкранного просмотра.", color = Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun FullScreenPhoto(file: File, onClose: () -> Unit) {
    val bitmap = remember(file.absolutePath, file.lastModified()) {
        try { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() } catch (_: Exception) { null }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (bitmap != null) {
                Image(bitmap = bitmap, contentDescription = file.name, modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            } else {
                Text("Не удалось открыть изображение", color = Color.White, modifier = Modifier.align(Alignment.Center))
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(14.dp)
                .background(Color(0x99000000), CircleShape)) {
                Icon(Icons.Filled.Close, contentDescription = "Закрыть", tint = Color.White)
            }
            Text(file.name, color = Color.White, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(18.dp))
        }
    }
}

@Composable
private fun FeatureCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Cyan)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun RowScope.SmallFeature(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, tint = Cyan)
            Text("  $title", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** Small local HTTP server: iPhone Safari uploads selected files to this Android device. */
private class LocalTransferServer(
    private val appFilesDir: File,
    private val onMessage: (String) -> Unit
) {
    private val running = AtomicBoolean(false)
    @Volatile private var socket: ServerSocket? = null
    private val receivedDir = File(appFilesDir, "received").apply { mkdirs() }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        // Bind synchronously so the app never reports "connected" before port 8765
        // is actually listening.
        val server = try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), 8765))
            }
        } catch (e: Exception) {
            running.set(false)
            throw e
        }
        socket = server
        Thread {
            try {
                while (running.get()) {
                    val client = server.accept()
                    Thread { handleClient(client) }.apply { isDaemon = true }.start()
                }
            } catch (e: Exception) {
                if (running.get()) onMessage("Ошибка Wi-Fi-сервера: ${e.localizedMessage}")
            } finally {
                running.set(false)
                try { server.close() } catch (_: Exception) {}
                socket = null
            }
        }.apply { name = "DroidLink-HTTP"; isDaemon = true }.start()
    }

    private fun handleClient(client: java.net.Socket) {
        client.use { connection ->
            try {
                connection.soTimeout = 15000
                val input = BufferedInputStream(connection.getInputStream())
                val headerBytes = ByteArrayOutputStream()
                var matched = 0
                while (headerBytes.size() < 16384 && matched < 4) {
                    val b = input.read()
                    if (b == -1) return
                    headerBytes.write(b)
                    matched = when {
                        matched == 0 && b == 13 -> 1
                        matched == 1 && b == 10 -> 2
                        matched == 2 && b == 13 -> 3
                        matched == 3 && b == 10 -> 4
                        b == 13 -> 1
                        else -> 0
                    }
                }
                val header = headerBytes.toString(StandardCharsets.ISO_8859_1.name())
                val lines = header.split("\r\n")
                val request = lines.firstOrNull()?.split(" ") ?: return
                val method = request.getOrNull(0) ?: return
                val target = request.getOrNull(1) ?: "/"
                val contentLength = lines.firstOrNull { it.startsWith("Content-Length:", true) }
                    ?.substringAfter(":")?.trim()?.toLongOrNull() ?: 0L

                when {
                    method == "GET" && target == "/" -> respond(connection, 200, "text/html; charset=utf-8", uploadPage().toByteArray())
                    method == "GET" && target.startsWith("/files") -> {
                        val files = receivedDir.listFiles()?.filter { it.isFile } ?: emptyList()
                        val body = files.joinToString("\n") { it.name }.ifEmpty { "Пока нет полученных файлов" }
                        respond(connection, 200, "text/plain; charset=utf-8", body.toByteArray(StandardCharsets.UTF_8))
                    }
                    method == "POST" && target.startsWith("/upload") -> {
                        if (contentLength <= 0 || contentLength > 100L * 1024L * 1024L) {
                            respond(connection, 400, "text/plain; charset=utf-8", "Недопустимый размер файла".toByteArray())
                        } else {
                            val rawName = target.substringAfter("name=", "upload.bin").substringBefore("&")
                            val decoded = try { URLDecoder.decode(rawName, "UTF-8") } catch (_: Exception) { "upload.bin" }
                            val safeName = decoded.substringAfterLast("/").substringAfterLast("\\")
                                .replace(Regex("[^a-zA-Z0-9А-Яа-я._ -]"), "_").take(100).ifBlank { "upload.bin" }
                            val outFile = uniqueFile(safeName)
                            outFile.outputStream().use { output ->
                                val buffer = ByteArray(8192)
                                var remaining = contentLength
                                while (remaining > 0) {
                                    val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                                    if (count < 0) throw java.io.EOFException("Файл передан не полностью")
                                    output.write(buffer, 0, count)
                                    remaining -= count
                                }
                            }
                            onMessage("Получен файл: ${outFile.name}")
                            respond(connection, 200, "text/plain; charset=utf-8", "Файл получен: ${outFile.name}".toByteArray(StandardCharsets.UTF_8))
                        }
                    }
                    else -> respond(connection, 404, "text/plain; charset=utf-8", "Not found".toByteArray())
                }
            } catch (e: Exception) {
                onMessage("Ошибка передачи: ${e.localizedMessage}")
                try { respond(connection, 500, "text/plain; charset=utf-8", "Ошибка передачи".toByteArray()) } catch (_: Exception) {}
            }
        }
    }

    private fun uniqueFile(name: String): File {
        var file = File(receivedDir, name)
        if (!file.exists()) return file
        val base = name.substringBeforeLast(".", name)
        val ext = name.substringAfterLast(".", "")
        var index = 1
        do {
            val suffix = if (ext.isBlank()) "" else ".$ext"
            file = File(receivedDir, "$base-$index$suffix")
            index++
        } while (file.exists())
        return file
    }

    private fun respond(client: java.net.Socket, status: Int, type: String, body: ByteArray) {
        val reason = if (status == 200) "OK" else if (status == 404) "Not Found" else "Bad Request"
        val header = "HTTP/1.1 $status $reason\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\nAccess-Control-Allow-Origin: *\r\n\r\n"
        client.getOutputStream().apply {
            write(header.toByteArray(StandardCharsets.ISO_8859_1))
            write(body)
            flush()
        }
    }

    private fun uploadPage(): String = """<!doctype html>
<html lang="ru"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta charset="utf-8"><title>DroidLink</title>
<style>
body{margin:0;background:#08111f;color:#fff;font:16px system-ui;padding:24px}
main{max-width:520px;margin:8vh auto;background:#111f32;padding:24px;border-radius:22px}
h1{color:#39d6e8}p{color:#a9bbce;line-height:1.5}
input,button{width:100%;box-sizing:border-box;margin:12px 0;padding:15px;border:0;border-radius:12px;font-size:16px}
button{background:#39d6e8;color:#08111f;font-weight:700}#status{white-space:pre-wrap;color:#62d6a5}
</style><main><h1>DroidLink</h1><p>Выбери фото, видео или документ. Файл будет передан на Android по локальной Wi-Fi сети.</p>
<input id="files" type="file" multiple><button onclick="send()">Отправить на Android</button><p id="status"></p>
<script>
async function send(){const f=document.getElementById('files').files;const s=document.getElementById('status');
if(!f.length){s.textContent='Сначала выбери файлы.';return}
for(const file of f){s.textContent='Передача: '+file.name;
try{const r=await fetch('/upload?name='+encodeURIComponent(file.name),{method:'POST',body:file});
if(!r.ok)throw new Error(await r.text());s.textContent+='\nГотово: '+file.name}
catch(e){s.textContent+='\nОшибка: '+e.message;return}}
s.textContent+='\nВсе файлы отправлены.'}
</script></main></html>"""

    fun stop() {
        running.set(false)
        try { socket?.close() } catch (_: Exception) {}
    }
}
