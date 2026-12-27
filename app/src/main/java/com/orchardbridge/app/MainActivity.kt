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
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val ACTION_USB_PERMISSION = "com.orchardbridge.app.USB_PERMISSION"
private val Bg = Color(0xFF080E18)
private val Panel = Color(0xFF121E2D)
private val Accent = Color(0xFF65D9E8)
private val Muted = Color(0xFF9AAEC3)

data class UsbRow(
    val device: UsbDevice,
    val title: String,
    val detail: String,
    val isApple: Boolean,
    val hasPermission: Boolean
)

class MainActivity : ComponentActivity() {
    private lateinit var usbManager: UsbManager
    private val rows = mutableStateListOf<UsbRow>()
    private val imageNames = mutableStateListOf<String>()
    private var status by mutableStateOf("Подключи iPhone кабелем USB‑C → Lightning.")
    private var selectedImageStatus by mutableStateOf("Пока нет добавленных образов.")
    private var permissionMessage by mutableStateOf("Проверка USB пока ничего не меняет на iPhone.")

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    status = if (granted) "Android разрешил доступ к USB-устройству." else "Доступ к USB не разрешён."
                    refreshDevices()
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED -> refreshDevices()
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
                        selectedImageStatus = "Добавлен в список: $name"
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
                                Text("USB-проверка Vivo → iPhone. Сначала проверяем связь, затем подключаем загрузчик.", color = Muted, fontSize = 13.sp)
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
                                    if (rows.isEmpty()) {
                                        Text("USB-устройства не обнаружены. Проверь OTG и кабель с передачей данных.", color = Muted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                        items(rows, key = { it.device.deviceName }) { row ->
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Text(row.title, fontWeight = FontWeight.SemiBold)
                                    Text(row.detail, color = Muted, fontSize = 12.sp)
                                    if (row.isApple && !row.hasPermission) {
                                        Button(onClick = { requestUsbPermission(row.device) }) { Text("Разрешить доступ к iPhone") }
                                    } else if (row.isApple) {
                                        Text("USB-доступ разрешён. Устройство обнаружено.", color = Accent, fontSize = 12.sp)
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
                                    Text("Можно добавить ISO/IMG в каталог. Это пока только список файлов: приложение ещё не запускает произвольные ISO.", color = Muted, fontSize = 12.sp)
                                    Button(onClick = { picker.launch(arrayOf("application/octet-stream", "application/x-iso9660-image", "*/*")) }) {
                                        Text("Добавить ISO / IMG")
                                    }
                                    Text(selectedImageStatus, color = Accent, fontSize = 12.sp)
                                    imageNames.forEach { name ->
                                        Divider(color = Color(0xFF26384D))
                                        Text(name, color = Color.White, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2A3B)), shape = RoundedCornerShape(18.dp)) {
                                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Важно перед установкой", fontWeight = FontWeight.Bold, color = Accent)
                                    Text("Установка Linux может изменить разметку памяти iPhone. На этом этапе приложение ничего не прошивает, не удаляет и не меняет в iOS. Сначала проверим, видит ли Vivo телефон по USB.", color = Muted, fontSize = 12.sp)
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
            this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        usbManager.requestPermission(device, pending)
    }

    private fun refreshDevices() {
        rows.clear()
        for (device in usbManager.deviceList.values) {
            val apple = device.vendorId == 0x05AC
            val mode = when {
                apple && device.productId == 0x1227 -> "Apple iPhone — DFU mode"
                apple && device.productId == 0x1281 -> "Apple iPhone — recovery"
                apple -> "Устройство Apple"
                else -> "USB-устройство"
            }
            val details = "VID 0x%04X • PID 0x%04X • %d интерфейс(ов) • %d конфигурация(й)".format(
                device.vendorId, device.productId, device.interfaceCount, device.configurationCount
            )
            rows.add(UsbRow(device, mode, details, apple, usbManager.hasPermission(device)))
        }
        val appleFound = rows.any { it.isApple }
        status = when {
            appleFound -> "iPhone обнаружен через USB."
            rows.isNotEmpty() -> "USB работает: обнаружено " + rows.size + " устройство(а), но iPhone пока не найден."
            else -> "Ожидание USB-устройства…"
        }
        permissionMessage = if (appleFound) {
            "Следующий безопасный шаг — разрешить Android доступ к USB-устройству."
        } else {
            "Для iPhone 7 в DFU ожидается Apple VID 0x05AC / PID 0x1227."
        }
    }

    private fun displayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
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
