package com.aetheros.shell.common.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class MfccExtractorTest {
    @Test
    fun identicalSignalsHaveHighCosine() {
        val tone = tone(440.0)
        val a = MfccExtractor.embedding(tone, 16_000)
        val b = MfccExtractor.embedding(tone, 16_000)
        assertEquals(13, a.size)
        assertTrue(MfccExtractor.cosine(a, b) > 0.99)
    }

    @Test
    fun differentTonesHaveLowerCosineThanIdentical() {
        val a = MfccExtractor.embedding(tone(220.0), 16_000)
        val b = MfccExtractor.embedding(tone(1760.0), 16_000)
        val same = MfccExtractor.cosine(a, a)
        val diff = MfccExtractor.cosine(a, b)
        assertTrue(same > diff)
    }

    private fun tone(hz: Double): ShortArray {
        val sr = 16_000
        val samples = ShortArray(sr) { i ->
            (sin(2.0 * Math.PI * hz * i / sr) * 12000).toInt().toShort()
        }
        return samples
    }
}
