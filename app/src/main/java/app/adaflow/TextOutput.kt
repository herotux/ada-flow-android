package app.adaflow

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast

object TextOutput {
    fun updateLive(context: Context, text: String): Boolean = FlowImeService.updateComposingText(text)

    fun finishLive(context: Context, text: String): Boolean = FlowImeService.commitComposingText(text)

    fun insert(context: Context, text: String) {
        if (text.isBlank()) return
        if (FlowImeService.commitToCurrentField(text)) return
        if (FlowAccessibilityService.pasteToFocusedField(context, text)) return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Ada Flow", text))
        Toast.makeText(context, "متن کپی شد؛ فیلد مقصد را انتخاب و Paste کنید.", Toast.LENGTH_LONG).show()
    }
}
