package com.aetheros.shell.common.assist

import android.view.accessibility.AccessibilityNodeInfo
import com.aetheros.shell.common.Outcome
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Singleton controller/bridge interface/bridge moved to :core:common
 * to avoid circular dependencies between :ai:engine and :service:runtime.
 */
@Singleton
class AccessibilityBridge @Inject constructor() {
    @Volatile
    var serviceDelegate: AccessibilityServiceDelegate? = null

    val isServiceEnabled: Boolean
        get() = serviceDelegate != null

    fun findNodeByText(text: String): AccessibilityNodeInfo? = serviceDelegate?.findNodeByText(text)

    fun clickNodeByText(text: String): Outcome<String> =
        serviceDelegate?.clickNodeByText(text) ?: Outcome.Err("AetherOS Accessibility Service is not enabled in Settings.")

    fun scrollForward(): Outcome<String> =
        serviceDelegate?.scrollForward() ?: Outcome.Err("AetherOS Accessibility Service is not enabled in Settings.")

    fun inputText(text: String): Outcome<String> =
        serviceDelegate?.inputText(text) ?: Outcome.Err("AetherOS Accessibility Service is not enabled in Settings.")
}

interface AccessibilityServiceDelegate {
    fun findNodeByText(targetText: String): AccessibilityNodeInfo?
    fun clickNodeByText(targetText: String): Outcome<String>
    fun scrollForward(): Outcome<String>
    fun inputText(text: String): Outcome<String>
}
