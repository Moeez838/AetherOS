package com.aetheros.shell.runtime.worker

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.aetheros.shell.security.prefs.SecurePreferences
import com.aetheros.shell.runtime.tts.SpeechPlayback
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@HiltWorker
class LocationReminderWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val securePreferences: SecurePreferences,
    private val speechPlayback: SpeechPlayback
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val task = securePreferences.getString(SecurePreferences.KEY_LOCATION_REMINDER_TASK)
            ?: return@withContext Result.success()
        val latStr = securePreferences.getString(SecurePreferences.KEY_HOME_LAT)
        val lonStr = securePreferences.getString(SecurePreferences.KEY_HOME_LON)
        if (latStr.isNullOrBlank() || lonStr.isNullOrBlank()) {
            return@withContext Result.success()
        }
        val homeLat = latStr.toDoubleOrNull() ?: return@withContext Result.success()
        val homeLon = lonStr.toDoubleOrNull() ?: return@withContext Result.success()

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return@withContext Result.retry()
        }

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext Result.success()

        val location = try {
            locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        } catch (e: SecurityException) {
            null
        } ?: return@withContext Result.retry()

        val results = FloatArray(1)
        Location.distanceBetween(location.latitude, location.longitude, homeLat, homeLon, results)
        val distanceMeters = results[0]

        if (distanceMeters <= 150f) {
            fireNotificationAndTts(task)
            securePreferences.remove(SecurePreferences.KEY_LOCATION_REMINDER_TASK)
            Result.success()
        } else {
            Result.retry()
        }
    }

    private suspend fun fireNotificationAndTts(task: String) {
        val notificationManager = NotificationManagerCompat.from(context)
        val builder = NotificationCompat.Builder(context, "aetheros_startup")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Home Arrival Reminder")
            .setContentText(task)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
        try {
            notificationManager.notify(9001, builder.build())
        } catch (e: SecurityException) {
            // ignore
        }
        runCatching {
            speechPlayback.speak("You have reached home. Reminder: $task")
        }
    }
}
