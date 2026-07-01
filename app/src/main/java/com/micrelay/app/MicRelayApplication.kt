package com.micrelay.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class MicRelayApplication : Application() {

    companion object {
        const val CHANNEL_ID = "mic_relay_channel"
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MicRelay live status",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows when MicRelay is actively streaming audio"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }
}
