package com.aetheros.shell.runtime.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PcmRecorderTest {
    private val recorder = PcmRecorder()

    @Test
    fun hasSpeechEnergyReturnsFalseForEmptyOrSilentPcm() {
        assertThat(recorder.hasSpeechEnergy(ShortArray(0))).isFalse()
        assertThat(recorder.hasSpeechEnergy(ShortArray(1024) { 0 })).isFalse()
        assertThat(recorder.hasSpeechEnergy(ShortArray(1024) { 50 })).isFalse()
    }

    @Test
    fun hasSpeechEnergyReturnsTrueAboveThreshold() {
        val loud = ShortArray(1024) { 1000 }
        assertThat(recorder.hasSpeechEnergy(loud)).isTrue()
    }

    @Test
    fun extractActiveSpeechTrimsLeadingAndTrailingSilence() {
        val frameSize = 256
        val silenceBefore = ShortArray(frameSize * 6) { 0 }
        val speech = ShortArray(frameSize * 6) { 1200 }
        val silenceAfter = ShortArray(frameSize * 6) { 0 }
        val combined = silenceBefore + speech + silenceAfter

        val extracted = recorder.extractActiveSpeech(combined, frameSize = frameSize)

        assertThat(extracted.size).isLessThan(combined.size)
        assertThat(extracted.size).isAtLeast(speech.size)
        assertThat(recorder.hasSpeechEnergy(extracted)).isTrue()
    }

    @Test
    fun extractActiveSpeechReturnsOriginalWhenAllSilent() {
        val silent = ShortArray(2048) { 0 }
        assertThat(recorder.extractActiveSpeech(silent)).isSameInstanceAs(silent)
    }
}
