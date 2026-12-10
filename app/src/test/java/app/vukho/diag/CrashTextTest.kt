package app.vukho.diag

import org.junit.Assert.assertTrue
import org.junit.Test

class CrashTextTest {
    @Test
    fun formatIncludesThreadAndStack() {
        val text = CrashText.format("capture", IllegalStateException("projection stopped"))
        assertTrue(text.contains("thread: capture"))
        assertTrue(text.contains("IllegalStateException"))
        assertTrue(text.contains("projection stopped"))
    }

    @Test
    fun userMessageIsReadable() {
        val projection = CrashText.userMessage(SecurityException("Media projection requires a foreground service"))
        assertTrue(projection.contains("захват"))
        val mic = CrashText.userMessage(SecurityException("RECORD_AUDIO"))
        assertTrue(mic.contains("микрофон"))
    }
}
