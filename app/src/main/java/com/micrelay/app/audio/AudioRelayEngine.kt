package com.micrelay.app.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.sqrt

sealed class RelayState {
    data object Idle : RelayState()
    data object Listening : RelayState()
    data class Error(val message: String) : RelayState()
}

/**
 * Reads raw PCM from the microphone and writes it straight back out through
 * AudioTrack, which the system routes to whatever output device is currently
 * active (Bluetooth SCO, A2DP, wired, or the phone speaker as a fallback).
 * Capture and playback both live on a single background coroutine loop to
 * keep the pipe as short as possible.
 */
class AudioRelayEngine(private val audioManager: AudioManager) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var relayJob: Job? = null

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var agc: AutomaticGainControl? = null

    private val _state = MutableStateFlow<RelayState>(RelayState.Idle)
    val state: StateFlow<RelayState> = _state

    private val _levelRms = MutableStateFlow(0f) // 0f..1f, for the VU meter
    val levelRms: StateFlow<Float> = _levelRms

    @SuppressLint("MissingPermission") // caller is responsible for the RECORD_AUDIO permission check
    fun start(settings: AudioSettings) {
        if (relayJob?.isActive == true) return

        val recordBufSize = BufferSizeCalculator.recordBufferSize(
            settings.sampleRateHz, settings.channelInConfig, settings.bufferProfile
        )
        val trackBufSize = BufferSizeCalculator.trackBufferSize(
            settings.sampleRateHz, settings.channelOutConfig, settings.bufferProfile
        )

        if (recordBufSize <= 0 || trackBufSize <= 0) {
            _state.value = RelayState.Error("Device does not support the requested audio format")
            return
        }

        try {
            val record = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                settings.sampleRateHz,
                settings.channelInConfig,
                AudioFormat.ENCODING_PCM_16BIT,
                recordBufSize
            )

            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                _state.value = RelayState.Error("Failed to initialize microphone")
                return
            }

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(settings.sampleRateHz)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(settings.channelOutConfig)
                        .build()
                )
                .setBufferSizeInBytes(trackBufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (settings.echoCancellation && AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true }
            }
            if (settings.noiseSuppression && NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true }
            }
            if (settings.noiseSuppression && AutomaticGainControl.isAvailable()) {
                agc = AutomaticGainControl.create(record.audioSessionId)?.apply { enabled = true }
            }

            audioRecord = record
            audioTrack = track

            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                record.release()
                track.release()
                _state.value = RelayState.Error("Microphone did not start recording (recordingState=${record.recordingState})")
                return
            }
            track.play()
            _state.value = RelayState.Listening

            relayJob = scope.launch {
                val buffer = ShortArray(recordBufSize / 2)
                var loopCount = 0
                // Below this normalized RMS level (~2% of full scale) we treat the
                // input as background noise / room hiss rather than speech, and
                // send silence instead of forwarding it. This is the main lever
                // for cutting the "constant noise" you hear when nobody's talking,
                // and it also breaks the feedback loop during silence instead of
                // letting low-level noise circulate and build up.
                val noiseGateThreshold = 0.02f

                try {
                    while (isActive) {
                        val read = record.read(buffer, 0, buffer.size)
                        if (read > 0) {
                            val level = computeRms(buffer, read)
                            _levelRms.value = level

                            if (settings.noiseGateEnabled && level < noiseGateThreshold) {
                                // Gate closed: write silence instead of the noisy buffer.
                                track.write(ShortArray(read), 0, read)
                            } else {
                                track.write(buffer, 0, read)
                            }

                            loopCount++
                            if (loopCount % 100 == 0) {
                                Log.d("AudioRelayEngine", "read=$read level=$level")
                            }
                        } else if (read < 0) {
                            Log.e("AudioRelayEngine", "AudioRecord.read() returned error code $read")
                        }
                    }
                } catch (t: Throwable) {
                    _state.value = RelayState.Error(t.message ?: "Audio pipeline error")
                }
            }
        } catch (se: SecurityException) {
            _state.value = RelayState.Error("Microphone permission not granted")
        } catch (e: Exception) {
            _state.value = RelayState.Error(e.message ?: "Unable to start audio relay")
        }
    }

    fun stop() {
        scope.launch {
            relayJob?.cancelAndJoin()
            relayJob = null

            audioRecord?.let {
                runCatching { it.stop() }
                it.release()
            }
            audioRecord = null

            audioTrack?.let {
                runCatching { it.stop() }
                it.release()
            }
            audioTrack = null

            echoCanceler?.release(); echoCanceler = null
            noiseSuppressor?.release(); noiseSuppressor = null
            agc?.release(); agc = null

            _levelRms.value = 0f
            _state.value = RelayState.Idle
        }
    }

    private fun computeRms(buffer: ShortArray, readCount: Int): Float {
        var sum = 0.0
        for (i in 0 until readCount) {
            val sample = buffer[i].toDouble()
            sum += sample * sample
        }
        val rms = sqrt(sum / readCount)
        // Normalize against 16-bit PCM full scale, clamp to [0,1]
        return (rms / Short.MAX_VALUE).toFloat().coerceIn(0f, 1f)
    }
}
