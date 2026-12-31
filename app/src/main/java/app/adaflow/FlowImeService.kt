package app.adaflow

import android.inputmethodservice.InputMethodService
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class FlowImeService : InputMethodService() {
    private var status: TextView? = null
    private var capture: TinyAsrCapture? = null
    private var listening = false
    @Volatile private var inputActive = false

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
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val mic = Button(this).apply {
            text = "🎙  شروع دیکته"
            setOnClickListener {
                if (listening) stopDictation() else startDictation()
                text = if (listening) "■  پایان دیکته" else "🎙  شروع دیکته"
            }
        }
        val switch = Button(this).apply {
            text = "تغییر کیبورد"
            setOnClickListener {
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
            }
        }
        actions.addView(mic, LinearLayout.LayoutParams(0, 54, 1f))
        actions.addView(switch, LinearLayout.LayoutParams(0, 54, 1f))
        root.addView(status, LinearLayout.LayoutParams(-1, 38))
        root.addView(actions, LinearLayout.LayoutParams(-1, 54))
        return root
    }

    private fun startDictation() {
        if (!ModelManager.isInstalled(this)) {
            status?.text = "ابتدا مدل آفلاین را از صفحه اصلی نصب کن"
            Toast.makeText(this, "مدل TinyASR نصب نشده است.", Toast.LENGTH_LONG).show()
            return
        }
        listening = true
        capture = TinyAsrCapture(
            context = this,
            onStatus = { status?.text = it },
            onPartial = { text ->
                FlowImeService.updateComposingText(text)
                status?.text = text.takeLast(160)
            },
            onFinished = { text ->
                FlowImeService.commitComposingText(text)
                status?.text = "متن وارد شد"
                listening = false
                capture = null
            },
            onError = { message ->
                status?.text = message
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                listening = false
                capture = null
            }
        ).also { it.start(FlowPrefs.language(this)) }
    }

    private fun stopDictation() {
        listening = false
        capture?.stop()
        status?.text = "در حال نهایی‌سازی…"
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        inputActive = true
        active = this
    }

    override fun onFinishInput() {
        inputActive = false
        capture?.stop()
        listening = false
        super.onFinishInput()
    }

    override fun onDestroy() {
        inputActive = false
        capture?.stop()
        if (active === this) active = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var active: FlowImeService? = null
        fun hasActiveInput(): Boolean = active?.let { it.inputActive && it.currentInputConnection != null } == true

        fun updateComposingText(text: String): Boolean {
            val service = active?.takeIf { it.inputActive } ?: return false
            return service.currentInputConnection?.setComposingText(text, 1) ?: false
        }
        fun commitComposingText(text: String): Boolean {
            val service = active?.takeIf { it.inputActive } ?: return false
            val connection = service.currentInputConnection ?: return false
            return connection.commitText(text, 1)
        }
        fun commitToCurrentField(text: String): Boolean {
            val service = active?.takeIf { it.inputActive } ?: return false
            return service.currentInputConnection?.commitText(text, 1) ?: false
        }
    }
}
