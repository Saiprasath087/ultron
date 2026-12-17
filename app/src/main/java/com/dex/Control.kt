package com.dex

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo as Node

class Control : AccessibilityService() {
    companion object { var instance: Control? = null }
    override fun onServiceConnected() { instance = this }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun act(cmd: String): Boolean = when {
        cmd == "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
        cmd == "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
        cmd == "notifications" -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        cmd == "scroll down" -> find { it.isScrollable }?.performAction(Node.ACTION_SCROLL_FORWARD) == true
        cmd == "scroll up" -> find { it.isScrollable }?.performAction(Node.ACTION_SCROLL_BACKWARD) == true
        cmd.startsWith("tap ") -> tap(cmd.removePrefix("tap ").trim())
        cmd.startsWith("type ") -> type(cmd.removePrefix("type "))
        else -> false
    }

    private fun label(n: Node) = "${n.text ?: ""} ${n.contentDescription ?: ""}".lowercase()

    private fun tap(word: String): Boolean {
        // Safety: never press buttons that send, pay or delete.
        val risky = Regex("send|pay|delete|buy|confirm|transfer|remove")
        if (word.isEmpty() || risky.containsMatchIn(word)) return false
        var n = find { label(it).contains(word) }
        while (n != null && !n.isClickable) n = n.parent
        if (n == null || risky.containsMatchIn(label(n))) return false
        return n.performAction(Node.ACTION_CLICK)
    }

    private fun type(text: String): Boolean {
        val box = find { it.isEditable && it.isFocused } ?: find { it.isEditable } ?: return false
        val args = Bundle()
        args.putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return box.performAction(Node.ACTION_SET_TEXT, args)
    }

    private fun find(match: (Node) -> Boolean): Node? {
        fun walk(n: Node?): Node? {
            if (n == null) return null
            if (match(n)) return n
            for (i in 0 until n.childCount) walk(n.getChild(i))?.let { return it }
            return null
        }
        return walk(rootInActiveWindow)
    }
}
