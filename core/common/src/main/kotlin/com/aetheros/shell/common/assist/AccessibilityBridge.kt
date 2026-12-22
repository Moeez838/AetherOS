package com.aetheros.shell.common.assist

import com.aetheros.shell.common.Outcome
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Singleton controller/bridge interface/bridge moved to :core:common
 * to avoid circular dependencies between :ai:engine and :service:runtime.
 * Uses Any representation for nodes to keep :core:common pure JVM without Android SDK dependencies.
 */
@Singleton
class AccessibilityBridge @Inject constructor() {
    @Volatile
    var serviceDelegate: AccessibilityServiceDelegate? = null

    val isServiceEnabled: Boolean
        get() = serviceDelegate != null

    fun findNodeByText(text: String): Any? = serviceDelegate?.findNodeByText(text)

    fun clickNodeByText(text: String): Outcome<String> =
        serviceDelegate?.clickNodeByText(text) ?: Outcome.Err("AetherOS Accessibility Service is not enabled in Settings.")

    fun scrollForward(): Outcome<String> =
        serviceDelegate?.scrollForward() ?: Outcome.Err("AetherOS Accessibility Service is not enabled in Settings.")

    fun inputText(text: String): Outcome<String> =
        serviceDelegate?.inputText(text) ?: Outcome.Err("AetherOS Accessibility Service is not enabled in Settings.")
}

interface AccessibilityServiceDelegate {
    fun findNodeByText(targetText: String): Any?
    fun clickNodeByText(targetText: String): Outcome<String>
    fun scrollForward(): Outcome<String>
    fun inputText(text: String): Outcome<String>
}

