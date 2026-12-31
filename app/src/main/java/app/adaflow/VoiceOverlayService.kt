package app.adaflow

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.LinearGradient
import android.graphics.Shader
import android.animation.ValueAnimator
import android.graphics.drawable.GradientDrawable
import android.view.animation.LinearInterpolator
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
    private var orb: MicOrbView? = null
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
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(7, 7, 15, 7)
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xF21B2030.toInt(), 0xF20F1422.toInt())
            ).apply {
                cornerRadius = 42f
                setStroke(1, 0x44D7D4FF)
            }
            elevation = 12f
        }
        orb = MicOrbView().apply {
            contentDescription = "شروع یا توقف دیکته صوتی"
            isListening = listening
        }
        status = TextView(this).apply {
            text = "آماده"
            textSize = 11f
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xFFE8E8F2.toInt())
            maxWidth = 116
            maxLines = 2
            setPadding(10, 0, 2, 0)
        }
        root.addView(orb!!, LinearLayout.LayoutParams(56, 56))
        root.addView(status, LinearLayout.LayoutParams(116, -2))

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
        orb?.isListening = true
        status?.text = "در حال شروع…"
        // Snapshot the currently focused field before the microphone starts.
        TextOutput.beginLive(this)
        capture = TinyAsrCapture(
            context = this,
            onStatus = { status?.text = it },
            onPartial = { text ->
                TextOutput.updateLive(this, text)
                status?.text = text.takeLast(120)
            },
            onFinished = { text ->
                listening = false
                orb?.isListening = false
                if (text.isBlank()) {
                    TextOutput.finishLive(this, "")
                    status?.text = "گفتاری تشخیص داده نشد"
                } else {
                    if (!TextOutput.finishLive(this, text)) TextOutput.insert(this, text)
                    status?.text = "متن درج شد"
                }
                capture = null
            },
            onError = { message ->
                listening = false
                orb?.isListening = false
                status?.text = message.take(90)
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                capture = null
            }
        ).also { it.start(FlowPrefs.language(this)) }
    }

    private fun stopListening() {
        listening = false
        orb?.isListening = false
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

    private inner class MicOrbView : View(this@VoiceOverlayService) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var phase = 0f
        private var animator: ValueAnimator? = null
        var isListening: Boolean = false
            set(value) {
                field = value
                animator?.cancel()
                animator = null
                if (value) {
                    animator = ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = 1150
                        repeatCount = ValueAnimator.INFINITE
                        interpolator = LinearInterpolator()
                        addUpdateListener {
                            phase = it.animatedValue as Float
                            invalidate()
                        }
                        start()
                    }
                }
                invalidate()
            }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val base = width.coerceAtMost(height) * .43f
            if (isListening) {
                for (i in 0..2) {
                    val t = (phase + i / 3f) % 1f
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.5f
                    paint.color = 0x665DDAFF
                    canvas.drawCircle(cx, cy, base * (.72f + t * .62f), paint)
                }
            }
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(0f, cy - base, width.toFloat(), cy + base,
                if (isListening) 0xFF25C6D8.toInt() else 0xFF8B7CFF.toInt(),
                if (isListening) 0xFF6558D9.toInt() else 0xFF5145B8.toInt(), Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, base * (if (isListening) 1f + .035f * kotlin.math.sin(phase * Math.PI * 2).toFloat() else 1f), paint)
            paint.shader = null
            paint.color = 0x33FFFFFF
            canvas.drawCircle(cx, cy, base * .78f, paint)
            paint.color = android.graphics.Color.WHITE
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3.2f
            val capsule = RectF(cx - 6f, cy - 17f, cx + 6f, cy + 8f)
            canvas.drawRoundRect(capsule, 7f, 7f, paint)
            val path = Path().apply {
                moveTo(cx - 12f, cy - 1f)
                lineTo(cx - 12f, cy + 3f)
                cubicTo(cx - 12f, cy + 19f, cx + 12f, cy + 19f, cx + 12f, cy + 3f)
                lineTo(cx + 12f, cy - 1f)
                moveTo(cx, cy + 16f)
                lineTo(cx, cy + 22f)
            }
            canvas.drawPath(path, paint)
            if (isListening) {
                paint.style = Paint.Style.FILL
                paint.color = 0xFFBDFBFF.toInt()
                for (i in 0..4) {
                    val h = 5f + kotlin.math.abs(kotlin.math.sin((phase * 6.28 + i * .9))).toFloat() * 12f
                    canvas.drawRoundRect(cx - 22f + i * 11f, cy + base + 8f - h,
                        cx - 18f + i * 11f, cy + base + 8f, 3f, 3f, paint)
                }
            }
        }

        override fun onDetachedFromWindow() {
            animator?.cancel()
            animator = null
            super.onDetachedFromWindow()
        }
    }
}
