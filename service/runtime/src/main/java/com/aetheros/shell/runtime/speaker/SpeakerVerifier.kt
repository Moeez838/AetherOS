package com.aetheros.shell.runtime.speaker

import com.aetheros.shell.common.audio.MfccExtractor
import com.aetheros.shell.data.repo.VoiceprintRepository
import com.aetheros.shell.runtime.audio.PcmRecorder
import com.aetheros.shell.security.auth.OwnerAuthManager
import javax.inject.Inject
import javax.inject.Singleton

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
            val pcm = recorder.capture(1800)
            val emb = MfccExtractor.embedding(pcm, 16_000)
            for (i in acc.indices) acc[i] += emb[i]
        }
        for (i in acc.indices) acc[i] /= utterances
        val normalized = DoubleArray(acc.size)
        val n = kotlin.math.sqrt(acc.sumOf { it * it })
        for (i in acc.indices) normalized[i] = if (n == 0.0) 0.0 else acc[i] / n
        voiceprintRepository.save(ownerId, MfccExtractor.serialize(normalized), utterances)
        return normalized
    }

    suspend fun matchesAuthorizedOwner(): Boolean {
        if (!ownerAuthManager.profile().speakerGateEnabled) return true
        val ownerId = ownerAuthManager.profile().ownerId
        val stored = voiceprintRepository.get(ownerId) ?: return false
        val pcm = recorder.capture(1500)
        val live = MfccExtractor.embedding(pcm, 16_000)
        val enrolled = MfccExtractor.deserialize(stored.embeddingCsv)
        val score = MfccExtractor.cosine(live, enrolled)
        return score >= ownerAuthManager.speakerSimilarityThreshold()
    }
}
