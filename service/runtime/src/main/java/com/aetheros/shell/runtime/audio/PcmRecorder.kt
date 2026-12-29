package com.aetheros.shell.runtime.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

@Singleton
class PcmRecorder private constructor(
    private val context: Context?,
    @Suppress("UNUSED_PARAMETER") testMarker: Unit
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context, Unit)

    internal constructor() : this(null, Unit)
    private val bufferLock = Any()
    private val ringBuffer = ShortArray(RING_BUFFER_CAPACITY)
    private var ringWriteIndex = 0
    private var ringFilled = 0

    private val buffering = AtomicBoolean(false)
    @Volatile private var activeRecorder: AudioRecord? = null
    @Volatile private var bufferThread: Thread? = null
    @Volatile private var currentSampleRate = DEFAULT_SAMPLE_RATE

    @SuppressLint("MissingPermission")
    fun startBuffering(sampleRate: Int = DEFAULT_SAMPLE_RATE): Boolean {
        if (!hasRecordPermission()) return false
        if (!buffering.compareAndSet(false, true)) return true
        currentSampleRate = sampleRate
        synchronized(bufferLock) {
            ringWriteIndex = 0
            ringFilled = 0
        }
        val thread = Thread({ runBufferLoop(sampleRate) }, "aether-pcm-ring").apply {
            isDaemon = true
        }
        bufferThread = thread
        thread.start()
        return true
    }

    fun stopBuffering() {
        if (!buffering.compareAndSet(true, false)) return
        val recorder = activeRecorder
        activeRecorder = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        val thread = bufferThread
        bufferThread = null
        if (thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(STOP_JOIN_TIMEOUT_MS) }
        }
        clearBuffer()
    }

    fun clearBuffer() {
        synchronized(bufferLock) {
            ringWriteIndex = 0
            ringFilled = 0
        }
    }

    fun snapshotRecent(
        durationMs: Int = DEFAULT_SNAPSHOT_MS,
        sampleRate: Int = DEFAULT_SAMPLE_RATE
    ): ShortArray? {
        val requested = (sampleRate * durationMs) / 1000
        if (requested < MIN_SPEECH_SAMPLES) return null
        synchronized(bufferLock) {
            val count = min(requested, ringFilled)
            if (count < MIN_SPEECH_SAMPLES) return null
            val out = ShortArray(count)
            val start = (ringWriteIndex - count + ringBuffer.size) % ringBuffer.size
            val firstPart = min(count, ringBuffer.size - start)
            ringBuffer.copyInto(out, 0, start, start + firstPart)
            if (firstPart < count) {
                ringBuffer.copyInto(out, firstPart, 0, count - firstPart)
            }
            return out
        }
    }

    fun hasSpeechEnergy(pcm: ShortArray, minRms: Double = MIN_SPEECH_RMS): Boolean {
        if (pcm.isEmpty()) return false
        var sumSq = 0.0
        for (sample in pcm) {
            val v = sample.toDouble()
            sumSq += v * v
        }
        return sqrt(sumSq / pcm.size) >= minRms
    }

    fun extractActiveSpeech(
        pcm: ShortArray,
        frameSize: Int = ENERGY_FRAME_SIZE,
        minRms: Double = MIN_SPEECH_RMS
    ): ShortArray {
        if (pcm.size <= frameSize) return pcm
        val frameCount = pcm.size / frameSize
        var firstActive = -1
        var lastActive = -1
        for (frame in 0 until frameCount) {
            val start = frame * frameSize
            var sumSq = 0.0
            for (i in start until start + frameSize) {
                val v = pcm[i].toDouble()
                sumSq += v * v
            }
            if (sqrt(sumSq / frameSize) >= minRms) {
                if (firstActive == -1) firstActive = frame
                lastActive = frame
            }
        }
        if (firstActive == -1 || lastActive == -1) return pcm
        val padFrames = 2
        val startIdx = max(0, (firstActive - padFrames) * frameSize)
        val endIdx = min(pcm.size, (lastActive + 1 + padFrames) * frameSize)
        if (endIdx - startIdx < MIN_SPEECH_SAMPLES) return pcm
        return pcm.copyOfRange(startIdx, endIdx)
    }

    @SuppressLint("MissingPermission")
    fun capture(durationMs: Int, sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        if (!hasRecordPermission()) {
            error("RECORD_AUDIO permission is not granted.")
        }
        val wasBuffering = buffering.get()
        if (wasBuffering) {
            stopBuffering()
        }
        try {
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                error("AudioRecord buffer initialization failed (minBuf=$minBuf, sampleRate=$sampleRate).")
            }
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    max(minBuf, sampleRate * 2)
                )
            }.getOrElse { cause ->
                error("AudioRecord failed to initialize: ${cause.message ?: cause::class.simpleName}")
            }
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                val badState = recorder.state
                recorder.release()
                error("AudioRecord failed to initialize (state=$badState). Microphone may be busy or unavailable.")
            }
            val total = sampleRate * durationMs / 1000
            val pcm = ShortArray(total)
            var filled = 0
            try {
                recorder.startRecording()
                while (filled < total) {
                    val read = recorder.read(pcm, filled, total - filled)
                    if (read <= 0) break
                    filled += read
                }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
            }
            return if (filled == total) pcm else pcm.copyOf(filled)
        } finally {
            if (wasBuffering) {
                startBuffering(currentSampleRate)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun runBufferLoop(sampleRate: Int) {
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            buffering.set(false)
            return
        }
        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                max(minBuf, sampleRate * 2)
            )
        }.getOrNull()
        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder?.release() }
            buffering.set(false)
            return
        }
        activeRecorder = recorder
        val chunk = ShortArray(READ_CHUNK_SAMPLES)
        try {
            recorder.startRecording()
            while (buffering.get()) {
                val read = recorder.read(chunk, 0, chunk.size)
                if (read > 0) {
                    appendToRing(chunk, read)
                } else if (read == AudioRecord.ERROR_INVALID_OPERATION ||
                    read == AudioRecord.ERROR_BAD_VALUE ||
                    read == AudioRecord.ERROR_DEAD_OBJECT
                ) {
                    break
                }
            }
        } catch (_: Throwable) {
            // Gracefully exit if the microphone becomes unavailable.
        } finally {
            if (activeRecorder === recorder) {
                activeRecorder = null
            }
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            buffering.set(false)
        }
    }

    private fun appendToRing(chunk: ShortArray, count: Int) {
        synchronized(bufferLock) {
            var remaining = count
            var srcOffset = 0
            while (remaining > 0) {
                val space = ringBuffer.size - ringWriteIndex
                val copyLen = min(remaining, space)
                chunk.copyInto(ringBuffer, ringWriteIndex, srcOffset, srcOffset + copyLen)
                ringWriteIndex = (ringWriteIndex + copyLen) % ringBuffer.size
                ringFilled = min(ringFilled + copyLen, ringBuffer.size)
                srcOffset += copyLen
                remaining -= copyLen
            }
        }
    }

    private fun hasRecordPermission(): Boolean {
        val ctx = context ?: return false
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    companion object {
        const val DEFAULT_SAMPLE_RATE = 16_000
        const val DEFAULT_SNAPSHOT_MS = 2_000
        const val RING_BUFFER_MS = 3_000
        const val MIN_SPEECH_SAMPLES = 512
        const val MIN_SPEECH_RMS = 250.0
        private const val RING_BUFFER_CAPACITY = (DEFAULT_SAMPLE_RATE * RING_BUFFER_MS) / 1000
        private const val READ_CHUNK_SAMPLES = 512
        private const val ENERGY_FRAME_SIZE = 256
        private const val STOP_JOIN_TIMEOUT_MS = 500L
    }
}
