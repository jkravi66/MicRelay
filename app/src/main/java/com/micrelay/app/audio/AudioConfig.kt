package com.micrelay.app.audio

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack

/**
 * Buffer size presets. "Low latency" uses the minimum size the hardware reports,
 * accepting a higher risk of underruns/glitches. "Stable" doubles it to trade a
 * little latency for reliability. Bluetooth codec + transport latency (100-250ms
 * typical for SCO/A2DP) dominates over these differences, but on-device buffer
 * size still affects glitch/dropout risk.
 */
enum class BufferProfile(val multiplier: Int) {
    LOW_LATENCY(1),
    BALANCED(2),
    STABLE(4)
}

data class AudioSettings(
    val sampleRateHz: Int = 16000,
    val stereo: Boolean = false,
    val echoCancellation: Boolean = true,
    val noiseSuppression: Boolean = true,
    val noiseGateEnabled: Boolean = true,
    val bufferProfile: BufferProfile = BufferProfile.BALANCED
) {
    val channelInConfig: Int
        get() = if (stereo) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO

    val channelOutConfig: Int
        get() = if (stereo) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
}

/** Pure, unit-testable buffer size math kept separate from the Android audio classes. */
object BufferSizeCalculator {

    fun recordBufferSize(sampleRateHz: Int, channelInConfig: Int, profile: BufferProfile): Int {
        val minSize = AudioRecord.getMinBufferSize(
            sampleRateHz,
            channelInConfig,
            AudioFormat.ENCODING_PCM_16BIT
        )
        return safeMultiply(minSize, profile.multiplier)
    }

    fun trackBufferSize(sampleRateHz: Int, channelOutConfig: Int, profile: BufferProfile): Int {
        val minSize = AudioTrack.getMinBufferSize(
            sampleRateHz,
            channelOutConfig,
            AudioFormat.ENCODING_PCM_16BIT
        )
        return safeMultiply(minSize, profile.multiplier)
    }

    /** Exposed separately so it can be unit tested without touching the Android APIs. */
    fun safeMultiply(minSize: Int, multiplier: Int): Int {
        if (minSize <= 0) return minSize // ERROR_BAD_VALUE / ERROR, propagate as-is
        return minSize * multiplier
    }
}
