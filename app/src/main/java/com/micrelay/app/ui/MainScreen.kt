@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.micrelay.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.micrelay.app.audio.AudioSettings
import com.micrelay.app.audio.BufferProfile
import com.micrelay.app.audio.RelayState
import com.micrelay.app.bluetooth.OutputDevice
import com.micrelay.app.bluetooth.OutputRoute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MicRelayViewModel, hasMicPermission: Boolean, onRequestPermission: () -> Unit) {
    val relayState by viewModel.relayState.collectAsState()
    val level by viewModel.level.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val selectedRoute by viewModel.selectedRoute.collectAsState()
    val settings by viewModel.settings.collectAsState()

    var showSettings by remember { mutableStateOf(false) }

    Scaffold(topBar = { TopAppBar(title = { Text("MicRelay") }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            StatusBadge(relayState, devices, selectedRoute)

            LevelMeter(level = level)

            StartStopButton(
                relayState = relayState,
                enabled = hasMicPermission,
                onClick = {
                    if (!hasMicPermission) onRequestPermission() else viewModel.toggleRelay()
                }
            )

            if (!hasMicPermission) {
                Text(
                    "Microphone permission is required to start streaming.",
                    color = MaterialTheme.colorScheme.error
                )
            }

            Divider()

            Text("Output device", style = MaterialTheme.typography.titleMedium)
            DevicePicker(
                devices = devices,
                selected = selectedRoute,
                onSelect = viewModel::selectRoute
            )

            if (devices.none { it.route == OutputRoute.BLUETOOTH_A2DP || it.route == OutputRoute.BLUETOOTH_SCO }) {
                AssistChip(
                    onClick = { viewModel.refreshDevices() },
                    label = { Text("No Bluetooth speaker found — tap to re-scan") }
                )
            }

            TextButton(onClick = { showSettings = true }) {
                Text("Audio settings")
            }
        }
    }

    if (showSettings) {
        SettingsSheet(
            settings = settings,
            onDismiss = { showSettings = false },
            onApply = {
                viewModel.updateSettings(it)
                showSettings = false
            }
        )
    }
}

@Composable
private fun StatusBadge(state: RelayState, devices: List<OutputDevice>, selectedRoute: OutputRoute?) {
    val (text, color) = when (state) {
        is RelayState.Idle -> "Idle" to MaterialTheme.colorScheme.surfaceVariant
        is RelayState.Listening -> {
            val deviceName = devices.firstOrNull { it.route == selectedRoute }?.name ?: "output device"
            "Streaming to $deviceName" to MaterialTheme.colorScheme.primaryContainer
        }
        is RelayState.Error -> "Error: ${state.message}" to MaterialTheme.colorScheme.errorContainer
    }
    Surface(shape = RoundedCornerShape(50), color = color) {
        Text(text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
}

@Composable
private fun LevelMeter(level: Float) {
    val animated by animateFloatAsState(targetValue = level, label = "vu")
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction = animated.coerceIn(0f, 1f))
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
        )
    }
}

@Composable
private fun StartStopButton(relayState: RelayState, enabled: Boolean, onClick: () -> Unit) {
    val listening = relayState is RelayState.Listening
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(96.dp),
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        )
    ) {
        Icon(Icons.Filled.Mic, contentDescription = if (listening) "Stop" else "Start", modifier = Modifier.size(40.dp))
    }
}

@Composable
private fun DevicePicker(devices: List<OutputDevice>, selected: OutputRoute?, onSelect: (OutputRoute) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        devices.forEach { device ->
            val icon = when (device.route) {
                OutputRoute.BLUETOOTH_SCO, OutputRoute.BLUETOOTH_A2DP -> Icons.Filled.BluetoothAudio
                OutputRoute.WIRED -> Icons.Filled.Headphones
                OutputRoute.PHONE_SPEAKER -> Icons.Filled.Speaker
                else -> Icons.Filled.Bluetooth
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (device.route == selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        RoundedCornerShape(12.dp)
                    )
                    .padding(12.dp)
                    .clickable { onSelect(device.route) }
            ) {
                Icon(icon, contentDescription = null)
                Text(device.name)
            }
        }
    }
}

@Composable
private fun SettingsSheet(settings: AudioSettings, onDismiss: () -> Unit, onApply: (AudioSettings) -> Unit) {
    var stereo by remember { mutableStateOf(settings.stereo) }
    var echo by remember { mutableStateOf(settings.echoCancellation) }
    var noise by remember { mutableStateOf(settings.noiseSuppression) }
    var noiseGate by remember { mutableStateOf(settings.noiseGateEnabled) }
    var profile by remember { mutableStateOf(settings.bufferProfile) }
    var sampleRate by remember { mutableStateOf(settings.sampleRateHz) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Audio settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingSwitch("Stereo (mono recommended for lowest latency)", stereo) { stereo = it }
                SettingSwitch("Echo cancellation", echo) { echo = it }
                SettingSwitch("Noise suppression", noise) { noise = it }
                SettingSwitch("Noise gate (mute background hiss when quiet)", noiseGate) { noiseGate = it }

                Text("Buffer profile", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BufferProfile.values().forEach { p ->
                        FilterChip(
                            selected = profile == p,
                            onClick = { profile = p },
                            label = { Text(p.name.replace('_', ' ')) }
                        )
                    }
                }

                Text("Sample rate", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(16000, 44100).forEach { rate ->
                        FilterChip(
                            selected = sampleRate == rate,
                            onClick = { sampleRate = rate },
                            label = { Text("$rate Hz") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onApply(
                    AudioSettings(
                        sampleRateHz = sampleRate,
                        stereo = stereo,
                        echoCancellation = echo,
                        noiseSuppression = noise,
                        noiseGateEnabled = noiseGate,
                        bufferProfile = profile
                    )
                )
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

