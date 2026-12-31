package app.adaflow

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class FlowAccessibilityService : AccessibilityService() {
    private var sessionNode: AccessibilityNodeInfo? = null
    private var originalText = ""
    private var insertStart = 0
    private var insertEnd = 0

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) { }
    override fun onInterrupt() { clearSession() }
    override fun onDestroy() {
        clearSession()
        if (instance === this) instance = null
        super.onDestroy()
    }

    @Synchronized
    fun beginLive(): Boolean {
        clearSession()
        val target = findFocusedEditableNode() ?: return false
        captureTarget(target)
        return sessionNode != null
    }

    /**
     * Resolve the focused editor again for every partial result. Android can keep
     * the old AccessibilityNodeInfo alive after an app/window switch; writing to
     * that cached node sends text to the previous app. Rebinding here makes the
     * active editor, not the editor from the start of recording, authoritative.
     */
    @Synchronized
    fun updateLive(text: String): Boolean {
        if (text.isEmpty()) return false

        val focused = findFocusedEditableNode() ?: return false
        val previous = sessionNode
        if (previous == null || previous != focused) {
            captureTarget(focused)
        } else {
            focused.recycle()
        }

        val node = sessionNode ?: return false
        if (!node.isEditable || !node.isFocused) return false

        val updated = originalText.substring(0, insertStart) +
            text + originalText.substring(insertEnd)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated)
        }
        if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return false

        val cursor = insertStart + text.length
        node.performAction(
            AccessibilityNodeInfo.ACTION_SET_SELECTION,
            Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
            }
        )
        return true
    }

    @Synchronized
    fun finishLive(text: String): Boolean {
        val ok = if (text.isEmpty()) true else updateLive(text)
        clearSession()
        return ok
    }

    private fun findFocusedEditableNode(): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return null
        if (!target.isEditable || !target.isFocused) {
            target.recycle()
            return null
        }
        return target
    }

    private fun captureTarget(target: AccessibilityNodeInfo) {
        sessionNode?.recycle()
        // Accessibility providers may expose the placeholder/hint as node.text.
        // Never treat that presentation text as user-entered content.
        val nodeText = target.text?.toString().orEmpty()
        val hintText = target.hintText?.toString().orEmpty()
        val showingHint = android.os.Build.VERSION.SDK_INT >= 26 && target.isShowingHintText
        val value = if (showingHint || (hintText.isNotEmpty() && nodeText == hintText)) "" else nodeText
        val start = if (value.isEmpty()) 0 else target.textSelectionStart.takeIf { it >= 0 } ?: value.length
        val end = if (value.isEmpty()) 0 else target.textSelectionEnd.takeIf { it >= 0 } ?: start

        sessionNode = AccessibilityNodeInfo.obtain(target)
        originalText = value
        insertStart = start.coerceIn(0, value.length)
        insertEnd = end.coerceIn(insertStart, value.length)
        target.recycle()
    }

    @Synchronized
    private fun clearSession() {
        sessionNode?.recycle()
        sessionNode = null
        originalText = ""
        insertStart = 0
        insertEnd = 0
    }

    companion object {
        @Volatile private var instance: FlowAccessibilityService? = null
        fun beginLive(): Boolean = instance?.beginLive() ?: false
        fun updateLive(text: String): Boolean = instance?.updateLive(text) ?: false
        fun finishLive(text: String): Boolean = instance?.finishLive(text) ?: false
        fun pasteToFocusedField(context: Context, text: String): Boolean = false
    }
}
