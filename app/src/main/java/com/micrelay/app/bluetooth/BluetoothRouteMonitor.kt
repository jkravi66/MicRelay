package com.micrelay.app.bluetooth

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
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
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Android 13+ requires an explicit exported flag for context-registered
                // receivers, or registerReceiver throws a SecurityException at runtime.
                ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        } catch (e: Exception) {
            Log.e("BluetoothRouteMonitor", "Failed to register Bluetooth/audio state receiver", e)
        }
        refreshDevices()
    }

    fun stop() {
        runCatching { context.unregisterReceiver(receiver) }
    }

    fun refreshDevices() {
        try {
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            Log.d("BluetoothRouteMonitor", "getDevices returned ${outputs.size} outputs: ${outputs.map { it.type }}")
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
        } catch (e: SecurityException) {
            // Missing BLUETOOTH_CONNECT (API 31+) - the device list will stay empty until granted.
            Log.e("BluetoothRouteMonitor", "Missing permission to query audio devices", e)
        }
    }

    fun hasBluetoothOutput(): Boolean =
        _availableDevices.value.any { it.route == OutputRoute.BLUETOOTH_SCO || it.route == OutputRoute.BLUETOOTH_A2DP }
}
