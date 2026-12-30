package app.adaflow

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class VoiceOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var bubble: View? = null
    private var status: TextView? = null
    private var recognizer: SpeechRecognizer? = null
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
        val notification = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId) else Notification.Builder(this)
        startForeground(41, notification.setContentTitle("Ada Flow فعال است")
            .setContentText("برای دیکته صوتی، حباب شناور را لمس کنید.")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).build())
    }

    private fun showBubble() {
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
            maxWidth = 190
        }
        root.addView(mic, LinearLayout.LayoutParams(58, 48))
        root.addView(status, LinearLayout.LayoutParams(150, -2))
        root.setOnClickListener { if (listening) stopListening() else startListening() }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 18; y = 260 }
        bubble = root
        windowManager.addView(root, params)
    }

    private fun startListening() {
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            status?.text = "مدل آفلاین دستگاه موجود نیست"
            Toast.makeText(this, "تشخیص‌گر آفلاین سیستم در دسترس نیست. بسته زبان را نصب کنید.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { listening = true; status?.text = "در حال شنیدن…" }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { status?.text = "در حال پردازش…" }
                override fun onError(error: Int) { listening = false; status?.text = "دوباره لمس کن"; recognizer?.destroy(); recognizer = null }
                override fun onResults(results: Bundle?) {
                    listening = false
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) TextOutput.insert(this@VoiceOverlayService, text)
                    status?.text = if (text.isBlank()) "متنی پیدا نشد" else "متن درج شد"
                    recognizer?.destroy(); recognizer = null
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    status?.text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: "در حال شنیدن…"
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                when (FlowPrefs.language(this@VoiceOverlayService)) {
                    "fa-IR" -> putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                    "en-US" -> putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                    else -> if (Build.VERSION.SDK_INT >= 34) putExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED, true)
                }
            }
            status?.text = "در حال آماده‌سازی…"
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            listening = false
            status?.text = "خطا در شروع ضبط"
            Toast.makeText(this, e.localizedMessage ?: "خطای میکروفون", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopListening() {
        listening = false
        recognizer?.stopListening()
        status?.text = "در حال پایان…"
    }

    override fun onDestroy() {
        recognizer?.cancel(); recognizer?.destroy(); recognizer = null
        if (bubble != null) windowManager.removeView(bubble)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
