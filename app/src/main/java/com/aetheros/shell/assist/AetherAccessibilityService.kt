package com.aetheros.shell.assist

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.aetheros.shell.common.Outcome
import java.util.ArrayDeque
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccessibilityBridge @Inject constructor() {
    @Volatile
    var serviceInstance: AetherAccessibilityService? = null

    val isServiceEnabled: Boolean
        get() = serviceInstance != null

    fun findNodeByText(text: String): AccessibilityNodeInfo? = serviceInstance?.findNodeByText(text)

    fun clickNodeByText(text: String): Outcome<String> =
        serviceInstance?.clickNodeByText(text) ?: Outcome.Err("Accessibility Service is not enabled in Settings.")

    fun scrollForward(): Outcome<String> =
        serviceInstance?.scrollForward() ?: Outcome.Err("Accessibility Service is not enabled in Settings.")

    fun inputText(text: String): Outcome<String> =
        serviceInstance?.inputText(text) ?: Outcome.Err("Accessibility Service is not enabled in Settings.")
}

/**
 * Assistive orchestration service. Enabled explicitly by the owner in Android Settings.
 * Used to complete spoken tasks that Intents cannot (scroll, click, input text, find node).
 */
class AetherAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    fun findNodeByText(targetText: String, rootNode: AccessibilityNodeInfo? = rootInActiveWindow): AccessibilityNodeInfo? {
        if (rootNode == null || targetText.isBlank()) return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        while (!queue.isEmpty()) {
            val node = queue.poll() ?: continue
            val nodeText = node.text?.toString()
            val nodeDesc = node.contentDescription?.toString()
            if ((nodeText != null && nodeText.contains(targetText, ignoreCase = true)) ||
                (nodeDesc != null && nodeDesc.contains(targetText, ignoreCase = true))) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    fun clickNodeByText(targetText: String): Outcome<String> {
        val root = rootInActiveWindow ?: return Outcome.Err("Active window root node is not available.")
        val node = findNodeByText(targetText, root) ?: return Outcome.Err("No UI element found containing \"$targetText\".")

        var clickableNode: AccessibilityNodeInfo? = node
        while (clickableNode != null && !clickableNode.isClickable) {
            clickableNode = clickableNode.parent
        }

        val targetToClick = clickableNode ?: node
        val success = targetToClick.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return if (success) {
            Outcome.Ok("Clicked UI element with text \"$targetText\".")
        } else {
            Outcome.Err("Failed to click UI element with text \"$targetText\".")
        }
    }

    fun scrollForward(rootNode: AccessibilityNodeInfo? = rootInActiveWindow): Outcome<String> {
        val root = rootNode ?: return Outcome.Err("Active window root node is not available.")
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var scrollableNode: AccessibilityNodeInfo? = null
        while (!queue.isEmpty()) {
            val node = queue.poll() ?: continue
            if (node.isScrollable) {
                scrollableNode = node
                break
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        val target = scrollableNode ?: return Outcome.Err("No scrollable UI element found in active window.")
        return if (target.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
            Outcome.Ok("Scrolled active window forward.")
        } else {
            Outcome.Err("Failed to scroll active window forward.")
        }
    }

    fun inputText(text: String, rootNode: AccessibilityNodeInfo? = rootInActiveWindow): Outcome<String> {
        val root = rootNode ?: return Outcome.Err("Active window root node is not available.")
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var editableNode: AccessibilityNodeInfo? = null
        while (!queue.isEmpty()) {
            val node = queue.poll() ?: continue
            if (node.isEditable || node.isFocused) {
                editableNode = node
                break
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        val target = editableNode ?: return Outcome.Err("No focused or editable UI input field found.")
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)) {
            Outcome.Ok("Entered input text into UI field.")
        } else {
            Outcome.Err("Failed to perform input text action on UI field.")
        }
    }

    companion object {
        var instance: AetherAccessibilityService? = null
    }
}

