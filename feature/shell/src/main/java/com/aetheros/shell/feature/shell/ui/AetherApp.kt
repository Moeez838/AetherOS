package com.aetheros.shell.feature.shell.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aetheros.shell.feature.shell.vm.LauncherViewModel
import com.aetheros.shell.feature.shell.vm.ShellTab

@Composable
fun AetherApp(viewModel: LauncherViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val gradient = Brush.verticalGradient(
        listOf(
            MaterialTheme.colorScheme.surface,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
            MaterialTheme.colorScheme.surface
        )
    )
    if (!state.ownerEnrolled) {
        OwnerSetup(onEnroll = viewModel::enrollOwner)
        return
    }
    if (state.locked) {
        UnlockGate(onUnlock = viewModel::unlock)
        return
    }
    Scaffold(
        topBar = {
            AetherTopBar(
                knox = state.knoxNotes,
                onCompanion = viewModel::startCompanion
            )
        },
        bottomBar = {
            NavigationBar {
                ShellTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = state.tab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = {
                            Icon(
                                when (tab) {
                                    ShellTab.HOME -> Icons.Outlined.Apps
                                    ShellTab.COMMAND -> Icons.Outlined.Mic
                                    ShellTab.MEMORY -> Icons.Outlined.Memory
                                    ShellTab.PRIVACY -> Icons.Outlined.PrivacyTip
                                    ShellTab.SETTINGS -> Icons.Outlined.Settings
                                },
                                contentDescription = tab.name
                            )
                        },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .background(gradient)
                .padding(padding)
        ) {
            when (state.tab) {
                ShellTab.HOME -> HomePane(state, viewModel)
                ShellTab.COMMAND -> CommandPane(state, viewModel)
                ShellTab.MEMORY -> MemoryPane(state, viewModel)
                ShellTab.PRIVACY -> PrivacyPane(state, viewModel)
                ShellTab.SETTINGS -> SettingsPane(state, viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AetherTopBar(knox: String, onCompanion: () -> Unit) {
    TopAppBar(
        title = { Text("AetherOS") },
        actions = {
            IconButton(onClick = onCompanion) {
                Icon(Icons.Outlined.Shield, contentDescription = "Start companion service")
            }
        }
    )
}

@Composable
private fun OwnerSetup(onEnroll: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Enroll the device owner", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("All conversations, memory, and voiceprints stay encrypted on this phone. There is no AetherOS cloud account.")
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(name, { name = it }, label = { Text("Your name") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(pin, { pin = it }, label = { Text("Owner PIN (6–12 digits)") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Button(onClick = { onEnroll(name, pin) }, enabled = name.isNotBlank() && pin.length >= 6) {
            Text("Create owner profile")
        }
    }
}

@Composable
private fun UnlockGate(onUnlock: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Icon(Icons.Outlined.Lock, contentDescription = null)
        Text("Owner authentication required", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(pin, { pin = it }, label = { Text("PIN") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Button(onClick = { onUnlock(pin) }) { Text("Unlock") }
    }
}

@Composable
private fun HomePane(state: com.aetheros.shell.feature.shell.vm.ShellUiState, viewModel: LauncherViewModel) {
    var query by remember { mutableStateOf("") }
    val todayFormatted = java.text.SimpleDateFormat("EEEE, MMMM d", java.util.Locale.US).format(java.util.Date())
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        // Top Status / Agenda Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(todayFormatted, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    IconButton(onClick = {
                        viewModel.selectTab(com.aetheros.shell.feature.shell.vm.ShellTab.COMMAND)
                        viewModel.startTapToSpeak()
                    }) {
                        Icon(Icons.Outlined.Mic, contentDescription = "Quick Voice Trigger", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("Secure on-device AI active · Battery & Network stable", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Good to see you, ${state.ownerName.ifBlank { "owner" }}.", style = MaterialTheme.typography.titleLarge)
        Text("Ask AetherOS instead of hunting through menus.")
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("AI search, UI automation & commands") },
            trailingIcon = {
                TextButton(onClick = { viewModel.submitCommand(query); query = "" }) { Text("Go") }
            }
        )
        Spacer(Modifier.height(14.dp))
        Text("Pinned Apps & Launcher Dock", style = MaterialTheme.typography.titleMedium)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(92.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = Modifier.weight(1f, fill = true)
        ) {
            items(state.apps.filter { query.isBlank() || it.label.contains(query, true) }) { app ->
                Card(
                    modifier = Modifier
                        .padding(4.dp)
                        .clickable { viewModel.launchApp(app.packageName) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(app.label.take(16), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandPane(state: com.aetheros.shell.feature.shell.vm.ShellUiState, viewModel: LauncherViewModel) {
    var text by remember { mutableStateOf("") }
    Column(Modifier.padding(16.dp).fillMaxSize()) {
        Text("Command Center", style = MaterialTheme.typography.titleLarge)
        Text("Type or speak after “Hey Aether”. Commands run only if the owner voiceprint matches.")
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Command") })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Button(onClick = { viewModel.submitCommand(text); text = "" }) { Text("Run") }
            IconButton(onClick = viewModel::startTapToSpeak) {
                Icon(Icons.Outlined.Mic, contentDescription = "Tap to Speak", tint = MaterialTheme.colorScheme.primary)
            }
            TextButton(onClick = viewModel::startCompanion) { Text("Enable 24/7 companion") }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(state.transcript) { line ->
                Text(line, modifier = Modifier.padding(vertical = 6.dp))
            }
        }
    }
}

@Composable
private fun MemoryPane(state: com.aetheros.shell.feature.shell.vm.ShellUiState, viewModel: LauncherViewModel) {
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("general") }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("On-device memory", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(category, { category = it }, label = { Text("Category") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(key, { key = it }, label = { Text("Key") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value, { value = it }, label = { Text("Value") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { viewModel.addMemory(category, key, value); key = ""; value = "" }) { Text("Save memory") }
        LazyColumn(Modifier.weight(1f)) {
            items(state.memories) { item ->
                Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${item.category} · ${item.key}", style = MaterialTheme.typography.titleSmall)
                        Text(item.value)
                        TextButton(onClick = { viewModel.deleteMemory(item.id) }) { Text("Delete") }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyPane(state: com.aetheros.shell.feature.shell.vm.ShellUiState, viewModel: LauncherViewModel) {
    Column(Modifier.padding(16.dp)) {
        Text("Privacy dashboard", style = MaterialTheme.typography.titleLarge)
        Text("Data never leaves this phone except when you optionally call a provider with your own key.")
        Spacer(Modifier.height(12.dp))
        Text(state.knoxNotes)
        Spacer(Modifier.height(12.dp))
        Button(onClick = viewModel::exportData) { Text("Export my data") }
        Spacer(Modifier.height(8.dp))
        Button(onClick = viewModel::wipeLocalData) { Text("Delete memory, chats, and voiceprint") }
        Spacer(Modifier.height(8.dp))
        Button(onClick = viewModel::lockNow) { Text("Lock shell (owner only)") }
        if (state.exportPreview.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(state.exportPreview.take(2000))
        }
    }
}

@Composable
private fun SettingsPane(state: com.aetheros.shell.feature.shell.vm.ShellUiState, viewModel: LauncherViewModel) {
    var llm by remember { mutableStateOf(state.llmKeyMasked) }
    var tts by remember { mutableStateOf("") }
    var voice by remember { mutableStateOf("alloy") }
    var videoUrl by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Providers (optional)", style = MaterialTheme.typography.titleLarge)
        Text("Keys are stored in EncryptedSharedPreferences. Leave blank to stay fully local.")
        OutlinedTextField(llm, { llm = it }, label = { Text("OpenAI-compatible API key") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(tts, { tts = it }, label = { Text("TTS API key (OpenAI or ElevenLabs)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(voice, { voice = it }, label = { Text("TTS voice id") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(videoUrl, { videoUrl = it }, label = { Text("Video provider URL") }, modifier = Modifier.fillMaxWidth())
        Row {
            FilterChip(selected = state.ttsProvider == "ANDROID", onClick = { viewModel.setTtsProvider("ANDROID") }, label = { Text("Android TTS") })
            FilterChip(selected = state.ttsProvider == "OPENAI", onClick = { viewModel.setTtsProvider("OPENAI") }, label = { Text("OpenAI") })
            FilterChip(selected = state.ttsProvider == "ELEVENLABS", onClick = { viewModel.setTtsProvider("ELEVENLABS") }, label = { Text("ElevenLabs") })
        }
        Button(onClick = { viewModel.saveKeys(llm, tts, voice, videoUrl) }) { Text("Save keys") }
        Spacer(Modifier.height(16.dp))
        Button(onClick = viewModel::enrollVoice) { Text("Enroll owner voiceprint (3 phrases)") }
        Text(state.statusMessage)
    }
}
