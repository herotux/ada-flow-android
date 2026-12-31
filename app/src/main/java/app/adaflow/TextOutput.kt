package app.adaflow

import android.content.Context
import android.widget.Toast

object TextOutput {
    private enum class Target { NONE, IME, ACCESSIBILITY }
    @Volatile private var target = Target.NONE

    @Synchronized
    fun beginLive(context: Context): Boolean {
        target = when {
            FlowAccessibilityService.beginLive() -> Target.ACCESSIBILITY
            FlowImeService.hasActiveInput() -> Target.IME
            else -> Target.NONE
        }
        return target != Target.NONE
    }

    @Synchronized
    fun updateLive(context: Context, text: String): Boolean {
        if (text.isBlank()) return false
        when (target) {
            Target.IME -> {
                if (FlowImeService.updateComposingText(text)) return true
                // The user may have switched applications while recording.
                // An IME connection belongs to the old editor; rebind through
                // Accessibility to the newly focused editable field instead.
                if (FlowAccessibilityService.beginLive()) {
                    target = Target.ACCESSIBILITY
                    return FlowAccessibilityService.updateLive(text)
                }
                return false
            }
            Target.ACCESSIBILITY -> {
                if (FlowAccessibilityService.updateLive(text)) return true
                // During an app/window transition there can be a brief interval
                // with no focused node. Retry binding on the next partial.
                if (FlowAccessibilityService.beginLive()) {
                    target = Target.ACCESSIBILITY
                    return FlowAccessibilityService.updateLive(text)
                }
                return false
            }
            Target.NONE -> {
                if (FlowAccessibilityService.beginLive()) {
                    target = Target.ACCESSIBILITY
                    return FlowAccessibilityService.updateLive(text)
                }
                if (FlowImeService.hasActiveInput()) {
                    target = Target.IME
                    return FlowImeService.updateComposingText(text)
                }
                return false
            }
        }
    }

    @Synchronized
    fun finishLive(context: Context, text: String): Boolean {
        val route = target
        target = Target.NONE
        return when (route) {
            Target.IME -> {
                if (text.isBlank()) true
                else if (FlowImeService.commitComposingText(text)) true
                else if (FlowAccessibilityService.beginLive()) FlowAccessibilityService.finishLive(text)
                else false
            }
            Target.ACCESSIBILITY -> FlowAccessibilityService.finishLive(text)
            Target.NONE -> {
                if (text.isBlank()) true
                else if (FlowAccessibilityService.beginLive()) FlowAccessibilityService.finishLive(text)
                else if (FlowImeService.hasActiveInput()) FlowImeService.commitToCurrentField(text)
                else false
            }
        }
    }

    fun insert(context: Context, text: String) {
        if (text.isBlank()) return
        if (FlowImeService.commitToCurrentField(text)) return
        if (FlowAccessibilityService.beginLive() && FlowAccessibilityService.finishLive(text)) return
        Toast.makeText(context, "فیلد متنی قابل دسترسی نیست. کیبورد Ada Flow را فعال کن و دوباره امتحان کن.", Toast.LENGTH_LONG).show()
    }
}
