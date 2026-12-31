package app.adaflow

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class VoiceOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var bubble: LinearLayout? = null
    private var status: TextView? = null
    private var capture: TinyAsrCapture? = null
    private var listening = false

    override fun onCreate() {
        super.onCreate()
        createNotification()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showBubble()
    }

    private fun createNotification() {
        val channelId = "ada_flow_voice"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "Ada Flow voice typing", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(this, channelId) else android.app.Notification.Builder(this)
        startForeground(41, builder.setContentTitle("Ada Flow فعال است")
            .setContentText("برای دیکته صوتی، حباب شناور را لمس کنید.")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).build())
    }

    private fun showBubble() {
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 18; y = 260 }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(12, 10, 12, 10)
            setBackgroundColor(0xEE202938.toInt())
        }
        val mic = TextView(this).apply {
            text = "🎙"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(-1)
        }
        status = TextView(this).apply {
            text = "Ada Flow"
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(-1)
            maxWidth = 210
        }
        root.addView(mic, LinearLayout.LayoutParams(58, 48))
        root.addView(status, LinearLayout.LayoutParams(170, -2))

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        root.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > 5 || abs(dy) > 5) moved = true
                    if (moved) {
                        params.x = (startX - dx).coerceAtLeast(0)
                        params.y = (startY + dy).coerceAtLeast(0)
                        try { windowManager.updateViewLayout(view, params) } catch (_: Exception) { }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        if (listening) stopListening() else startListening()
                    }
                    true
                }
                else -> true
            }
        }
        bubble = root
        windowManager.addView(root, params)
    }

    private fun startListening() {
        if (!ModelManager.isInstalled(this)) {
            status?.text = "ابتدا مدل را نصب کن"
            Toast.makeText(this, "مدل آفلاین TinyASR هنوز نصب نشده است.", Toast.LENGTH_LONG).show()
            return
        }
        listening = true
        status?.text = "در حال شروع…"
        capture = TinyAsrCapture(
            context = this,
            onStatus = { status?.text = it },
            onPartial = { text ->
                TextOutput.updateLive(this, text)
                status?.text = text.takeLast(120)
            },
            onFinished = { text ->
                listening = false
                if (!TextOutput.finishLive(this, text)) TextOutput.insert(this, text)
                status?.text = "متن درج شد"
                capture = null
            },
            onError = { message ->
                listening = false
                status?.text = message.take(90)
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                capture = null
            }
        ).also { it.start(FlowPrefs.language(this)) }
    }

    private fun stopListening() {
        listening = false
        capture?.stop()
        status?.text = "در حال نهایی‌سازی…"
    }

    override fun onDestroy() {
        capture?.stop()
        capture = null
        if (bubble != null) windowManager.removeView(bubble)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
