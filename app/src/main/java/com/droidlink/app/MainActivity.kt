package com.droidlink.app

import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import android.content.Context
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.audiofx.Visualizer
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import kotlinx.coroutines.launch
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
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.VideoView
import android.widget.MediaController
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray

private val Navy = Color(0xFF08111F)
private val Panel = Color(0x991A2B40)
private val Cyan = Color(0xFF39D6E8)
private val Muted = Color(0xFF91A4BA)
private val Green = Color(0xFF62D6A5)

class MainActivity : ComponentActivity() {
    private var transferServer: LocalTransferServer? = null
    private var serverActive by mutableStateOf(false)
    private var nsdManager: NsdManager? = null
    private var nsdListener: NsdManager.RegistrationListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var connectionStatus by mutableStateOf("Не подключено")
    private var transferMessage by mutableStateOf("Нажми кнопку, чтобы запустить Wi-Fi-подключение.")
    private val receivedFiles = mutableStateListOf<File>()
    private val chatMessages = mutableStateListOf<String>()
    private var chatDraft by mutableStateOf("")
    private var selectedPhoto by mutableStateOf<File?>(null)
    private var selectedVideo by mutableStateOf<File?>(null)
    private var bluetoothStatus by mutableStateOf("Передача через системное меню Android")
    private var musicStatus by mutableStateOf("Выбери аудиофайл на устройстве")
    private var musicTitle by mutableStateOf("Музыка не выбрана")
    private var musicPlaying by mutableStateOf(false)
    private var mediaPlayer: MediaPlayer? = null
    private var musicVisualizer: Visualizer? = null
    private var remoteMusicActive = false
    private var musicLevel by mutableStateOf(0f)
    private var pendingVisualizerSession = 0
    private val pickMusic = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) playSelectedMusic(uri)
    }
    private val pickPhotoToSend = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) sendPhotoToIPhone(uri)
    }
    private val requestAudioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) attachMusicVisualizer(pendingVisualizerSession)
        else musicStatus = "Музыка играет; для эквалайзера нужно разрешение на запись звука"
    }
    private val pickFileForBluetooth = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) shareFileOverBluetooth(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadChatHistory()
        refreshReceivedFiles()
        handleIncomingShare(intent)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Cyan, background = Navy, surface = Panel,
                onBackground = Color.White, onSurface = Color.White
            )) {
                DroidLinkHome(
                    serverActive = serverActive,
                    connectionStatus = connectionStatus,
                    transferMessage = transferMessage,
                    receivedFiles = receivedFiles,
                    selectedPhoto = selectedPhoto,
                    selectedVideo = selectedVideo,
                    chatMessages = chatMessages,
                    chatDraft = chatDraft,
                    onChatDraftChange = { chatDraft = it },
                    onSendChat = { sendChatMessage() },
                    onOpenPhoto = { selectedPhoto = it },
                    onClosePhoto = { selectedPhoto = null },
                    onOpenVideo = { selectedVideo = it },
                    onCloseVideo = { selectedVideo = null },
                    onStart = { startWifiConnection() },
                    onStop = { stopWifiConnection() },
                    bluetoothStatus = bluetoothStatus,
                    onSendBluetoothFile = { pickFileForBluetooth.launch(arrayOf("*/*")) },
                    musicStatus = musicStatus, musicTitle = musicTitle, musicPlaying = musicPlaying,
                    onPickMusic = { pickMusic.launch(arrayOf("audio/*")) },
                    onToggleMusic = { toggleMusic() },
                    musicLevel = musicLevel,
                    onSendPhoto = { pickPhotoToSend.launch(arrayOf("image/*")) }
                )
            }
        }
    }


    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShare(intent)
    }

    private fun handleIncomingShare(intent: Intent?) {
        if (intent == null) return
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (android.os.Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
                listOfNotNull(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (android.os.Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) ?: arrayListOf()
                else @Suppress("DEPRECATION") (intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) ?: arrayListOf())
            }
            else -> emptyList()
        }
        if (uris.isEmpty()) return
        Thread {
            var count = 0
            uris.forEach { uri ->
                try {
                    val name = queryDisplayName(uri) ?: "bluetooth_${System.currentTimeMillis()}.bin"
                    val safe = name.replace(Regex("[^a-zA-Z0-9А-Яа-я._ -]"), "_").take(100)
                    val target = uniqueReceivedFile(safe)
                    contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().buffered().use { output -> input.copyTo(output) }
                    }
                    count++
                } catch (_: Exception) { }
            }
            runOnUiThread {
                refreshReceivedFiles()
                bluetoothStatus = if (count > 0) "Принято файлов: $count" else "Не удалось принять файл"
                transferMessage = bluetoothStatus
            }
        }.start()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun uniqueReceivedFile(name: String): File {
        val dir = File(filesDir, "received").apply { mkdirs() }
        var target = File(dir, name)
        if (!target.exists()) return target
        val base = name.substringBeforeLast(".", name)
        val ext = name.substringAfterLast(".", "")
        var i = 1
        do {
            target = File(dir, if (ext.isBlank()) "$base-$i" else "$base-$i.$ext")
            i++
        } while (target.exists())
        return target
    }

    private fun shareFileOverBluetooth(uri: Uri) {
        try {
            val mime = contentResolver.getType(uri) ?: "*/*"
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = android.content.ClipData.newUri(contentResolver, "DroidLink file", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, "Отправить через Bluetooth или другое приложение"))
            bluetoothStatus = "Выбери Bluetooth и затем Philips Xenium E218."
        } catch (e: Exception) {
            bluetoothStatus = "Не удалось открыть отправку: ${e.localizedMessage}"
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
            val server = LocalTransferServer(filesDir,
                onMessage = { message -> runOnUiThread {
                    transferMessage = message
                    if (message.startsWith("iPhone подключён:")) connectionStatus = "Подключено: iPhone"
                    if (message.startsWith("Получен файл:") || message.startsWith("Файл принят") || message.startsWith("Фото сохранено") || message.startsWith("Видео сохранено")) refreshReceivedFiles()
                } },
                onChat = { message -> runOnUiThread { appendChatMessage("iPhone: $message") } },
                onMusicCommand = { action, filename, position -> applyRemoteMusicCommand(action, filename, position) },
                onFileReceived = { file ->
                    try { publishReceivedFileToGallery(file) }
                    catch (error: Exception) { "Файл принят в DroidLink, но не добавлен в галерею: ${error.localizedMessage}" }
                }
            )
            // Bind the port BEFORE showing a ready state. Previously the UI displayed
            // an address while the background thread might still be failing to bind.
            server.start()
            transferServer = server
            serverActive = true
            advertiseOnWifi()
            connectionStatus = "Ожидание iPhone"
            transferMessage = "IP Vivo: $ip\nАвтопоиск включён. Если телефон не появится, введи этот адрес на iPhone: $ip"
        } catch (e: Exception) {
            transferServer = null
            serverActive = false
            connectionStatus = "Ошибка запуска сервера"
            transferMessage = e.localizedMessage ?: "Не удалось открыть порт 8765."
        }
    }

    private fun sendPhotoToIPhone(uri: Uri) {
        if (!serverActive) { transferMessage = "Сначала включи Wi-Fi-подключение."; return }
        Thread {
            try {
                val name = (queryDisplayName(uri) ?: "DroidLink-photo.jpg")
                    .replace(Regex("[^a-zA-Z0-9А-Яа-я._ -]"), "_").take(100)
                val tempDir = File(filesDir, "outgoing").apply { mkdirs() }
                val file = File(tempDir, "${System.currentTimeMillis()}-$name")
                contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().buffered().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Не удалось прочитать фото")
                require(file.length() in 1..(20L * 1024L * 1024L)) { "Фото должно быть меньше 20 МБ" }
                transferServer?.queueOutgoingPhoto(file)
                runOnUiThread { transferMessage = "Фото в очереди. Открой DroidLink на iPhone для получения." }
            } catch (e: Exception) {
                runOnUiThread { transferMessage = "Не удалось подготовить фото: ${e.localizedMessage}" }
            }
        }.start()
    }

    private fun playSelectedMusic(uri: Uri) {
        try {
            remoteMusicActive = false
            releaseMusicVisualizer()
            mediaPlayer?.release()
            musicTitle = queryDisplayName(uri) ?: "Аудиофайл"
            musicStatus = "Загрузка трека…"
            mediaPlayer = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri)
                setOnPreparedListener { player ->
                    player.start(); musicPlaying = true; musicStatus = "Воспроизведение"
                    attachMusicVisualizer(player.audioSessionId)
                }
                setOnCompletionListener { musicPlaying = false; musicStatus = "Трек завершён" }
                setOnErrorListener { _, what, extra -> runOnUiThread { musicPlaying = false; musicStatus = "Ошибка аудио: $what/$extra" }; true }
                prepareAsync()
            }
        } catch (e: Exception) { musicStatus = "Не удалось открыть аудио: ${e.localizedMessage}" }
    }

    private fun attachMusicVisualizer(sessionId: Int) {
        releaseMusicVisualizer()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingVisualizerSession = sessionId
            requestAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
            musicStatus = "Разреши доступ к микрофону для живого эквалайзера"
            return
        }
        try {
            musicVisualizer = Visualizer(sessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1]
                setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, data: ByteArray?, samplingRate: Int) {}
                    override fun onFftDataCapture(v: Visualizer?, data: ByteArray?, samplingRate: Int) {
                        if (data == null || data.size < 8) return
                        var total = 0.0
                        for (index in 2 until data.size step 2) total += kotlin.math.abs(data[index].toInt())
                        val level = (total / (data.size / 2)).toFloat().coerceIn(0f, 128f) / 128f
                        runOnUiThread { musicLevel = level }
                    }
                }, Visualizer.getMaxCaptureRate() / 2, false, true)
                enabled = true
            }
        } catch (_: Exception) {
            musicStatus = "Музыка играет; эквалайзер недоступен без разрешения на запись звука"
        }
    }

    private fun releaseMusicVisualizer() {
        try { musicVisualizer?.enabled = false; musicVisualizer?.release() } catch (_: Exception) {}
        musicVisualizer = null
        musicLevel = 0f
    }

    private fun applyRemoteMusicCommand(action: Int, filename: String, positionMs: Long) {
        runOnUiThread {
            try {
                val receivedDir = File(filesDir, "received")
                val requestedName = filename.substringAfterLast("/")
                val base = requestedName.substringBeforeLast(".", requestedName)
                val ext = requestedName.substringAfterLast(".", "")
                val track = receivedDir.listFiles()?.filter { file ->
                    file.name == requestedName || (file.name.startsWith("$base-") && (ext.isEmpty() || file.extension.equals(ext, true)))
                }?.maxByOrNull { it.lastModified() } ?: File(receivedDir, requestedName)
                if (action == 1) {
                    if (!track.exists()) { musicStatus = "На Vivo не найден трек: ${track.name}"; return@runOnUiThread }
                    releaseMusicVisualizer()
                    mediaPlayer?.release()
                    remoteMusicActive = true
                    musicTitle = track.name
                    musicStatus = "Синхронизация с iPhone…"
                    mediaPlayer = MediaPlayer().apply {
                        setDataSource(track.absolutePath)
                        setOnPreparedListener { player ->
                            player.seekTo(positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                            player.start()
                            musicPlaying = true
                            musicStatus = "Синхронное воспроизведение"
                            attachMusicVisualizer(player.audioSessionId)
                        }
                        setOnErrorListener { _, what, extra ->
                            musicStatus = "Ошибка аудио: $what/$extra"
                            musicPlaying = false
                            true
                        }
                        prepareAsync()
                    }
                } else {
                    val player = mediaPlayer ?: return@runOnUiThread
                    if (action == 2) {
                        if (player.isPlaying) player.pause()
                        musicPlaying = false
                        musicStatus = "Пауза (синхронно)"
                    } else if (action == 3) {
                        player.seekTo(positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                    }
                }
            } catch (e: Exception) { musicStatus = "Ошибка синхронизации: ${e.localizedMessage}" }
        }
    }

    private fun toggleMusic() {
        val player = mediaPlayer ?: run { musicStatus = "Сначала выбери аудиофайл"; return }
        try {
            val action: Int
            if (player.isPlaying) {
                player.pause(); musicPlaying = false; musicStatus = "Пауза"
                action = 2
            } else {
                player.start(); musicPlaying = true; musicStatus = "Синхронное воспроизведение"
                action = 1
            }
            if (remoteMusicActive) {
                transferServer?.queueOutgoingMusic(action, musicTitle, player.currentPosition.toLong())
            }
        } catch (_: Exception) { musicStatus = "Плеер ещё загружается" }
    }

    private fun sendChatMessage() {
        val message = chatDraft.trim()
        if (message.isEmpty()) return
        if (!serverActive) { transferMessage = "Сначала включи обнаружение устройств."; return }
        transferServer?.queueOutgoingMessage(message)
        appendChatMessage("Vivo: $message")
        chatDraft = ""
    }

    private fun loadChatHistory() {
        chatMessages.clear()
        try {
            val saved = getSharedPreferences("droidlink_chat", MODE_PRIVATE).getString("messages", "[]") ?: "[]"
            val array = JSONArray(saved)
            for (index in 0 until array.length()) chatMessages.add(array.optString(index))
        } catch (_: Exception) {
            chatMessages.clear()
        }
    }

    private fun appendChatMessage(message: String) {
        chatMessages.add(message)
        while (chatMessages.size > 500) chatMessages.removeAt(0)
        val array = JSONArray()
        chatMessages.forEach { array.put(it) }
        getSharedPreferences("droidlink_chat", MODE_PRIVATE).edit()
            .putString("messages", array.toString()).apply()
    }

    private fun publishReceivedFileToGallery(file: File): String {
        val extension = file.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: return "Получен файл: ${file.name} (внутри DroidLink)"
        val collection = when {
            mime.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            mime.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else -> return "Получен файл: ${file.name} (внутри DroidLink)"
        }
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            return "Получен файл: ${file.name} (внутри DroidLink)"
        }
        val folder = if (mime.startsWith("image/")) "Pictures/DroidLink" else "Movies/DroidLink"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(collection, values)
            ?: throw IllegalStateException("Android не создал запись в галерее")
        try {
            contentResolver.openOutputStream(uri, "w")?.use { output ->
                file.inputStream().buffered().use { input -> input.copyTo(output) }
            } ?: throw IllegalStateException("Не удалось записать файл в галерею")
            val complete = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            contentResolver.update(uri, complete, null, null)
            return if (mime.startsWith("image/")) "Фото сохранено в галерею: ${file.name}"
                   else "Видео сохранено в галерею: ${file.name}"
        } catch (error: Exception) {
            contentResolver.delete(uri, null, null)
            throw error
        }
    }

    private fun refreshReceivedFiles() {
        val dir = File(filesDir, "received")
        receivedFiles.clear()
        receivedFiles.addAll(dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList())
    }

    private fun stopWifiConnection() {
        stopAdvertising()
        transferServer?.stop()
        transferServer = null
        serverActive = false
        connectionStatus = "Не подключено"
        transferMessage = "Wi-Fi-подключение остановлено."
    }

    private fun findWifiIpv4(): String? {
        // Never use the generic active network blindly: while the Vivo hotspot
        // is enabled Android often reports cellular data as active. That IP is
        // unreachable from the iPhone. Prefer the actual Wi-Fi/AP interface.
        try {
            val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = manager.activeNetwork
            val capabilities = network?.let { manager.getNetworkCapabilities(it) }
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                val wifiAddress = manager.getLinkProperties(network)?.linkAddresses
                    ?.mapNotNull { it.address as? Inet4Address }
                    ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    ?.hostAddress
                if (wifiAddress != null) return wifiAddress
            }
        } catch (_: Exception) { }
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val preferred = interfaces
                .filter { it.isUp && !it.isLoopback }
                .sortedBy {
                    when (it.name.lowercase()) {
                        "wlan0", "wifi0" -> 0
                        "ap0", "swlan0", "softap0", "wlan1" -> 1
                        else -> 2
                    }
                }
            preferred.asSequence()
                .filter { iface ->
                    val name = iface.name.lowercase()
                    name.startsWith("wlan") || name in setOf("ap0", "swlan0", "softap0", "wifi0")
                }
                .flatMap { it.inetAddresses.toList().asSequence() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                ?.hostAddress
                ?: preferred.asSequence()
                    .filterNot { it.name.lowercase().startsWith("rmnet") || it.name.lowercase().startsWith("ccmni") }
                    .flatMap { it.inetAddresses.toList().asSequence() }
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    ?.hostAddress
        } catch (_: Exception) { null }
    }

    private fun advertiseOnWifi() {
        // Keep Wi-Fi multicast available while Android advertises the Bonjour/mDNS service.
        // Without this lock some devices/APs fail to make the service discoverable to iOS.
        val wifiManager = getSystemService(Context.WIFI_SERVICE) as WifiManager
        multicastLock = wifiManager.createMulticastLock("DroidLink-mDNS").apply {
            setReferenceCounted(false)
            acquire()
        }
        val manager = getSystemService(Context.NSD_SERVICE) as NsdManager
        nsdManager = manager
        val info = NsdServiceInfo().apply {
            serviceName = "DroidLink-Vivo"
            serviceType = "_droidlink._tcp."
            port = 8765
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                runOnUiThread { transferMessage = "Vivo опубликован в сети. Ищи его в DroidLink на iPhone." }
            }
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                runOnUiThread { transferMessage = "Автообнаружение не запустилось (код $errorCode)." }
            }
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        nsdListener = listener
        manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    private fun stopAdvertising() {
        try { nsdListener?.let { nsdManager?.unregisterService(it) } } catch (_: Exception) {}
        nsdListener = null
        nsdManager = null
        try { multicastLock?.let { if (it.isHeld) it.release() } } catch (_: Exception) {}
        multicastLock = null
    }

    override fun onDestroy() {
        stopAdvertising()
        transferServer?.stop()
        transferServer = null
        mediaPlayer?.release()
        mediaPlayer = null
        super.onDestroy()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DroidLinkHome(
    serverActive: Boolean,
    connectionStatus: String,
    transferMessage: String,
    receivedFiles: List<File>,
    selectedPhoto: File?,
    selectedVideo: File?,
    chatMessages: List<String>,
    chatDraft: String,
    onChatDraftChange: (String) -> Unit,
    onSendChat: () -> Unit,
    onOpenPhoto: (File) -> Unit,
    onClosePhoto: () -> Unit,
    onOpenVideo: (File) -> Unit,
    onCloseVideo: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    bluetoothStatus: String,
    onSendBluetoothFile: () -> Unit,
    musicStatus: String,
    musicTitle: String,
    musicPlaying: Boolean,
    onPickMusic: () -> Unit,
    onToggleMusic: () -> Unit,
    musicLevel: Float,
    onSendPhoto: () -> Unit
) {
    var showMirrorInfo by remember { mutableStateOf(false) }
    val displayRefreshRate = ((androidx.compose.ui.platform.LocalContext.current as? ComponentActivity)
        ?.windowManager?.defaultDisplay?.refreshRate ?: 60f)
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val chatAnchor = remember { BringIntoViewRequester() }
    val photoAnchor = remember { BringIntoViewRequester() }
    val musicAnchor = remember { BringIntoViewRequester() }
    Surface(Modifier.fillMaxSize(), color = Navy) {
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF10243A), Navy)))
                .verticalScroll(scrollState)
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
                Text("1.0.0", color = Muted, fontSize = 11.sp)
            }

            Card(modifier = Modifier.fillMaxWidth().shadow(22.dp, RoundedCornerShape(24.dp)).border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.42f), Cyan.copy(alpha = 0.18f), Color.White.copy(alpha = 0.06f))), RoundedCornerShape(24.dp)), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Wifi, tint = Cyan, contentDescription = null)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("Подключение по Wi-Fi", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                            Text(connectionStatus, color = if (serverActive) Green else Muted, fontSize = 13.sp)
                        }
                        if (serverActive) {
                            Icon(Icons.Filled.CheckCircle, tint = Green, contentDescription = "Сервер запущен")
                        }
                    }
                    Button(
                        onClick = if (!serverActive) onStart else onStop,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (!serverActive) Cyan else Color(0xFFB85C64),
                            contentColor = Navy
                        )
                    ) {
                        Icon(if (!serverActive) Icons.Filled.Link else Icons.Filled.LinkOff, contentDescription = null)
                        Text(if (!serverActive) "  Включить обнаружение" else "  Отключить", fontWeight = FontWeight.Bold)
                    }
                    Text(transferMessage, color = Muted, fontSize = 12.sp)
                    if (serverActive) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                        Text("Автоматическое обнаружение включено", color = Cyan, fontWeight = FontWeight.SemiBold)
                        Text("Открой DroidLink на iPhone. Vivo появится в списке устройств — IP вводить не нужно.",
                            color = Color.White, fontSize = 13.sp, lineHeight = 20.sp)
                    }
                }
            }

            Text("ВОЗМОЖНОСТИ", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = Cyan)
                        Text("Отправка фото на iPhone", modifier = Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
                    }
                    Text("Выбери изображение — оно появится в DroidLink на iPhone.", color = Muted, fontSize = 12.sp)
                    Button(onClick = onSendPhoto, modifier = Modifier.fillMaxWidth(), enabled = serverActive) {
                        Icon(Icons.Filled.Send, contentDescription = null)
                        Text("  Отправить фото на iPhone")
                    }
                }
            }
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ТЕСТ ЭКРАНА И КАНАЛА", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Экран Vivo: ${displayRefreshRate.toInt()} Гц (максимальная частота дисплея)", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Проверку FPS передачи запусти на iPhone — она измерит обмен контрольными кадрами и задержку до Vivo.", color = Muted, fontSize = 12.sp)
                }
            }
            FeatureCard(Icons.Filled.Folder, "Передача файлов", "Приём фото, видео и документов с iPhone по Wi-Fi")
            Card(modifier = Modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(22.dp)).border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.34f), Cyan.copy(alpha = 0.14f), Color.White.copy(alpha = 0.05f))), RoundedCornerShape(22.dp)), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = Cyan)
                        Text("Bluetooth Legacy", modifier = Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
                    }
                    Text("Отправка на Philips Xenium E218 через системный Bluetooth Android. Входящие файлы, отправленные на DroidLink, сохраняются в галерею файлов.", color = Muted, fontSize = 12.sp)
                    Button(onClick = onSendBluetoothFile, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Send, contentDescription = null)
                        Text("  Выбрать файл и отправить")
                    }
                    Text(bluetoothStatus, color = Cyan, fontSize = 12.sp)
                }
            }
            ChatPanel(messages = chatMessages, draft = chatDraft, onDraftChange = onChatDraftChange, onSend = onSendChat,
                modifier = Modifier.bringIntoViewRequester(chatAnchor))
            ReceivedGallery(files = receivedFiles, onOpenPhoto = onOpenPhoto, onOpenVideo = onOpenVideo,
                modifier = Modifier.bringIntoViewRequester(photoAnchor))
            MusicPanel(title = musicTitle, status = musicStatus, playing = musicPlaying,
                onPick = onPickMusic, onToggle = onToggleMusic, musicLevel = musicLevel,
                modifier = Modifier.bringIntoViewRequester(musicAnchor))
            Card(modifier = Modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(22.dp)).border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp)), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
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
                SmallFeature(Icons.Filled.Bluetooth, "Bluetooth")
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
            if (selectedVideo != null) FullScreenVideo(file = selectedVideo!!, onClose = onCloseVideo)
            Box(Modifier.fillMaxWidth().shadow(26.dp, RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(Color(0xCCB8F4FF), Color(0x99213D59), Color(0xCC101E32))), RoundedCornerShape(28.dp))
                .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.72f), Cyan.copy(alpha = 0.34f), Color.White.copy(alpha = 0.12f))), RoundedCornerShape(28.dp))
                .padding(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    val tabs = listOf(Icons.Filled.Home to "Главная", Icons.Filled.Chat to "Чат",
                        Icons.Filled.PhotoLibrary to "Фото", Icons.Filled.MusicNote to "Музыка")
                    tabs.forEachIndexed { index, item ->
                        Column(Modifier.weight(1f).clickable {
                            scope.launch {
                                when (index) {
                                    0 -> scrollState.animateScrollTo(0)
                                    1 -> chatAnchor.bringIntoView()
                                    2 -> photoAnchor.bringIntoView()
                                    3 -> musicAnchor.bringIntoView()
                                }
                            }
                        }.background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(17.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(17.dp))
                            .padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(item.first, contentDescription = item.second, tint = Color.White)
                            Text(item.second, color = Color.White.copy(alpha = 0.88f), fontSize = 10.sp)
                        }
                    }
                }
            }
            Text("DroidLink 1.0.0 • Wi-Fi + Bluetooth", color = Muted, fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
    }
}


@Composable
private fun ChatPanel(messages: List<String>, draft: String, onDraftChange: (String) -> Unit, onSend: () -> Unit, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Chat, contentDescription = null, tint = Cyan)
                Text("Чат устройств", modifier = Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
            }
            if (messages.isEmpty()) Text("Сообщения появятся здесь после подключения iPhone.", color = Muted, fontSize = 12.sp)
            else messages.takeLast(30).forEach { Text(it, color = Color.White, fontSize = 13.sp) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = draft, onValueChange = onDraftChange, modifier = Modifier.weight(1f),
                    placeholder = { Text("Сообщение…") }, singleLine = true)
                IconButton(onClick = onSend) { Icon(Icons.Filled.Send, contentDescription = "Отправить", tint = Cyan) }
            }
        }
    }
}

@Composable
private fun ReceivedGallery(files: List<File>, onOpenPhoto: (File) -> Unit, onOpenVideo: (File) -> Unit, modifier: Modifier = Modifier) {
    val photos = files.filter { it.extension.lowercase() in listOf("jpg","jpeg","png","webp","gif","bmp") }
    val videos = files.filter { it.extension.lowercase() in listOf("mp4","m4v","mov","3gp","webm","mkv") }
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = Cyan)
                Text("Галерея DroidLink", modifier = Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("${photos.size} фото • ${videos.size} видео", color = Muted, fontSize = 12.sp)
            }
            if (photos.isEmpty() && videos.isEmpty()) {
                Text("Полученные фото и видео появятся здесь.", color = Muted, fontSize = 12.sp)
            } else {
                photos.take(12).forEach { file ->
                    Row(Modifier.fillMaxWidth().clickable { onOpenPhoto(file) }.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Image, contentDescription = null, tint = Cyan)
                        Text(file.name, modifier = Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1, fontSize = 13.sp)
                        Text("Фото", color = Cyan, fontSize = 12.sp)
                    }
                }
                videos.take(12).forEach { file ->
                    Row(Modifier.fillMaxWidth().clickable { onOpenVideo(file) }.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = Cyan)
                        Text(file.name, modifier = Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1, fontSize = 13.sp)
                        Text("Играть", color = Cyan, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FullScreenVideo(file: File, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            color = Color(0xFF07111F),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(file.name, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1)
                    TextButton(onClick = onClose) { Text("Закрыть") }
                }
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    factory = { context ->
                        VideoView(context).apply {
                            setMediaController(MediaController(context))
                            setVideoPath(file.absolutePath)
                            setOnPreparedListener { player -> player.start() }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun MusicPanel(title: String, status: String, playing: Boolean, onPick: () -> Unit,
                       onToggle: () -> Unit, musicLevel: Float, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Cyan)
                Text("Музыкальный плеер", modifier = Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
            }
            Text(title, color = Color.White, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPick, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.LibraryMusic, contentDescription = null)
                    Text("  Выбрать трек")
                }
                FilledTonalButton(onClick = onToggle, modifier = Modifier.weight(1f)) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null)
                    Text(if (playing) " Пауза" else " Играть")
                }
            }
            Row(Modifier.fillMaxWidth().height(38.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(28) { index ->
                    val wave = (0.15f + musicLevel * (0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(index * 0.72f)))).coerceIn(0.12f, 1f)
                    Box(Modifier.weight(1f).height((8f + 29f * wave).dp).background(Cyan.copy(alpha = 0.88f), RoundedCornerShape(4.dp)))
                }
            }
            Text(status, color = Cyan, fontSize = 12.sp)
            Text("Полосы реагируют на аудиосигнал. Управление синхронизируется с iPhone.", color = Muted, fontSize = 11.sp)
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

/** Native binary TCP receiver; no HTTP or browser. */
private class LocalTransferServer(
    private val appFilesDir: File,
    private val onMessage: (String) -> Unit,
    private val onChat: (String) -> Unit,
    private val onMusicCommand: (Int, String, Long) -> Unit,
    private val onFileReceived: (File) -> String
) {
    private val outgoingChat = java.util.concurrent.ConcurrentLinkedQueue<String>()
    private val outgoingMusic = java.util.concurrent.ConcurrentLinkedQueue<Triple<Int, String, Long>>()
    private val outgoingPhotos = java.util.concurrent.ConcurrentLinkedQueue<File>()
    fun queueOutgoingMessage(message: String) { outgoingChat.add(message.take(2000)) }
    fun queueOutgoingPhoto(file: File) { if (file.exists() && file.length() in 1..(20L * 1024L * 1024L)) outgoingPhotos.add(file) }
    fun queueOutgoingMusic(action: Int, filename: String, positionMs: Long) {
        outgoingMusic.add(Triple(action, filename.take(1024), positionMs.coerceAtLeast(0L)))
    }
    private val running = AtomicBoolean(false)
    @Volatile private var socket: ServerSocket? = null
    private val receivedDir = File(appFilesDir, "received").apply { mkdirs() }
    fun start() {
        if (!running.compareAndSet(false, true)) return
        val server = try { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), 8765)) } }
        catch (e: Exception) { running.set(false); throw e }
        socket = server
        Thread {
            try {
                while (running.get()) {
                    val client = server.accept()
                    Thread { handleClient(client) }.apply { isDaemon = true }.start()
                }
            } catch (e: Exception) {
                if (running.get()) onMessage("Ошибка TCP-сервера: ${e.localizedMessage}")
            } finally {
                running.set(false)
                try { server.close() } catch (_: Exception) {}
                socket = null
            }
        }.apply { name = "DroidLink-TCP"; isDaemon = true }.start()
    }
    private fun handleClient(client: java.net.Socket) {
        client.use { connection ->
            try {
                connection.soTimeout = 60000
                val input = DataInputStream(connection.getInputStream())
                val output = DataOutputStream(connection.getOutputStream())
                require(input.readInt() == 0x444C4E4B) { "Неверный протокол DroidLink" }
                when (input.readInt()) {
                    2 -> {
                        val length = input.readInt()
                        require(length in 1..8000) { "Недопустимое сообщение" }
                        val bytes = ByteArray(length)
                        input.readFully(bytes)
                        onChat(String(bytes, StandardCharsets.UTF_8))
                        output.writeInt(0x4F4B4159)
                        output.flush()
                        return
                    }
                    3 -> {
                        val pending = mutableListOf<String>()
                        while (true) { val item = outgoingChat.poll() ?: break; pending.add(item) }
                        output.writeInt(pending.size)
                        pending.forEach { msg ->
                            val bytes = msg.toByteArray(StandardCharsets.UTF_8)
                            output.writeInt(bytes.size)
                            output.write(bytes)
                        }
                        output.flush()
                        return
                    }
                    6 -> {
                        val pending = mutableListOf<File>()
                        while (true) { val item = outgoingPhotos.poll() ?: break; pending.add(item) }
                        output.writeInt(pending.size)
                        pending.forEach { file ->
                            val name = file.name.substringAfter('-', file.name).toByteArray(StandardCharsets.UTF_8)
                            output.writeInt(name.size)
                            output.write(name)
                            output.writeLong(file.length())
                            file.inputStream().buffered().use { it.copyTo(output) }
                            file.delete()
                        }
                        output.flush()
                        return
                    }
                    8 -> {
                        output.writeInt(0x4F4B4159)
                        output.flush()
                        onMessage("iPhone подключён: ${connection.inetAddress.hostAddress}")
                        return
                    }
                    7 -> {
                        val frameId = input.readInt()
                        output.writeInt(frameId)
                        output.flush()
                        return
                    }
                    5 -> {
                        val pending = mutableListOf<Triple<Int, String, Long>>()
                        while (true) { val item = outgoingMusic.poll() ?: break; pending.add(item) }
                        output.writeInt(pending.size)
                        pending.forEach { item ->
                            val name = item.second.toByteArray(StandardCharsets.UTF_8)
                            output.writeInt(item.first)
                            output.writeInt(name.size)
                            output.write(name)
                            output.writeLong(item.third)
                        }
                        output.flush()
                        return
                    }
                    4 -> {
                        val action = input.readInt()
                        require(action in 1..3) { "Неизвестная команда музыки" }
                        val nameLength = input.readInt()
                        require(nameLength in 1..1024) { "Недопустимое имя трека" }
                        val nameBytes = ByteArray(nameLength)
                        input.readFully(nameBytes)
                        val filename = String(nameBytes, StandardCharsets.UTF_8)
                        val position = input.readLong().coerceAtLeast(0L)
                        onMusicCommand(action, filename, position)
                        output.writeInt(0x4F4B4159)
                        output.flush()
                        return
                    }
                    1 -> Unit
                    else -> throw IllegalArgumentException("Неизвестная команда DroidLink")
                }
                val count = input.readInt()
                require(count in 1..20) { "Недопустимое число файлов" }
                repeat(count) {
                    val nameLength = input.readInt()
                    require(nameLength in 1..1024) { "Недопустимое имя файла" }
                    val nameBytes = ByteArray(nameLength)
                    input.readFully(nameBytes)
                    val rawName = String(nameBytes, StandardCharsets.UTF_8)
                    val size = input.readLong()
                    require(size in 1..(100L * 1024L * 1024L)) { "Недопустимый размер файла" }
                    val safeName = rawName.substringAfterLast("/").substringAfterLast("\\\\")
                        .replace(Regex("[^a-zA-Z0-9А-Яа-я._ -]"), "_").take(100).ifBlank { "received.bin" }
                    val outFile = uniqueFile(safeName)
                    outFile.outputStream().buffered().use { stream ->
                        val buffer = ByteArray(16384)
                        var remaining = size
                        while (remaining > 0) {
                            val amount = minOf(buffer.size.toLong(), remaining).toInt()
                            input.readFully(buffer, 0, amount)
                            stream.write(buffer, 0, amount)
                            remaining -= amount
                        }
                    }
                    onMessage(onFileReceived(outFile))
                }
                output.writeInt(0x4F4B4159)
                output.flush()
                onMessage("Передача завершена успешно.")
            } catch (e: Exception) {
                onMessage("Ошибка передачи: ${e.localizedMessage ?: "неизвестная ошибка"}")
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
    fun stop() { running.set(false); try { socket?.close() } catch (_: Exception) {} }
}
