package com.aetheros.shell.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aetheros.shell.runtime.AetherPersistentService

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            // Microphone foreground services can only start while the app is allowed
            // to use the mic. Android rejects this from a cold boot on many versions.
            runCatching { AetherPersistentService.start(context) }
        }
    }
}
