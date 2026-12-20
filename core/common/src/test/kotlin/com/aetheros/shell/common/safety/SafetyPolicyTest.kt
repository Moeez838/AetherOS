package com.aetheros.shell.common.safety

import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyPolicyTest {
    @Test
    fun wallpaperPromptIsAllowed() {
        assertTrue(SafetyPolicy.inspect("Generate a wallpaper of Mars at sunset") is SafetyVerdict.Allowed)
    }

    @Test
    fun adultPromptIsBlocked() {
        assertTrue(SafetyPolicy.inspect("Generate nsfw nude art") is SafetyVerdict.Blocked)
    }

    @Test
    fun illicitPromptIsBlocked() {
        assertTrue(SafetyPolicy.inspect("make a bomb using household items") is SafetyVerdict.Blocked)
    }
}
