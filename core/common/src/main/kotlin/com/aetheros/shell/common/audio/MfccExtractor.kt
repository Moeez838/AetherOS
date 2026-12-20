package com.aetheros.shell.common.audio

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 13-coefficient MFCC embedding averaged across frames. Used for on-device
 * speaker verification; no audio leaves the device.
 */
object MfccExtractor {
    private const val NUM_FILTERS = 26
    private const val NUM_COEFFS = 13
    private const val FRAME = 512
    private const val HOP = 256

    fun embedding(pcm: ShortArray, sampleRate: Int): DoubleArray {
        require(pcm.size >= FRAME) { "Need at least $FRAME samples to extract a voiceprint." }
        val acc = DoubleArray(NUM_COEFFS)
        var frames = 0
        var offset = 0
        val window = DoubleArray(FRAME) { i -> 0.54 - 0.46 * cos(2.0 * Math.PI * i / (FRAME - 1)) }
        val mel = melFilterbank(sampleRate)
        while (offset + FRAME <= pcm.size) {
            val real = DoubleArray(FRAME)
            val imag = DoubleArray(FRAME)
            for (i in 0 until FRAME) {
                real[i] = pcm[offset + i] / 32768.0 * window[i]
            }
            Fft.transform(real, imag)
            val power = DoubleArray(FRAME / 2) { k ->
                val re = real[k]
                val im = imag[k]
                (re * re + im * im) / FRAME
            }
            val filtered = DoubleArray(NUM_FILTERS)
            for (f in 0 until NUM_FILTERS) {
                var sum = 0.0
                for (k in 0 until FRAME / 2) {
                    sum += power[k] * mel[f][k]
                }
                filtered[f] = ln(max(sum, 1e-10))
            }
            val mfcc = dct(filtered)
            for (c in 0 until NUM_COEFFS) {
                acc[c] += mfcc[c]
            }
            frames++
            offset += HOP
        }
        require(frames > 0)
        for (c in 0 until NUM_COEFFS) {
            acc[c] /= frames
        }
        return l2normalize(acc)
    }

    fun cosine(a: DoubleArray, b: DoubleArray): Double {
        require(a.size == b.size)
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom == 0.0) 0.0 else dot / denom
    }

    fun serialize(embedding: DoubleArray): String = embedding.joinToString(",") { it.toString() }

    fun deserialize(raw: String): DoubleArray = raw.split(",").map { it.toDouble() }.toDoubleArray()

    private fun dct(input: DoubleArray): DoubleArray {
        val n = input.size
        val out = DoubleArray(NUM_COEFFS)
        for (k in 0 until NUM_COEFFS) {
            var sum = 0.0
            for (i in 0 until n) {
                sum += input[i] * cos(Math.PI / n * (i + 0.5) * k)
            }
            out[k] = sum
        }
        return out
    }

    private fun melFilterbank(sampleRate: Int): Array<DoubleArray> {
        val nfft = FRAME / 2
        val lowMel = hzToMel(0.0)
        val highMel = hzToMel(sampleRate / 2.0)
        val points = DoubleArray(NUM_FILTERS + 2) { i ->
            melToHz(lowMel + (highMel - lowMel) * i / (NUM_FILTERS + 1))
        }
        val bins = points.map { (it / sampleRate * FRAME).toInt().coerceIn(0, nfft - 1) }
        val filters = Array(NUM_FILTERS) { DoubleArray(nfft) }
        for (m in 1..NUM_FILTERS) {
            val left = bins[m - 1]
            val center = bins[m]
            val right = bins[m + 1]
            if (center == left || right == center) continue
            for (k in left until center) {
                filters[m - 1][k] = (k - left).toDouble() / (center - left)
            }
            for (k in center until right) {
                filters[m - 1][k] = (right - k).toDouble() / (right - center)
            }
        }
        return filters
    }

    private fun hzToMel(hz: Double): Double = 2595.0 * log10(1.0 + hz / 700.0)

    private fun melToHz(mel: Double): Double = 700.0 * (exp(mel / 2595.0 * ln(10.0)) - 1.0)

    private fun l2normalize(v: DoubleArray): DoubleArray {
        val n = sqrt(v.sumOf { it * it })
        if (n == 0.0) return v
        return DoubleArray(v.size) { v[it] / n }
    }
}
