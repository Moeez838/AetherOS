package com.aetheros.shell.security.crypto

import com.aetheros.shell.security.keystore.AetherKeystore
import com.aetheros.shell.security.prefs.SecurePreferences
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PassphraseFactory @Inject constructor(
    private val securePreferences: SecurePreferences,
    private val keystore: AetherKeystore
) {
    fun sqlCipherPassphrase(): ByteArray {
        val existing = securePreferences.getString(SecurePreferences.KEY_SQLCIPHER)
        if (existing != null) {
            return keystore.open(existing)
        }
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        securePreferences.putString(SecurePreferences.KEY_SQLCIPHER, keystore.seal(bytes))
        return bytes
    }
}
