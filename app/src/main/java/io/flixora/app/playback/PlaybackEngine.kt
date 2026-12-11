package io.flixora.app.playback

import io.flixora.app.domain.model.PlaybackMode
import io.flixora.app.domain.model.PlaybackTarget
import io.flixora.app.domain.model.SubtitleTrack

/** One selectable video track / quality. */
data class QualityOption(val id: String, val label: String, val height: Int)

/** One selectable audio or text track. */
data class TrackOption(
    val id: String,
    val label: String,
    val language: String? = null,
    val isExternalSubtitle: Boolean = false,
)

/** Live player state the overlay renders. */
data class PlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val qualities: List<QualityOption> = emptyList(),
    val currentQualityId: String? = null,
    val audioTracks: List<TrackOption> = emptyList(),
    val currentAudioId: String? = null,
    val textTracks: List<TrackOption> = emptyList(),
    val currentTextId: String? = null,
    val error: String? = null,
) {
    val fraction: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}

/**
 * Abstraction the approved player UI talks to.
 *
 * Two implementations exist:
 *  - [io.flixora.app.playback.NativePlayerEngine] — Media3 ExoPlayer, used for
 *    HLS / DASH / MP4 sources;
 *  - [io.flixora.app.playback.EmbeddedPlayerEngine] — a hardened WebView used
 *    only when an authorised provider supplies an embed page.
 *
 * The UI never learns which one is running, and never sends a JS snippet
 * directly: [seek], [setQuality], [setAudioTrack] etc. are the whole contract.
 */
interface PlaybackEngine {
    val state: PlaybackState
    fun attach(listener: (PlaybackState) -> Unit)
    fun load(target: PlaybackTarget)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun setSpeed(speed: Float)
    fun setQuality(qualityId: String?)
    fun setAudioTrack(trackId: String?)
    fun setSubtitleTrack(trackId: String?)
    fun addExternalSubtitles(tracks: List<SubtitleTrack>)
    val mode: PlaybackMode
    fun release()
}

/** Where playback is going and whether the app can control it natively. */
data class PreparedPlayback(
    val target: PlaybackTarget,
    val canControlNatively: Boolean,
)
