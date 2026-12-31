package app.adaflow

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch

private val Vazirmatn = FontFamily(Font(R.font.vazirmatn_regular, FontWeight.Normal), Font(R.font.vazirmatn_bold, FontWeight.Bold))
private val AppTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = Vazirmatn),
        displayMedium = base.displayMedium.copy(fontFamily = Vazirmatn),
        displaySmall = base.displaySmall.copy(fontFamily = Vazirmatn),
        headlineLarge = base.headlineLarge.copy(fontFamily = Vazirmatn),
        headlineMedium = base.headlineMedium.copy(fontFamily = Vazirmatn),
        headlineSmall = base.headlineSmall.copy(fontFamily = Vazirmatn),
        titleLarge = base.titleLarge.copy(fontFamily = Vazirmatn),
        titleMedium = base.titleMedium.copy(fontFamily = Vazirmatn),
        titleSmall = base.titleSmall.copy(fontFamily = Vazirmatn),
        bodyLarge = base.bodyLarge.copy(fontFamily = Vazirmatn),
        bodyMedium = base.bodyMedium.copy(fontFamily = Vazirmatn),
        bodySmall = base.bodySmall.copy(fontFamily = Vazirmatn),
        labelLarge = base.labelLarge.copy(fontFamily = Vazirmatn),
        labelMedium = base.labelMedium.copy(fontFamily = Vazirmatn),
        labelSmall = base.labelSmall.copy(fontFamily = Vazirmatn)
    )
}

class MainActivity : ComponentActivity() {
    private var startAfterMicPermission = false
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (startAfterMicPermission) {
            startAfterMicPermission = false
            if (granted) startOverlay()
            else android.widget.Toast.makeText(this, "برای دیکته صوتی باید اجازه میکروفون را فعال کنی.", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AdaFlowScreen(
                onMic = { micPermission.launch(Manifest.permission.RECORD_AUDIO) },
                onOverlay = {
                    if (!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                    else startOverlay()
                },
                onStart = { startOverlay() },
                onIme = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                onContact = { startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:thefreetux@gmail.com"))) },
                onAccessibility = {
                    val intent = if (Build.VERSION.SDK_INT >= 30) {
                        Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").putExtra(
                            "android.provider.extra.ACCESSIBILITY_SERVICE_COMPONENT_NAME",
                            android.content.ComponentName(this, FlowAccessibilityService::class.java)
                        )
                    } else Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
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
            startAfterMicPermission = true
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
    onContact: () -> Unit,
    onAccessibility: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var language by remember { mutableStateOf(FlowPrefs.language(context)) }
    var modelReady by remember { mutableStateOf(ModelManager.isInstalled(context)) }
    var installing by remember { mutableStateOf(false) }
    var modelStatus by remember { mutableStateOf(if (modelReady) "آماده و قابل استفاده به‌صورت آفلاین" else "برای شروع، موتور گفتار را نصب کن") }
    var setupExpanded by remember { mutableStateOf(true) }
    val darkMode = isSystemInDarkTheme()
    val ink = if (darkMode) Color(0xFFF1F0F7) else Color(0xFF17171C)
    val muted = if (darkMode) Color(0xFFAAA8B8) else Color(0xFF777780)
    val accent = if (darkMode) Color(0xFFAA9FFF) else Color(0xFF6657E8)
    val canvas = if (darkMode) Color(0xFF111218) else Color(0xFFF7F7FA)
    val surface = if (darkMode) Color(0xFF1C1D26) else Color.White
    val line = if (darkMode) Color(0xFF30313D) else Color(0xFFE9E9EF)
    val scheme = if (darkMode) darkColorScheme(primary=accent,onPrimary=Color.White,background=canvas,surface=surface,onSurface=ink,onBackground=ink)
        else lightColorScheme(primary=accent,onPrimary=Color.White,background=canvas,surface=surface,onSurface=ink,onBackground=ink)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    MaterialTheme(colorScheme=scheme, typography=AppTypography) {
        Surface(Modifier.fillMaxSize(), color = canvas) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_ada_flow),
                        contentDescription = "نشان آدا فلو",
                        modifier = Modifier.size(46.dp)
                    )
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text("ada flow", color = ink, fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
                        Text("VOICE INPUT", color = muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                    }
                    IconButton(onClick = { setupExpanded = !setupExpanded }) {
                        Icon(Icons.Default.Settings, "تنظیمات", tint = muted)
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text("فقط بگو؛ آدا می‌نویسه.", color = ink, fontSize = 25.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text("تبدیل گفتار به متن، مستقیم داخل هر برنامه", color = muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(20.dp))
                    Box(
                        Modifier.size(174.dp).clip(CircleShape)
                            .background(Brush.radialGradient(listOf(Color(0xFFE9E5FF), Color(0xFFF1EFFF), canvas))),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier.size(118.dp).clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(0xFF8D82F7), Color(0xFF5C4DD5)))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Mic, null, tint = Color.White, modifier = Modifier.size(48.dp))
                        }
                    }
                    Spacer(Modifier.height(13.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(if (modelReady) Color(0xFF32A879) else Color(0xFFE0A13A)))
                        Spacer(Modifier.width(7.dp))
                        Text(if (modelReady) "آماده برای دیکته" else "موتور گفتار نصب نشده", color = muted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(17.dp))
                    Button(
                        onClick = onStart,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(18.dp),
                        enabled = modelReady,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, disabledContainerColor = Color(0xFFB9B4E8))
                    ) {
                        Icon(Icons.Default.Mic, null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(9.dp))
                        Text("فعال‌سازی دکمه شناور", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text("در هر فیلد متنی، حباب را لمس کن و شروع به صحبت کن.", color = muted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, line)
                ) {
                    Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("زبان گفتار", color = ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("تشخیص خودکار یا انتخاب دستی", color = muted, fontSize = 11.sp)
                            }
                            Text("FA / EN", color = accent, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(canvas).padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("auto" to "خودکار", "fa" to "فارسی", "en" to "English").forEach { (code, title) ->
                                val selected = language == code
                                Surface(
                                    onClick = { language = code; FlowPrefs.setLanguage(context, code) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) Color.White else Color.Transparent,
                                    shadowElevation = if (selected) 1.dp else 0.dp
                                ) {
                                    Text(title, modifier = Modifier.padding(vertical = 10.dp), textAlign = TextAlign.Center,
                                        color = if (selected) accent else muted, fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                                }
                            }
                        }
                    }
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, line)
                ) {
                    Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("موتور آفلاین", color = ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(modelStatus, color = muted, fontSize = 11.sp)
                            }
                            Box(Modifier.clip(RoundedCornerShape(30.dp)).background(if (modelReady) Color(0xFFE8F7F0) else Color(0xFFFFF3DE)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(if (modelReady) "نصب‌شده" else "نیاز به نصب", color = if (modelReady) Color(0xFF23845F) else Color(0xFF9C6818), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (installing) LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent)
                        else OutlinedButton(
                            onClick = {
                                scope.launch {
                                    installing = true
                                    modelStatus = "در حال دریافت و نصب مدل…"
                                    try {
                                        ModelManager.install(context) { message -> mainHandler.post { modelStatus = message } }
                                        modelReady = true
                                        modelStatus = "مدل فارسی و انگلیسی نصب شد؛ از این به بعد آفلاین است."
                                    } catch (e: Exception) {
                                        modelStatus = "نصب ناموفق: " + (e.message ?: "خطای نامشخص")
                                    } finally { installing = false }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(13.dp)
                        ) { Text(if (modelReady) "نصب مجدد مدل" else "دریافت و نصب مدل آفلاین · حدود ۳۷ مگابایت") }
                    }
                }

                if (setupExpanded) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("راه‌اندازی اولیه", color = ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text("یک‌بار برای همیشه", color = muted, fontSize = 10.sp)
                    }
                    SetupAction("دسترسی میکروفون", "اجازه ضبط صدای گفتار", Icons.Default.Mic, onMic, ink, muted, accent, line, surface)
                    SetupAction("نمایش روی برنامه‌های دیگر", "برای نمایش حباب شناور", Icons.Default.Layers, onOverlay, ink, muted, accent, line, surface)
                    SetupAction("دسترسی درج متن", "برای نوشتن زنده در فیلد برنامه‌ها", Icons.Default.Settings, onAccessibility, ink, muted, accent, line, surface)
                    SetupAction("کیبورد Ada Flow", "روش جایگزین برای درج مستقیم متن", Icons.Default.Keyboard, onIme, ink, muted, accent, line, surface)
                }

                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = line)
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "این اپلیکیشن توسط گروه برنامه‌نویسی نویرا طراحی و توسعه داده شده است.",
                        color = muted, fontSize = 11.sp, textAlign = TextAlign.Center
                    )
                    Text(
                        "حمید صیدی",
                        color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onContact, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)) {
                        Text("تماس با من · thefreetux@gmail.com", color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "کاملاً روی گوشی · بدون ارسال صدا به اینترنت",
                        color = muted, fontSize = 10.sp, textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun SetupAction(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, ink: Color, muted: Color, accent: Color, line: Color, surface: Color) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = surface),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, line)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(if (isSystemInDarkTheme()) Color(0xFF302C4B) else Color(0xFFF0EEFF)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(subtitle, color = muted, fontSize = 10.sp)
            }
            Text("›", color = muted, fontSize = 25.sp)
        }
    }
}
