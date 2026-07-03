package com.micrelay.app.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.micrelay.app.audio.AudioSettings
import com.micrelay.app.audio.RelayState
import com.micrelay.app.bluetooth.OutputDevice
import com.micrelay.app.bluetooth.OutputRoute
import com.micrelay.app.service.AudioRelayService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class MicRelayViewModel(app: Application) : AndroidViewModel(app) {

    private var service: AudioRelayService? = null
    private var bound = false

    private val _relayState = MutableStateFlow<RelayState>(RelayState.Idle)
    val relayState: StateFlow<RelayState> = _relayState

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level

    private val _devices = MutableStateFlow<List<OutputDevice>>(emptyList())
    val devices: StateFlow<List<OutputDevice>> = _devices

    private val _selectedRoute = MutableStateFlow<OutputRoute?>(null)
    val selectedRoute: StateFlow<OutputRoute?> = _selectedRoute

    private val _settings = MutableStateFlow(AudioSettings())
    val settings: StateFlow<AudioSettings> = _settings

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val svc = (binder as AudioRelayService.LocalBinder).getService()
            service = svc
            bound = true
            viewModelScope.launch { svc.state.collect { _relayState.value = it } }
            viewModelScope.launch { svc.levelRms.collect { _level.value = it } }
            viewModelScope.launch { svc.availableDevices.collect { _devices.value = it } }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bound = false
        }
    }

    fun bindService() {
        val context = getApplication<Application>()
        val intent = Intent(context, AudioRelayService::class.java)
        ContextCompat.startForegroundService(context, intent)
        context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
    }

    fun unbindService() {
        if (bound) {
            getApplication<Application>().unbindService(connection)
            bound = false
        }
    }

    fun selectRoute(route: OutputRoute) {
        _selectedRoute.value = route
    }

    fun refreshDevices() {
        service?.refreshDevices()
    }

    fun updateSettings(newSettings: AudioSettings) {
        _settings.value = newSettings
    }

    fun toggleRelay() {
        val svc = service ?: return
        if (_relayState.value is RelayState.Listening) {
            svc.stopRelay()
        } else {
            svc.startRelay(_settings.value, _selectedRoute.value)
        }
    }
}
