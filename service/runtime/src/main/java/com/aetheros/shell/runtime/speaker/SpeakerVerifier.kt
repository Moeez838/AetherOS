package com.aetheros.shell.runtime.speaker

import com.aetheros.shell.common.audio.MfccExtractor
import com.aetheros.shell.data.repo.VoiceprintRepository
import com.aetheros.shell.runtime.audio.PcmRecorder
import com.aetheros.shell.security.auth.OwnerAuthManager
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

@Singleton
class SpeakerVerifier @Inject constructor(
    private val recorder: PcmRecorder,
    private val voiceprintRepository: VoiceprintRepository,
    private val ownerAuthManager: OwnerAuthManager
) {
    suspend fun enroll(utterances: Int = 3): DoubleArray {
        val ownerId = ownerAuthManager.profile().ownerId
        require(ownerId.isNotBlank()) { "Enroll an owner PIN before capturing a voiceprint." }
        val acc = DoubleArray(13)
        repeat(utterances) {
            val raw = recorder.capture(ENROLL_DURATION_MS)
            val speech = recorder.extractActiveSpeech(raw)
            val emb = MfccExtractor.embedding(speech, PcmRecorder.DEFAULT_SAMPLE_RATE)
            for (i in acc.indices) acc[i] += emb[i]
        }
        for (i in acc.indices) acc[i] /= utterances
        val normalized = DoubleArray(acc.size)
        val norm = sqrt(acc.sumOf { it * it })
        for (i in acc.indices) normalized[i] = if (norm == 0.0) 0.0 else acc[i] / norm
        voiceprintRepository.save(ownerId, MfccExtractor.serialize(normalized), utterances)
        return normalized
    }

    suspend fun matchesAuthorizedOwner(spokenAudio: ShortArray? = null): Boolean {
        if (!ownerAuthManager.profile().speakerGateEnabled) return true
        val ownerId = ownerAuthManager.profile().ownerId
        val stored = voiceprintRepository.get(ownerId) ?: return false

        val candidate = when {
            spokenAudio != null &&
                spokenAudio.size >= PcmRecorder.MIN_SPEECH_SAMPLES &&
                recorder.hasSpeechEnergy(spokenAudio) -> spokenAudio

            else -> {
                val buffered = recorder.snapshotRecent(VERIFY_DURATION_MS)
                if (buffered != null && recorder.hasSpeechEnergy(buffered)) {
                    buffered
                } else {
                    val captured = recorder.capture(VERIFY_DURATION_MS)
                    if (!recorder.hasSpeechEnergy(captured)) return false
                    captured
                }
            }
        }

        val activeSpeech = recorder.extractActiveSpeech(candidate)
        if (activeSpeech.size < PcmRecorder.MIN_SPEECH_SAMPLES) return false

        val live = MfccExtractor.embedding(activeSpeech, PcmRecorder.DEFAULT_SAMPLE_RATE)
        val enrolled = MfccExtractor.deserialize(stored.embeddingCsv)
        val score = MfccExtractor.cosine(live, enrolled)
        return score >= ownerAuthManager.speakerSimilarityThreshold()
    }

    companion object {
        private const val ENROLL_DURATION_MS = 1_800
        private const val VERIFY_DURATION_MS = 2_000
    }
}
