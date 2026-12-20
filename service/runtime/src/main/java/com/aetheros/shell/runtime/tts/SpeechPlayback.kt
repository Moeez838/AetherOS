package com.aetheros.shell.runtime.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.aetheros.shell.model.AiProviderConfig
import com.aetheros.shell.network.tts.CloudTtsClient
import com.aetheros.shell.security.prefs.SecurePreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class SpeechPlayback @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cloudTtsClient: CloudTtsClient,
    private val securePreferences: SecurePreferences
) {
    private var androidTts: TextToSpeech? = null
    private var player: ExoPlayer? = null

    suspend fun speak(text: String) {
        val provider = securePreferences.getString(SecurePreferences.KEY_TTS_PROVIDER)
            ?: AiProviderConfig.TtsProvider.ANDROID.name
        if (provider == AiProviderConfig.TtsProvider.ANDROID.name ||
            securePreferences.getString(SecurePreferences.KEY_TTS_API).isNullOrBlank()
        ) {
            speakAndroid(text)
            return
        }
        val audio = cloudTtsClient.synthesize(text).getOrNull()
        if (audio == null) {
            speakAndroid(text)
            return
        }
        playMp3(audio)
    }

    private suspend fun speakAndroid(text: String) {
        withContext(Dispatchers.Main) {
            val engine = androidTts ?: initAndroid()
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        }
    }

    private suspend fun initAndroid(): TextToSpeech = suspendCancellableCoroutine { cont ->
        lateinit var engine: TextToSpeech
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine.language = Locale.getDefault()
            }
            androidTts = engine
            if (cont.isActive) cont.resume(engine)
        }
    }

    private suspend fun playMp3(bytes: ByteArray) {
        val file = File(context.cacheDir, "aether-tts.mp3")
        file.writeBytes(bytes)
        withContext(Dispatchers.Main) {
            val exo = player ?: ExoPlayer.Builder(context).build().also { player = it }
            exo.setMediaItem(MediaItem.fromUri(file.toURI().toString()))
            exo.prepare()
            exo.play()
        }
    }

    fun release() {
        androidTts?.shutdown()
        androidTts = null
        player?.release()
        player = null
    }
}
