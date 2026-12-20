package com.aetheros.shell.runtime.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

@Singleton
class PcmRecorder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun capture(durationMs: Int, sampleRate: Int = 16_000): ShortArray {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            error("RECORD_AUDIO permission is not granted.")
        }
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            max(minBuf, sampleRate * 2)
        )
        val total = sampleRate * durationMs / 1000
        val pcm = ShortArray(total)
        try {
            recorder.startRecording()
            var filled = 0
            while (filled < total) {
                val read = recorder.read(pcm, filled, total - filled)
                if (read <= 0) break
                filled += read
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
        return pcm
    }
}
