package com.aetheros.shell.common.audio

/**
 * In-place radix-2 Cooley–Tukey FFT. Length must be a power of two.
 */
object Fft {
    fun transform(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        require(n == imag.size && n > 1 && Integer.bitCount(n) == 1)
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr
                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * Math.PI / len
            val wlenRe = kotlin.math.cos(ang)
            val wlenIm = kotlin.math.sin(ang)
            var i = 0
            while (i < n) {
                var wre = 1.0
                var wim = 0.0
                for (k in 0 until len / 2) {
                    val uRe = real[i + k]
                    val uIm = imag[i + k]
                    val vRe = real[i + k + len / 2] * wre - imag[i + k + len / 2] * wim
                    val vIm = real[i + k + len / 2] * wim + imag[i + k + len / 2] * wre
                    real[i + k] = uRe + vRe
                    imag[i + k] = uIm + vIm
                    real[i + k + len / 2] = uRe - vRe
                    imag[i + k + len / 2] = uIm - vIm
                    val nextWre = wre * wlenRe - wim * wlenIm
                    wim = wre * wlenIm + wim * wlenRe
                    wre = nextWre
                }
                i += len
            }
            len = len shl 1
        }
    }
}
