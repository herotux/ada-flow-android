package app.adaflow

import android.content.Context
import android.widget.Toast

object TextOutput {
    fun beginLive(context: Context): Boolean =
        FlowAccessibilityService.beginLive()

    fun updateLive(context: Context, text: String): Boolean =
        FlowImeService.updateComposingText(text) || FlowAccessibilityService.updateLive(text)

    fun finishLive(context: Context, text: String): Boolean =
        FlowImeService.commitComposingText(text) || FlowAccessibilityService.finishLive(text)

    fun insert(context: Context, text: String) {
        if (text.isBlank()) return
        if (FlowImeService.commitToCurrentField(text)) return
        if (FlowAccessibilityService.beginLive() && FlowAccessibilityService.finishLive(text)) return
        Toast.makeText(context, "فیلد متنی قابل دسترسی نیست. کیبورد Ada Flow را فعال کن و دوباره امتحان کن.", Toast.LENGTH_LONG).show()
    }
}
