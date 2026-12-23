package com.aetheros.shell.security.auth

import com.aetheros.shell.model.OwnerProfile
import com.aetheros.shell.security.prefs.SecurePreferences
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OwnerAuthManager private constructor(
    private val getString: (String) -> String?,
    private val putString: (String, String) -> Unit,
    private val getBoolean: (String, Boolean) -> Boolean,
    private val putBoolean: (String, Boolean) -> Unit
) {
    @Inject
    constructor(securePreferences: SecurePreferences) : this(
        getString = securePreferences::getString,
        putString = securePreferences::putString,
        getBoolean = securePreferences::getBoolean,
        putBoolean = securePreferences::putBoolean
    )

    internal constructor(backing: MutableMap<String, Any>) : this(
        getString = { key -> backing[key] as? String },
        putString = { key, value -> backing[key] = value },
        getBoolean = { key, default -> (backing[key] as? Boolean) ?: default },
        putBoolean = { key, value -> backing[key] = value }
    )

    @Volatile
    private var sessionUnlocked: Boolean = false

    fun profile(): OwnerProfile {
        val id = getString(SecurePreferences.KEY_OWNER_ID).orEmpty()
        return OwnerProfile(
            ownerId = id,
            displayName = getString(SecurePreferences.KEY_OWNER_NAME).orEmpty(),
            enrolled = id.isNotBlank() && getString(SecurePreferences.KEY_PIN_HASH) != null,
            speakerGateEnabled = getBoolean(SecurePreferences.KEY_SPEAKER_GATE, true),
            shellLocked = getBoolean(SecurePreferences.KEY_SHELL_LOCKED, false)
        )
    }

    fun enroll(displayName: String, pin: String) {
        require(pin.length in 6..12) { "PIN must be 6 to 12 digits." }
        val ownerId = UUID.randomUUID().toString()
        putString(SecurePreferences.KEY_OWNER_ID, ownerId)
        putString(SecurePreferences.KEY_OWNER_NAME, displayName.trim())
        putString(SecurePreferences.KEY_PIN_HASH, hashPin(pin, ownerId))
        putBoolean(SecurePreferences.KEY_SHELL_LOCKED, false)
        sessionUnlocked = true
    }

    fun unlockWithPin(pin: String): Boolean {
        val profile = profile()
        if (!profile.enrolled) return false
        val expected = getString(SecurePreferences.KEY_PIN_HASH) ?: return false
        val ok = expected == hashPin(pin, profile.ownerId)
        if (ok) {
            sessionUnlocked = true
            putBoolean(SecurePreferences.KEY_SHELL_LOCKED, false)
        }
        return ok
    }

    fun lockShell(reason: String) {
        putBoolean(SecurePreferences.KEY_SHELL_LOCKED, true)
        sessionUnlocked = false
        lastLockReason = reason
    }

    fun setSpeakerGate(enabled: Boolean) {
        putBoolean(SecurePreferences.KEY_SPEAKER_GATE, enabled)
    }

    fun isSessionUnlocked(): Boolean {
        val profile = profile()
        if (!profile.enrolled) return false
        if (profile.shellLocked) return false
        return sessionUnlocked
    }

    fun speakerSimilarityThreshold(): Double {
        val stored = getString(SecurePreferences.KEY_SIMILARITY_THRESHOLD)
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
