package app.adaflow

import android.inputmethodservice.InputMethodService
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.content.res.Configuration
import android.view.MotionEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class FlowImeService : InputMethodService() {
    private var status: TextView? = null
    private var micButton: Button? = null
    private var keyboardRoot: LinearLayout? = null
    private var capture: TinyAsrCapture? = null
    private var listening = false
    @Volatile private var inputActive = false
    private var keyboardLanguage = "fa"
    private var shifted = false
    private var numericMode = false
    private val vazirmatnRegular by lazy { resources.getFont(R.font.vazirmatn_regular) }
    private val vazirmatnBold by lazy { resources.getFont(R.font.vazirmatn_bold) }

    override fun onCreateInputView(): View {
        return buildKeyboard()
    }

    private fun buildKeyboard(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.FILL
            setPadding(dp(8), dp(8), dp(8), dp(7))
            setBackgroundColor(Color.rgb(19, 24, 34))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(304))
            minimumHeight = dp(304)
        }
        keyboardRoot = root

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        status = TextView(this).apply {
            text = if (listening) "در حال شنیدن…" else "Ada Flow"
            setTextColor(Color.rgb(218, 221, 235))
            textSize = 12f
            typeface = vazirmatnRegular
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 0, 4, 0)
        }
        top.addView(status, LinearLayout.LayoutParams(0, dp(44), 1f))
        val languageButton = keyButton(if (keyboardLanguage == "fa") "🌐 EN" else "🌐 فا", 11f, false) {
            keyboardLanguage = if (keyboardLanguage == "fa") "en" else "fa"
            shifted = false
            numericMode = false
            rebuildKeyboard()
        }
        top.addView(languageButton, LinearLayout.LayoutParams(dp(64), dp(44)))
        micButton = keyButton(if (listening) "■" else "🎙", 17f, true) {
            if (listening) stopDictation() else startDictation()
            micButton?.text = if (listening) "■" else "🎙"
        }
        top.addView(micButton, LinearLayout.LayoutParams(dp(52), dp(44)))
        root.addView(top)

        val rows = if (numericMode) {
            listOf(
                listOf("1","2","3","4","5","6","7","8","9","0"),
                listOf("@","#","$","%","&","-","+","(",")","/"),
                listOf("=","*","?","'",":",";","!","⌫"),
            )
        } else if (keyboardLanguage == "fa") {
            listOf(
                listOf("ض","ص","ث","ق","ف","غ","ع","ه","خ","ح","ج","چ"),
                listOf("ش","س","ی","ب","ل","ا","ت","ن","م","ک","گ"),
                listOf("ظ","ط","ز","ر","ذ","د","ئ","و","پ","⌫"),
            )
        } else {
            listOf(
                listOf("q","w","e","r","t","y","u","i","o","p"),
                listOf("a","s","d","f","g","h","j","k","l"),
                listOf("⇧","z","x","c","v","b","n","m","⌫"),
            )
        }
        rows.forEachIndexed { index, row ->
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            row.forEach { key ->
                val shown = if (keyboardLanguage == "en" && shifted && key.length == 1) key.uppercase() else key
                val button = keyButton(shown, if (key.length > 1) 14f else 17f, false) {
                    when (key) {
                        "⇧" -> { shifted = !shifted; rebuildKeyboard() }
                        "⌫" -> deleteCharacter()
                        else -> {
                            currentInputConnection?.commitText(if (keyboardLanguage == "en" && shifted) key.uppercase() else key, 1)
                            if (keyboardLanguage == "en" && shifted) { shifted = false; rebuildKeyboard() }
                        }
                    }
                }
                val weight = if (key == "⇧" || key == "⌫") 1.35f else 1f
                line.addView(button, LinearLayout.LayoutParams(0, dp(54), weight).apply {
                    setMargins(dp(2), dp(3), dp(2), dp(3))
                })
            }
            root.addView(line)
        }

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun bottomKey(label: String, weight: Float, action: () -> Unit) {
            val button = keyButton(label, 13f, label == "فاصله") { action() }
            bottom.addView(button, LinearLayout.LayoutParams(0, dp(54), weight).apply { setMargins(dp(2), dp(3), dp(2), dp(2)) })
        }
        bottomKey("،", 0.8f) { currentInputConnection?.commitText(if (keyboardLanguage == "fa") "،" else ",", 1) }
        bottomKey(if (numericMode) "ABC" else "?123", 0.9f) { numericMode = !numericMode; rebuildKeyboard() }
        bottomKey("فاصله", 3.6f) { currentInputConnection?.commitText(" ", 1) }
        bottomKey(".", 0.8f) { currentInputConnection?.commitText(".", 1) }
        bottomKey("↵", 1.0f) { performEnter() }
        root.addView(bottom)
        return root
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun keyButton(label: String, size: Float, primary: Boolean, action: () -> Unit): Button {
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val normal = if (primary) Color.rgb(0, 132, 116)
            else if (dark) Color.rgb(65, 69, 77) else Color.rgb(250, 250, 252)
        val pressed = if (primary) Color.rgb(0, 105, 94)
            else if (dark) Color.rgb(105, 112, 124) else Color.rgb(218, 226, 235)
        val normalText = if (primary || dark) Color.WHITE else Color.rgb(35, 39, 45)
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(pressed)
                setStroke(dp(2), if (dark) Color.rgb(170, 210, 205) else Color.rgb(0, 132, 116))
            })
            addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(pressed)
                setStroke(dp(2), if (dark) Color.WHITE else Color.rgb(0, 110, 100))
            })
            addState(intArrayOf(), GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(normal)
                if (!primary) setStroke(dp(1), if (dark) Color.rgb(83, 88, 98) else Color.rgb(225, 228, 233))
            })
        }
        return Button(this).apply {
            text = label
            textSize = size
            isAllCaps = false
            typeface = vazirmatnBold
            setTextColor(normalText)
            background = states
            backgroundTintList = null
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            stateListAnimator = null
            elevation = dp(if (primary) 2 else 1).toFloat()
            setPadding(dp(2), dp(2), dp(2), dp(2))
            isFocusable = true
            isSoundEffectsEnabled = true
            setOnClickListener {
                performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                action()
            }
        }
    }

    private fun rebuildKeyboard() {
        val view = buildKeyboard()
        setInputView(view)
    }

    private fun deleteCharacter() {
        val connection = currentInputConnection ?: return
        connection.deleteSurroundingTextInCodePoints(1, 0)
    }

    private fun performEnter() {
        val connection = currentInputConnection ?: return
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            connection.performEditorAction(action)
        } else {
            connection.commitText("\n", 1)
        }
    }

    private fun startDictation() {
        if (!ModelManager.isInstalled(this)) {
            status?.text = "ابتدا مدل آفلاین را از صفحه اصلی نصب کن"
            Toast.makeText(this, "مدل TinyASR نصب نشده است.", Toast.LENGTH_LONG).show()
            return
        }
        listening = true
        micButton?.text = "■"
        status?.text = "در حال شروع…"
        capture = TinyAsrCapture(
            context = this,
            onStatus = { status?.text = it },
            onPartial = { text ->
                FlowImeService.updateComposingText(text)
                status?.text = text.takeLast(110)
            },
            onFinished = { text ->
                FlowImeService.commitComposingText(text)
                status?.text = if (text.isBlank()) "گفتاری تشخیص داده نشد" else "متن وارد شد"
                listening = false
                micButton?.text = "🎙"
                capture = null
            },
            onError = { message ->
                status?.text = message
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                listening = false
                micButton?.text = "🎙"
                capture = null
            }
        ).also { it.start(FlowPrefs.language(this)) }
    }

    private fun stopDictation() {
        listening = false
        micButton?.text = "🎙"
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
