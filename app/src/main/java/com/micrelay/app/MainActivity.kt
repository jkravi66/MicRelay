package com.micrelay.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.micrelay.app.ui.MainScreen
import com.micrelay.app.ui.MicRelayViewModel
import com.micrelay.app.ui.theme.MicRelayTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MicRelayViewModel by viewModels()

    private var hasMicPermission by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMicPermission = results[Manifest.permission.RECORD_AUDIO] == true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        hasMicPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        // Request every permission the app needs up front, not just RECORD_AUDIO.
        // Bluetooth device queries silently return an empty list on API 31+ if
        // BLUETOOTH_CONNECT was never granted, which otherwise looks like "no
        // speaker found" even when one is connected.
        requestPermissions()

        setContent {
            MicRelayTheme {
                MainScreen(
                    viewModel = viewModel,
                    hasMicPermission = hasMicPermission,
                    onRequestPermission = { requestPermissions() }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.bindService()
    }

    override fun onStop() {
        viewModel.unbindService()
        super.onStop()
    }

    private fun requestPermissions() {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }
}
