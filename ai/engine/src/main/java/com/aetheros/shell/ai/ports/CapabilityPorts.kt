package com.aetheros.shell.ai.ports

import com.aetheros.shell.common.Outcome

interface ResearchPort {
    suspend fun run(query: String): Outcome<String>
}

interface MediaPort {
    suspend fun generateImage(prompt: String): Outcome<String>
    suspend fun generateVideo(prompt: String): Outcome<String>
}

interface FilePort {
    suspend fun organizeDownloads(): Outcome<String>
    suspend fun findPhotos(query: String): Outcome<String>
    suspend fun summarizePdf(query: String): Outcome<String>
    suspend fun cleanStorage(): Outcome<String>
    suspend fun saveHomeLocation(address: String = ""): Outcome<String>
    suspend fun setLocationReminder(task: String): Outcome<String>
    suspend fun editPhoto(query: String): Outcome<String>
}

interface AccessibilityPort {
    suspend fun executeUiAction(action: String, target: String, text: String): Outcome<String>
}

