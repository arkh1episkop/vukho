package app.vukho.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeAndCaptureTest {
    @Test
    fun fullVolumeDoesNotAttenuate() {
        assertFalse(VolumeScale.shouldAttenuate(1f))
        assertFalse(VolumeScale.shouldAttenuate(0.999f))
        assertEquals(10, VolumeScale.targetIndex(10, 15, 1f))
    }

    @Test
    fun scalesFromTheSavedLevel() {
        assertTrue(VolumeScale.shouldAttenuate(0.4f))
        assertEquals(4, VolumeScale.targetIndex(10, 15, 0.4f))
        assertEquals(0, VolumeScale.targetIndex(10, 15, 0f))
        assertEquals(8, VolumeScale.targetIndex(40, 15, 0.5f))
        assertEquals(15, VolumeScale.targetIndex(40, 15, 1f))
    }

    @Test
    fun lowVolumeNeverRoundsToSilence() {
        assertEquals(1, VolumeScale.targetIndex(3, 25, 0.1f))
        assertEquals(1, VolumeScale.targetIndex(1, 25, 0.4f))
        assertEquals(0, VolumeScale.targetIndex(3, 25, 0f))
        assertEquals(0, VolumeScale.targetIndex(0, 25, 0.4f))
    }

    @Test
    fun playbackPrefersStereoAndMicStaysMono() {
        assertEquals(CaptureCandidate(16_000, 2), CapturePlan.select(CapturePlan.playback) { true })
        assertEquals(
            CaptureCandidate(48_000, 2),
            CapturePlan.select(CapturePlan.playback) { it.sampleRate != 16_000 },
        )
        assertEquals(
            CaptureCandidate(16_000, 1),
            CapturePlan.select(CapturePlan.playback) { it.channels == 1 },
        )
        assertTrue(CapturePlan.microphone.all { it.channels == 1 })
        assertNull(CapturePlan.select(CapturePlan.playback) { false })
    }
}
