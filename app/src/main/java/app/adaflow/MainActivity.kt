package app.adaflow

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AdaFlowScreen(
            onMic = { micPermission.launch(Manifest.permission.RECORD_AUDIO) },
            onOverlay = { if (!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) },
            onStart = { startOverlay() },
            onIme = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
            onAccessibility = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        ) }
    }
    private fun startOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val intent = Intent(this, VoiceOverlayService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }
}

@Composable
private fun AdaFlowScreen(
    onMic: () -> Unit,
    onOverlay: () -> Unit,
    onStart: () -> Unit,
    onIme: () -> Unit,
    onAccessibility: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var language by remember { mutableStateOf(FlowPrefs.language(context)) }
    val bg = Color(0xFF0D1117)
    val panel = Color(0xFF171E28)
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF8B7CFF), background = bg, surface = panel)) {
        Surface(Modifier.fillMaxSize(), color = bg) {
            Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ADA FLOW", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                        Text("Voice to text · Offline-first", color = Color(0xFF9BA8BA), fontSize = 13.sp)
                    }
                    Icon(Icons.Default.Settings, null, tint = Color(0xFF9BA8BA))
                }
                Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("زبان تشخیص گفتار", color = Color.White, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("auto" to "خودکار", "fa-IR" to "فارسی", "en-US" to "English").forEach { (code, title) ->
                                FilterChip(selected = language == code, onClick = { language = code; FlowPrefs.setLanguage(context, code) }, label = { Text(title) })
                            }
                        }
                        Text("برای تشخیص آفلاین، سرویس گفتار دستگاه باید بسته زبانی مربوط را به‌صورت آفلاین نصب داشته باشد.", color = Color(0xFF9BA8BA), fontSize = 12.sp)
                    }
                }
                Text("راه‌اندازی", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                SetupAction("مجوز میکروفون", "برای شنیدن صدای شما", Icons.Default.Mic, onMic)
                SetupAction("فعال‌سازی دکمه شناور", "دسترسی نمایش روی برنامه‌های دیگر", Icons.Default.Layers, onOverlay)
                SetupAction("فعال‌سازی کیبورد Ada Flow", "برای درج مستقیم متن با InputConnection", Icons.Default.Keyboard, onIme)
                SetupAction("دسترسی درج متن در برنامه‌ها", "برای چسباندن متن در فیلد فعال هنگام استفاده از کیبورد دیگر", Icons.Default.Settings, onAccessibility)
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Default.Mic, null)
                    Spacer(Modifier.width(8.dp))
                    Text("فعال‌سازی حباب شناور")
                }
                Text("حریم خصوصی: این نسخه از تشخیص‌گر آفلاین خود اندروید استفاده می‌کند و مجوز اینترنت ندارد. در صورت نبود مدل آفلاین فارسی یا انگلیسی روی دستگاه، تشخیص همان زبان در دسترس نخواهد بود.", color = Color(0xFF8391A4), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SetupAction(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = Color(0xFF171E28)), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Color(0xFF9B8CFF), modifier = Modifier.size(25.dp))
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = Color(0xFF9BA8BA), fontSize = 11.sp)
            }
        }
    }
}
