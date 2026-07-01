package com.micrelay.app.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.micrelay.app.MainActivity
import com.micrelay.app.MicRelayApplication
import com.micrelay.app.audio.AudioRelayEngine
import com.micrelay.app.audio.AudioSettings
import com.micrelay.app.audio.RelayState
import com.micrelay.app.bluetooth.BluetoothRouteMonitor
import com.micrelay.app.bluetooth.OutputDevice
import com.micrelay.app.bluetooth.OutputRoute
import kotlinx.coroutines.flow.StateFlow

/**
 * Owns the AudioRecord/AudioTrack pipeline and the Bluetooth route monitor so
 * the relay keeps running even if the user locks the screen or leaves the
 * app. A persistent notification is required by Android for any foreground
 * service using the microphone (FOREGROUND_SERVICE_MICROPHONE, API 34+).
 */
class AudioRelayService : Service() {

    companion object {
        const val ACTION_STOP = "com.micrelay.app.action.STOP"
        const val NOTIFICATION_ID = 42
    }

    private val binder = LocalBinder()

    inner class LocalBinder : Binder() {
        fun getService(): AudioRelayService = this@AudioRelayService
    }

    private lateinit var audioManager: AudioManager
    private lateinit var engine: AudioRelayEngine
    private lateinit var routeMonitor: BluetoothRouteMonitor

    val state: StateFlow<RelayState> get() = engine.state
    val levelRms: StateFlow<Float> get() = engine.levelRms
    val availableDevices: StateFlow<List<OutputDevice>> get() = routeMonitor.availableDevices
    val scoConnected: StateFlow<Boolean> get() = routeMonitor.scoConnected

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        engine = AudioRelayEngine(audioManager)
        routeMonitor = BluetoothRouteMonitor(this, audioManager)
        routeMonitor.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopRelay()
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification("Idle"))
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    fun startRelay(settings: AudioSettings, preferredRoute: OutputRoute?) {
        applyPreferredRoute(preferredRoute)
        engine.start(settings)
        updateNotification("Streaming")
    }

    fun stopRelay() {
        engine.stop()
        if (audioManager.isBluetoothScoOn) {
            audioManager.stopBluetoothSco()
            audioManager.isBluetoothScoOn = false
        }
        updateNotification("Idle")
    }

    /**
     * Selects the output route before starting playback. SCO is used for the
     * classic phone-call audio path (lower latency, lower quality). A2DP /
     * default routing is left to the system, which will pick the connected
     * Bluetooth speaker automatically once AudioTrack starts playing with a
     * VOICE_COMMUNICATION/MEDIA usage attribute.
     */
    private fun applyPreferredRoute(route: OutputRoute?) {
        when (route) {
            OutputRoute.BLUETOOTH_SCO -> {
                audioManager.startBluetoothSco()
                audioManager.isBluetoothScoOn = true
            }
            else -> {
                if (audioManager.isBluetoothScoOn) {
                    audioManager.stopBluetoothSco()
                    audioManager.isBluetoothScoOn = false
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val a2dp = routeMonitor.availableDevices.value
                        .firstOrNull { it.route == OutputRoute.BLUETOOTH_A2DP }
                        ?.deviceInfo
                    if (a2dp != null) {
                        audioManager.setCommunicationDevice(a2dp)
                    }
                }
            }
        }
    }

    private fun buildNotification(status: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 0,
            Intent(this, AudioRelayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, MicRelayApplication.CHANNEL_ID)
            .setContentTitle("MicRelay")
            .setContentText("Status: $status")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(status: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(status))
    }

    override fun onDestroy() {
        routeMonitor.stop()
        engine.stop()
        super.onDestroy()
    }
}
