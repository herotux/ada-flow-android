package app.adaflow

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.AdaVoiceBridge

/**
 * Mic strip embedded directly above HeliBoard's keyboard.
 * TinyASR partials and final text are sent through the active InputConnection.
 */
class AdaVoiceBar(private val ime: LatinIME) {
    private var capture: TinyAsrCapture? = null
    private var button: Button? = null
    private var status: TextView? = null

    fun wrap(keyboard: View): View {
        val root = LinearLayout(ime).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(19, 25, 35))
        }
        val strip = LinearLayout(ime).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(3), dp(8), dp(3))
        }
        status = TextView(ime).apply {
            text = "آمادهٔ دیکتهٔ فارسی و English"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            maxLines = 1
        }
        button = Button(ime).apply {
            text = "🎙 دیکته"
            isAllCaps = false
            textSize = 12f
            setOnClickListener { if (capture == null) start() else stopCapture() }
        }
        strip.addView(status, LinearLayout.LayoutParams(0, dp(42), 1f))
        strip.addView(button, LinearLayout.LayoutParams(dp(112), dp(42)))
        root.addView(strip, LinearLayout.LayoutParams(-1, dp(48)))
        root.addView(keyboard, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    private fun start() {
        if (!ModelManager.isInstalled(ime)) {
            status?.text = "ابتدا مدل آفلاین را در برنامه نصب کن"
            Toast.makeText(ime, "ابتدا مدل TinyASR را از صفحهٔ اصلی نصب کن.", Toast.LENGTH_LONG).show()
            return
        }
        if (ime.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status?.text = "مجوز میکروفون لازم است"
            Toast.makeText(ime, "مجوز میکروفون را در برنامهٔ Ada Flow فعال کن.", Toast.LENGTH_LONG).show()
            return
        }
        if (ime.currentInputConnection == null) {
            status?.text = "فیلد متنی فعال نیست"
            return
        }
        AdaVoiceBridge.finishComposingText(ime)
        button?.text = "■ توقف"
        status?.text = "در حال آماده‌سازی…"
        capture = TinyAsrCapture(
            context = ime,
            onStatus = { status?.text = it },
            onPartial = { partial ->
                AdaVoiceBridge.setComposingText(ime, partial)
                status?.text = partial.takeLast(72)
            },
            onFinished = { finalText ->
                if (ime.currentInputConnection != null) {
                    AdaVoiceBridge.commitText(ime, finalText)
                    status?.text = "متن وارد شد"
                } else {
                    status?.text = "فیلد متنی بسته شد"
                }
                capture = null
                button?.text = "🎙 دیکته"
            },
            onError = { message ->
                status?.text = message.take(80)
                Toast.makeText(ime, message, Toast.LENGTH_LONG).show()
                capture = null
                button?.text = "🎙 دیکته"
            }
        ).also { it.start(FlowPrefs.language(ime)) }
    }

    private fun stopCapture() {
        button?.text = "در حال پایان…"
        status?.text = "در حال نهایی‌سازی متن…"
        capture?.stop()
    }

    fun stopAndRelease() {
        capture?.stop()
        capture = null
        button?.text = "🎙 دیکته"
    }

    fun stop() = stopAndRelease()

    private fun dp(value: Int): Int = (value * ime.resources.displayMetrics.density).toInt()
}
