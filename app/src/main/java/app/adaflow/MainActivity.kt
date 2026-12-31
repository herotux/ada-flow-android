package app.adaflow

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AdaFlowScreen(
                onMic = { micPermission.launch(Manifest.permission.RECORD_AUDIO) },
                onOverlay = {
                    if (!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                },
                onStart = { startOverlay() },
                onIme = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                onAccessibility = {
                    val intent = if (Build.VERSION.SDK_INT >= 30) {
                        Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").putExtra(
                            "android.provider.extra.ACCESSIBILITY_SERVICE_COMPONENT_NAME",
                            android.content.ComponentName(this, FlowAccessibilityService::class.java)
                        )
                    } else {
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    }
                    try { startActivity(intent) }
                    catch (_: Exception) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                }
            )
        }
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
        if (!ModelManager.isInstalled(this)) {
            android.widget.Toast.makeText(this, "ابتدا مدل آفلاین TinyASR را نصب کن.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        ContextCompat.startForegroundService(this, Intent(this, VoiceOverlayService::class.java))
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
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var language by remember { mutableStateOf(FlowPrefs.language(context)) }
    var modelReady by remember { mutableStateOf(ModelManager.isInstalled(context)) }
    var installing by remember { mutableStateOf(false) }
    var modelStatus by remember { mutableStateOf(if (modelReady) "مدل آفلاین آماده است" else "مدل هنوز نصب نشده است") }
    val bg = Color(0xFF0D1117)
    val panel = Color(0xFF171E28)

    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF8B7CFF), background = bg, surface = panel)) {
        Surface(Modifier.fillMaxSize(), color = bg) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ADA FLOW", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                        Text("Offline Persian + English voice typing", color = Color(0xFF9BA8BA), fontSize = 13.sp)
                    }
                    Icon(Icons.Default.Settings, null, tint = Color(0xFF9BA8BA))
                }
                Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Text("زبان گفتار", color = Color.White, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            listOf("auto" to "خودکار", "fa" to "فارسی", "en" to "English").forEach { (code, title) ->
                                FilterChip(selected = language == code, onClick = { language = code; FlowPrefs.setLanguage(context, code) }, label = { Text(title) })
                            }
                        }
                        Text("در حالت خودکار، TinyLID زبان غالب هر نوبت گفتار را بین فارسی و انگلیسی تشخیص می‌دهد.", color = Color(0xFF9BA8BA), fontSize = 11.sp)
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("موتور تشخیص آفلاین TinyASR", color = Color.White, fontWeight = FontWeight.Bold)
                                Text(modelStatus, color = if (modelReady) Color(0xFF71D9A2) else Color(0xFFB4BDCA), fontSize = 12.sp)
                            }
                            if (modelReady) Text("آماده", color = Color(0xFF71D9A2), fontSize = 12.sp)
                        }
                        if (installing) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        } else {
                            Button(
                                onClick = {
                                    if (!installing) scope.launch {
                                        installing = true
                                        modelStatus = "شروع دریافت مدل‌ها…"
                                        try {
                                            ModelManager.install(context) { message ->
                                                mainHandler.post { modelStatus = message }
                                            }
                                            modelReady = true
                                            modelStatus = "مدل فارسی و انگلیسی نصب شد؛ از این به بعد آفلاین است."
                                        } catch (e: Exception) {
                                            modelStatus = "نصب ناموفق: ${e.message ?: "خطای نامشخص"}"
                                        } finally {
                                            installing = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(13.dp),
                                enabled = !installing
                            ) { Text(if (modelReady) "بررسی و نصب مجدد مدل" else "دریافت و نصب مدل آفلاین (حدود 37 مگابایت)") }
                        }
                        Text("مدل، تشخیص زبان و VAD فقط یک‌بار دریافت می‌شوند. بعد از نصب، تشخیص گفتار بدون اینترنت انجام می‌شود و هیچ صدایی آپلود نمی‌شود.", color = Color(0xFF9BA8BA), fontSize = 11.sp)
                    }
                }
                Text("راه‌اندازی", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                SetupAction("مجوز میکروفون", "برای دریافت صدای گفتار", Icons.Default.Mic, onMic)
                SetupAction("فعال‌سازی دکمه شناور", "نمایش روی برنامه‌های دیگر", Icons.Default.Layers, onOverlay)
                SetupAction("فعال‌سازی کیبورد Ada Flow", "برای درج مستقیم متن با کیبورد اختصاصی", Icons.Default.Keyboard, onIme)
                SetupAction("دسترسی درج متن در برنامه‌ها", "برای چسباندن متن در فیلد فعال هنگام استفاده از کیبورد دیگر", Icons.Default.Settings, onAccessibility)
                Button(
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    enabled = modelReady
                ) {
                    Icon(Icons.Default.Mic, null)
                    Spacer(Modifier.width(8.dp))
                    Text("فعال‌سازی حباب شناور")
                }
                Text("پردازش صدا روی گوشی انجام می‌شود. مجوز اینترنت فقط برای دریافت اولیه مدل است؛ موتور تشخیص پس از نصب کاملاً محلی کار می‌کند.", color = Color(0xFF8391A4), fontSize = 11.sp)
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
