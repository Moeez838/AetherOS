package com.aetheros.shell.security.auth

import com.aetheros.shell.model.OwnerProfile
import com.aetheros.shell.security.prefs.SecurePreferences
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OwnerAuthManager @Inject constructor(
    private val securePreferences: SecurePreferences
) {
    @Volatile
    private var sessionUnlocked: Boolean = false

    fun profile(): OwnerProfile {
        val id = securePreferences.getString(SecurePreferences.KEY_OWNER_ID).orEmpty()
        return OwnerProfile(
            ownerId = id,
            displayName = securePreferences.getString(SecurePreferences.KEY_OWNER_NAME).orEmpty(),
            enrolled = id.isNotBlank() && securePreferences.getString(SecurePreferences.KEY_PIN_HASH) != null,
            speakerGateEnabled = securePreferences.getBoolean(SecurePreferences.KEY_SPEAKER_GATE, true),
            shellLocked = securePreferences.getBoolean(SecurePreferences.KEY_SHELL_LOCKED, false)
        )
    }

    fun enroll(displayName: String, pin: String) {
        require(pin.length in 6..12) { "PIN must be 6 to 12 digits." }
        val ownerId = UUID.randomUUID().toString()
        securePreferences.putString(SecurePreferences.KEY_OWNER_ID, ownerId)
        securePreferences.putString(SecurePreferences.KEY_OWNER_NAME, displayName.trim())
        securePreferences.putString(SecurePreferences.KEY_PIN_HASH, hashPin(pin, ownerId))
        securePreferences.putBoolean(SecurePreferences.KEY_SHELL_LOCKED, false)
        sessionUnlocked = true
    }

    fun unlockWithPin(pin: String): Boolean {
        val profile = profile()
        if (!profile.enrolled) return false
        val expected = securePreferences.getString(SecurePreferences.KEY_PIN_HASH) ?: return false
        val ok = expected == hashPin(pin, profile.ownerId)
        if (ok) {
            sessionUnlocked = true
            securePreferences.putBoolean(SecurePreferences.KEY_SHELL_LOCKED, false)
        }
        return ok
    }

    fun lockShell(reason: String) {
        securePreferences.putBoolean(SecurePreferences.KEY_SHELL_LOCKED, true)
        sessionUnlocked = false
        lastLockReason = reason
    }

    fun setSpeakerGate(enabled: Boolean) {
        securePreferences.putBoolean(SecurePreferences.KEY_SPEAKER_GATE, enabled)
    }

    fun isSessionUnlocked(): Boolean {
        val profile = profile()
        if (!profile.enrolled) return false
        if (profile.shellLocked) return false
        return sessionUnlocked
    }

    fun speakerSimilarityThreshold(): Double {
        val stored = securePreferences.getString(SecurePreferences.KEY_SIMILARITY_THRESHOLD)
        return stored?.toDoubleOrNull() ?: 0.82
    }

    var lastLockReason: String = ""
        private set

    private fun hashPin(pin: String, ownerId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashed = digest.digest("$ownerId:$pin".toByteArray())
        return hashed.joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun newSalt(): ByteArray {
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            return bytes
        }
    }
}
