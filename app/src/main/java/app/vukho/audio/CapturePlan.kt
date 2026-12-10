package app.vukho.audio

data class CaptureCandidate(val sampleRate: Int, val channels: Int)

/**
 * App audio is captured in stereo: dialogue sits in the centre and music is
 * spread wide, which is what lets SpeechFocus tell them apart. 16 kHz first so
 * the system does the resampling; 48/44.1 kHz go through ToSpeechRate.
 * The microphone has no useful stereo image, so it stays mono.
 */
object CapturePlan {
    val playback: List<CaptureCandidate> = listOf(
        CaptureCandidate(16_000, 2),
        CaptureCandidate(48_000, 2),
        CaptureCandidate(44_100, 2),
        CaptureCandidate(16_000, 1),
        CaptureCandidate(48_000, 1),
        CaptureCandidate(44_100, 1),
    )

    val microphone: List<CaptureCandidate> = listOf(
        CaptureCandidate(16_000, 1),
        CaptureCandidate(48_000, 1),
        CaptureCandidate(44_100, 1),
    )

    fun select(candidates: List<CaptureCandidate>, supported: (CaptureCandidate) -> Boolean): CaptureCandidate? =
        candidates.firstOrNull(supported)
}
