package com.micrelay.app.bluetooth

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class OutputRoute { BLUETOOTH_SCO, BLUETOOTH_A2DP, WIRED, PHONE_SPEAKER, UNKNOWN }

data class OutputDevice(
    val name: String,
    val route: OutputRoute,
    val deviceInfo: AudioDeviceInfo?
)

/**
 * Watches AudioManager for connected output devices and Bluetooth SCO state
 * changes, exposing them as a simple StateFlow the UI/ViewModel can observe.
 * This does NOT itself do any Bluetooth pairing/discovery - it only reflects
 * devices the user has already paired and connected via system Bluetooth
 * settings, which is all a routing app needs.
 */
class BluetoothRouteMonitor(
    private val context: Context,
    private val audioManager: AudioManager
) {
    private val _availableDevices = MutableStateFlow<List<OutputDevice>>(emptyList())
    val availableDevices: StateFlow<List<OutputDevice>> = _availableDevices

    private val _scoConnected = MutableStateFlow(false)
    val scoConnected: StateFlow<Boolean> = _scoConnected

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED -> {
                    val state = intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1)
                    _scoConnected.value = state == AudioManager.SCO_AUDIO_STATE_CONNECTED
                }
                Intent.ACTION_HEADSET_PLUG,
                "android.media.action.HDMI_AUDIO_PLUG" -> refreshDevices()
            }
            refreshDevices()
        }
    }

    fun start() {
        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        context.registerReceiver(receiver, filter)
        refreshDevices()
    }

    fun stop() {
        runCatching { context.unregisterReceiver(receiver) }
    }

    fun refreshDevices() {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val devices = outputs.mapNotNull { info ->
            val route = when (info.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> OutputRoute.BLUETOOTH_SCO
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> OutputRoute.BLUETOOTH_A2DP
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> OutputRoute.WIRED
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> OutputRoute.PHONE_SPEAKER
                else -> return@mapNotNull null
            }
            OutputDevice(
                name = info.productName?.toString()?.ifBlank { route.name } ?: route.name,
                route = route,
                deviceInfo = info
            )
        }
        _availableDevices.value = devices
    }

    fun hasBluetoothOutput(): Boolean =
        _availableDevices.value.any { it.route == OutputRoute.BLUETOOTH_SCO || it.route == OutputRoute.BLUETOOTH_A2DP }
}
