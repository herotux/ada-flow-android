package app.adaflow

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.widget.Toast

class FlowImeService : InputMethodService() {
    private var recognizer: SpeechRecognizer? = null
    private var status: TextView? = null

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
            setBackgroundColor(Color.rgb(20, 26, 36))
        }
        status = TextView(this).apply {
            text = "Ada Flow · فارسی + English"
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
        }
        val mic = Button(this).apply {
            text = "🎙  دیکته صوتی"
            setOnClickListener { startDictation() }
        }
        root.addView(status, LinearLayout.LayoutParams(-1, 38))
        root.addView(mic, LinearLayout.LayoutParams(-1, 54))
        return root
    }

    private fun startDictation() {
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            status?.text = "تشخیص‌گر آفلاین روی دستگاه در دسترس نیست"
            Toast.makeText(this, "بسته گفتار آفلاین دستگاه را نصب کنید.", Toast.LENGTH_LONG).show()
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { status?.text = "در حال شنیدن…" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { status?.text = "در حال تبدیل صدا به متن…" }
            override fun onError(error: Int) { status?.text = "خطای تشخیص گفتار: $error" }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) currentInputConnection?.commitText(text + " ", 1)
                status?.text = if (text.isBlank()) "متنی تشخیص داده نشد" else "متن وارد شد"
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
            applyLanguage(this)
        }
        recognizer?.startListening(intent)
    }

    private fun applyLanguage(intent: Intent) {
        when (FlowPrefs.language(this)) {
            "fa-IR" -> intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            "en-US" -> intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            else -> if (android.os.Build.VERSION.SDK_INT >= 34) intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED, true)
        }
    }

    override fun onFinishInput() { recognizer?.cancel(); super.onFinishInput() }
    override fun onDestroy() { recognizer?.destroy(); recognizer = null; super.onDestroy() }

    companion object {
        @Volatile private var active: FlowImeService? = null
        fun commitToCurrentField(text: String): Boolean = active?.currentInputConnection?.commitText(text, 1) ?: false
    }

    override fun onStartInput(attribute: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        active = this
    }
}
