package com.example.btmusicremote

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class BtEnableAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: BtEnableAccessibilityService? = null
        private val ALLOW_WORDS = listOf("allow", "turn on", "ok", "yes")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance == this) instance = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun tryTapAllow(): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = findAllowButton(root)
        if (node != null) {
            if (node.isClickable) {
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } else {
                var p = node.parent
                while (p != null) {
                    if (p.isClickable) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); break }
                    val next = p.parent
                    p.recycle()
                    p = next
                }
            }
            node.recycle()
            root.recycle()
            return true
        }
        root.recycle()
        return false
    }

    private fun findAllowButton(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val text = node.text?.toString()?.lowercase() ?: ""
        val cls = node.className?.toString() ?: ""
        if ((cls.contains("Button") || node.isClickable) && ALLOW_WORDS.any { text == it || text.contains(it) }) {
            return AccessibilityNodeInfo.obtain(node)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findAllowButton(child)
            child.recycle()
            if (found != null) return found
        }
        return null
    }
}
