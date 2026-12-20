package com.aetheros.shell.assist

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Assistive orchestration only. Enabled explicitly by the owner in Android Settings.
 * Used to complete spoken tasks that Intents cannot (scroll, confirm a button the user asked for).
 */
class AetherAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
