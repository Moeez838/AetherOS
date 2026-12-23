package com.aetheros.shell.security.auth

import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test

class OwnerAuthManagerTest {
    private lateinit var backing: MutableMap<String, Any>
    private lateinit var authManager: OwnerAuthManager

    @Before
    fun setUp() {
        backing = mutableMapOf()
        authManager = OwnerAuthManager(backing)
    }

    @Test
    fun enrollSetsProfileAndUnlocksSession() {
        authManager.enroll("Alex", "123456")

        val profile = authManager.profile()
        assertThat(profile.enrolled).isTrue()
        assertThat(profile.displayName).isEqualTo("Alex")
        assertThat(profile.shellLocked).isFalse()
        assertThat(authManager.isSessionUnlocked()).isTrue()
    }

    @Test(expected = IllegalArgumentException::class)
    fun enrollRejectsShortPin() {
        authManager.enroll("Alex", "1234")
    }

    @Test
    fun unlockWithPinVerifiesHash() {
        authManager.enroll("Alex", "654321")
        authManager.lockShell("manual")

        assertThat(authManager.unlockWithPin("000000")).isFalse()
        assertThat(authManager.isSessionUnlocked()).isFalse()

        assertThat(authManager.unlockWithPin("654321")).isTrue()
        assertThat(authManager.isSessionUnlocked()).isTrue()
        assertThat(authManager.profile().shellLocked).isFalse()
    }

    @Test
    fun lockShellSetsLockedStateAndReason() {
        authManager.enroll("Alex", "112233")
        authManager.lockShell("speaker mismatch")

        assertThat(authManager.profile().shellLocked).isTrue()
        assertThat(authManager.isSessionUnlocked()).isFalse()
        assertThat(authManager.lastLockReason).isEqualTo("speaker mismatch")
    }
}
