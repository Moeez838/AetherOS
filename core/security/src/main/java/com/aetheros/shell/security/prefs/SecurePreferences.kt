package com.aetheros.shell.security.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecurePreferences @Inject constructor(
    @ApplicationContext context: Context
) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        FILE_NAME,
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun getString(key: String): String? = prefs.getString(key, null)

    fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun getBoolean(key: String, default: Boolean = false): Boolean = prefs.getBoolean(key, default)

    fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    companion object {
        private const val FILE_NAME = "aetheros_secure_prefs"
        const val KEY_OWNER_ID = "owner_id"
        const val KEY_OWNER_NAME = "owner_name"
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_SQLCIPHER = "sqlcipher_passphrase"
        const val KEY_LLM_API = "llm_api_key"
        const val KEY_TTS_API = "tts_api_key"
        const val KEY_IMAGE_API = "image_api_key"
        const val KEY_VIDEO_URL = "video_provider_url"
        const val KEY_LLM_BASE = "llm_base_url"
        const val KEY_LLM_MODEL = "llm_model"
        const val KEY_TTS_PROVIDER = "tts_provider"
        const val KEY_TTS_VOICE = "tts_voice"
        const val KEY_SPEAKER_GATE = "speaker_gate"
        const val KEY_SHELL_LOCKED = "shell_locked"
        const val KEY_SIMILARITY_THRESHOLD = "speaker_threshold"
        const val KEY_ZERO_BEEP_WAKE = "zero_beep_wake"
        const val KEY_HOME_LAT = "home_lat"
        const val KEY_HOME_LON = "home_lon"
        const val KEY_LOCATION_REMINDER_TASK = "location_reminder_task"
    }
}
