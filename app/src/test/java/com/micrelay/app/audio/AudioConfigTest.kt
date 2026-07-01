package com.micrelay.app.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioConfigTest {

    @Test
    fun `safeMultiply scales a valid min buffer size by the profile multiplier`() {
        assertEquals(2048, BufferSizeCalculator.safeMultiply(1024, BufferProfile.BALANCED.multiplier))
        assertEquals(1024, BufferSizeCalculator.safeMultiply(1024, BufferProfile.LOW_LATENCY.multiplier))
        assertEquals(4096, BufferSizeCalculator.safeMultiply(1024, BufferProfile.STABLE.multiplier))
    }

    @Test
    fun `safeMultiply passes through Android error codes unchanged`() {
        // AudioRecord.ERROR_BAD_VALUE == -2, AudioRecord.ERROR == -1
        assertEquals(-2, BufferSizeCalculator.safeMultiply(-2, BufferProfile.STABLE.multiplier))
        assertEquals(-1, BufferSizeCalculator.safeMultiply(-1, BufferProfile.BALANCED.multiplier))
    }

    @Test
    fun `audio settings default to mono 16kHz balanced profile`() {
        val settings = AudioSettings()
        assertEquals(16000, settings.sampleRateHz)
        assertEquals(false, settings.stereo)
        assertEquals(BufferProfile.BALANCED, settings.bufferProfile)
    }
}
