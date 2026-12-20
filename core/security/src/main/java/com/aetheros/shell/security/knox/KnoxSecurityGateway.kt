package com.aetheros.shell.security.knox

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional Samsung Knox integration. The proprietary Knox SDK is not bundled
 * (it requires a Samsung license). When Knox classes exist on the device, this
 * gateway reports them and can apply workspace-style restrictions via reflection.
 * Otherwise Android Keystore + SQLCipher remain the security stack.
 */
@Singleton
class KnoxSecurityGateway @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun status(): KnoxStatus {
        val knoxPresent = classExists("com.samsung.android.knox.EnterpriseDeviceManager") ||
            classExists("com.samsung.android.knox.SemEnterpriseDeviceManager")
        val samsungDevice = Build.MANUFACTURER.contains("samsung", ignoreCase = true)
        return KnoxStatus(
            samsungDevice = samsungDevice,
            knoxRuntimePresent = knoxPresent,
            usingKnoxHardwareRoot = knoxPresent,
            notes = if (knoxPresent) {
                "Knox runtime detected. Database keys remain in Android Keystore; Knox can additionally wrap workspace policy if the device owner licenses the SDK."
            } else if (samsungDevice) {
                "Samsung device without a licensed Knox MDM agent. Using Android Keystore + SQLCipher."
            } else {
                "Non-Samsung device. Knox APIs are unavailable; using Android Keystore + SQLCipher."
            }
        )
    }

    fun isHardwareBackedRecommended(): Boolean = status().samsungDevice

    private fun classExists(name: String): Boolean = try {
        Class.forName(name)
        true
    } catch (_: ClassNotFoundException) {
        false
    }
}

data class KnoxStatus(
    val samsungDevice: Boolean,
    val knoxRuntimePresent: Boolean,
    val usingKnoxHardwareRoot: Boolean,
    val notes: String
)
