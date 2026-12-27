package com.droidlink.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF08111F)
private val Panel = Color(0xFF111F32)
private val Cyan = Color(0xFF39D6E8)
private val Muted = Color(0xFF91A4BA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Cyan, background = Navy, surface = Panel,
                onBackground = Color.White, onSurface = Color.White
            )) { DroidLinkHome() }
        }
    }
}

@Composable
private fun DroidLinkHome() {
    Surface(Modifier.fillMaxSize(), color = Navy) {
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF10243A), Navy)))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(Cyan.copy(alpha = 0.14f), RoundedCornerShape(15.dp)).padding(12.dp)) {
                    Icon(Icons.Filled.Devices, contentDescription = null, tint = Cyan)
                }
                Column(Modifier.padding(start = 12.dp)) {
                    Text("DroidLink", fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    Text("ANDROID  ↔  IPHONE", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.background(Color(0xFF26394B), CircleShape).padding(9.dp)) {
                            Icon(Icons.Filled.Devices, contentDescription = null, tint = Cyan)
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("Мои устройства", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                            Text("iPhone пока не подключён", color = Muted, fontSize = 13.sp)
                        }
                        Box(Modifier.background(Color(0xFF493A22), CircleShape).padding(8.dp)) {
                            Text("OFF", color = Color(0xFFFFC56E), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(onClick = { }, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Navy)) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                        Text("  Подключить iPhone", fontWeight = FontWeight.Bold)
                    }
                    Text("Подключение через локальную сеть и QR-код появится в следующем этапе.",
                        color = Muted, fontSize = 12.sp)
                }
            }
            Text("ВОЗМОЖНОСТИ", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            FeatureCard(Icons.Filled.Folder, "Передача файлов", "Фото, видео и документы")
            FeatureCard(Icons.Filled.LocationSearching, "Найти iPhone", "Поиск и звуковой сигнал при доступном соединении")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallFeature(Icons.Filled.Wifi, "Wi-Fi")
                SmallFeature(Icons.Filled.Bluetooth, "Bluetooth LE")
            }
            Spacer(Modifier.weight(1f))
            Text("DroidLink 0.1.0 • Ранний прототип", color = Muted, fontSize = 11.sp)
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
