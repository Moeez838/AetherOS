package com.aetheros.shell.feature.automation

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aetheros.shell.data.db.AutomationEntity
import com.aetheros.shell.data.repo.AutomationRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AutomationEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: AutomationRepository
) {
    fun start() {
        val request = PeriodicWorkRequestBuilder<AutomationWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "aetheros_automation",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    suspend fun seedDefaults() {
        repository.upsert(
            AutomationEntity(
                id = "battery-low-notice",
                name = "Low battery notice",
                trigger = "battery_below_20",
                action = "notify_owner",
                enabled = true
            )
        )
    }
}

@HiltWorker
class AutomationWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: AutomationRepository
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val rules = repository.enabled()
        val battery = batteryPct(applicationContext)
        rules.filter { it.trigger == "battery_below_20" && battery <= 20 }.forEach { rule ->
            android.util.Log.i("AetherOS", "Automation fired: ${rule.name} battery=$battery")
        }
        return Result.success()
    }

    private fun batteryPct(context: Context): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return if (level < 0) 100 else (level * 100) / scale
    }
}
