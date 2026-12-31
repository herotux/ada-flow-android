package app.adaflow

import android.content.Context
import android.widget.Toast

object TextOutput {
    private enum class Target { NONE, IME, ACCESSIBILITY }
    @Volatile private var target = Target.NONE

    @Synchronized
    fun beginLive(context: Context): Boolean {
        // Lock the output route for the whole dictation session. Mixing IME and
        // Accessibility between partial and final callbacks can duplicate text.
        // Resolve the currently focused field for every new dictation session.
        // Prefer the active window's editable node: an IME connection can briefly
        // remain alive while Android is switching between applications.
        target = when {
            FlowAccessibilityService.beginLive() -> Target.ACCESSIBILITY
            FlowImeService.hasActiveInput() -> Target.IME
            else -> Target.NONE
        }
        return target != Target.NONE
    }

    fun updateLive(context: Context, text: String): Boolean {
        if (text.isBlank()) return false
        return when (target) {
            Target.IME -> FlowImeService.updateComposingText(text)
            Target.ACCESSIBILITY -> FlowAccessibilityService.updateLive(text)
            Target.NONE -> false
        }
    }

    @Synchronized
    fun finishLive(context: Context, text: String): Boolean {
        val route = target
        target = Target.NONE
        return when (route) {
            Target.IME -> if (text.isBlank()) true else FlowImeService.commitComposingText(text)
            Target.ACCESSIBILITY -> FlowAccessibilityService.finishLive(text)
            Target.NONE -> false
        }
    }

    fun insert(context: Context, text: String) {
        if (text.isBlank()) return
        if (FlowImeService.commitToCurrentField(text)) return
        if (FlowAccessibilityService.beginLive() && FlowAccessibilityService.finishLive(text)) return
        Toast.makeText(context, "فیلد متنی قابل دسترسی نیست. کیبورد Ada Flow را فعال کن و دوباره امتحان کن.", Toast.LENGTH_LONG).show()
    }
}
