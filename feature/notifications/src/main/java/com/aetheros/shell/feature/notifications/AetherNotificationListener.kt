package com.aetheros.shell.feature.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.aetheros.shell.data.db.NotificationEntity
import com.aetheros.shell.data.repo.NotificationRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class AetherNotificationListener : NotificationListenerService() {
    @Inject lateinit var repository: NotificationRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        scope.launch {
            repository.save(
                NotificationEntity(
                    id = sbn.key,
                    packageName = sbn.packageName,
                    title = title,
                    text = text,
                    postedAtEpochMs = sbn.postTime
                )
            )
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
