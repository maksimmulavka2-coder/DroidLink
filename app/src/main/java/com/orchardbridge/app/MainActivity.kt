package com.orchardbridge.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Bg = Color(0xFF080E18)
private val Panel = Color(0xFF121E2D)
private val Accent = Color(0xFF65D9E8)
private val Muted = Color(0xFF9AAEC3)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Accent,
                background = Bg,
                surface = Panel,
                onBackground = Color.White,
                onSurface = Color.White
            )) {
                Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
                    OrchardHome()
                }
            }
        }
    }
}

@Composable
private fun OrchardHome() {
    val context = LocalContext.current
    fun open(url: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Bg).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text("ORCHARD BRIDGE", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text("Linux для iPhone 7", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Версия 1.6.0 • подготовка D10 / A10", color = Muted, fontSize = 13.sp)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)
        ) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Целевое устройство", color = Accent, fontWeight = FontWeight.SemiBold)
                Text("iPhone 7 Global • iPhone9,1 • D10 • Apple A10 / T8010", color = Color.White, fontSize = 14.sp)
                Text("Для этой модели Orchard Linux публикует поддержку ядра, графики, сенсора, Wi-Fi и других компонентов. Сотовая связь пока не поддерживается.", color = Muted, fontSize = 12.sp)
                OutlinedButton(onClick = {
                    open("https://orchardlinux.org/devices/iphone-7-qualcomm/")
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("Открыть страницу поддержки D10")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)
        ) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Сборка настоящего Linux-ядра", color = Accent, fontWeight = FontWeight.SemiBold)
                Text("GitHub Actions собирает ядро Orchard для платформы Apple 16K, DTB именно для D10 и модули ядра. Исходники берутся из официального OrchardLinux/linux по зафиксированной версии проекта.", color = Color.White, fontSize = 13.sp)
                Text("Результат сборки: Image.gz, d10.dtb, каталог модулей, конфигурация и версия ядра.", color = Muted, fontSize = 12.sp)
                Button(onClick = {
                    open("https://github.com/maksimmulavka2-coder/DroidLink/actions/workflows/d10-kernel.yml")
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("Открыть сборку ядра D10")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)
        ) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Твой Debian 13", color = Accent, fontWeight = FontWeight.SemiBold)
                Text("Оставь ISO Debian 13. Он может пригодиться как основа пользовательской системы. Перекачивать его не требуется.", color = Color.White, fontSize = 13.sp)
                Text("Ядро и DTB — отдельные компоненты. Одна только их сборка ещё не устанавливает и не запускает Linux на iPhone.", color = Muted, fontSize = 12.sp)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2A3B))
        ) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Следующий реальный результат", color = Accent, fontWeight = FontWeight.Bold)
                Text("Получить собранные Image.gz + d10.dtb + модули. Это Linux-компоненты для D10, а не прошивка и не установщик. Приложение не изменяет разделы и загрузчик iPhone.", color = Muted, fontSize = 12.sp)
            }
        }
    }
}
