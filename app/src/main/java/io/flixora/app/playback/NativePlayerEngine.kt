package io.flixora.app.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import io.flixora.app.domain.model.PlaybackMode
import io.flixora.app.domain.model.PlaybackTarget
import io.flixora.app.domain.model.SubtitleTrack
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Native playback: AndroidX Media3 ExoPlayer.
 *
 * The approved player UI is untouched — it renders its own controls and only
 * calls the [PlaybackEngine] contract. This class owns everything the task
 * lists for the native path: HLS/DASH/MP4, adaptive + manual quality, audio
 * track selection, embedded and external subtitles, speed, buffering/error
 * reporting and reliable resource release.
 */
@UnstableApi
class NativePlayerEngine(
    private val context: Context,
    private val onState: (PlaybackState) -> Unit,
) : PlaybackEngine {

    override val mode: PlaybackMode = PlaybackMode.NATIVE_HLS

    override val state: PlaybackState get() = internalState

    private var internalState = PlaybackState()
    private var listener: ((PlaybackState) -> Unit)? = onState

    /** Exposed so the Compose layer can host it in an AndroidView. */
    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setLoadControl(
            DefaultLoadControl.Builder()
                // Small buffers: low-end devices and short-lived sessions.
                .setBufferDurationsMs(
                    /* minBufferMs = */ 15_000,
                    /* maxBufferMs = */ 50_000,
                    /* bufferForPlaybackMs = */ 2_500,
                    /* bufferForPlaybackAfterRebufferMs = */ 5_000,
                )
                .build(),
        )
        .setHandleAudioBecomingNoisy(true)   // pause on headphone unplug
        .setWakeMode(C.WAKE_MODE_NETWORK)    // keep the screen/session sane during playback
        .build()

    private val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(io.flixora.app.core.config.AppConfig.USER_AGENT)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(20_000)
        .setAllowCrossProtocolRedirects(false)

    private val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

    private var overrideHeaders: Map<String, String> = emptyMap()

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                internalState = internalState.copy(isBuffering = playbackState == Player.STATE_BUFFERING)
                emit()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                internalState = internalState.copy(isPlaying = isPlaying)
                emit()
            }

            override fun onTracksChanged(tracks: Tracks) {
                internalState = internalState.copy(
                    qualities = collectQualities(tracks),
                    audioTracks = collectAudio(tracks),
                    textTracks = collectText(tracks),
                )
                emit()
            }

            override fun onPlayerError(error: PlaybackException) {
                internalState = internalState.copy(error = describe(error), isBuffering = false)
                emit()
            }
        })
    }

    override fun attach(listener: (PlaybackState) -> Unit) {
        this.listener = listener
        listener(internalState)
    }

    override fun load(target: PlaybackTarget) {
        overrideHeaders = target.headers
        val item = MediaItem.Builder()
            .setUri(target.url)
            .setMimeType(mimeFor(target.mode))
            .build()
        player.setMediaSource(buildSource(target, item))
        player.prepare()
        player.playWhenReady = true
        internalState = internalState.copy(error = null, isBuffering = true)
        emit()
    }

    private fun buildSource(target: PlaybackTarget, item: MediaItem): MediaSource {
        val factory = if (overrideHeaders.isEmpty()) dataSourceFactory else {
            DefaultDataSource.Factory(
                context,
                DefaultHttpDataSource.Factory()
                    .setUserAgent(io.flixora.app.core.config.AppConfig.USER_AGENT)
                    .setDefaultRequestProperties(overrideHeaders),
            )
        }
        return when (target.mode) {
            PlaybackMode.NATIVE_HLS -> HlsMediaSource.Factory(factory).createMediaSource(item)
            PlaybackMode.NATIVE_DASH -> DashMediaSource.Factory(factory).createMediaSource(item)
            else -> ProgressiveMediaSource.Factory(factory, DefaultExtractorsFactory())
                .createMediaSource(item)
        }
    }

    private fun mimeFor(mode: PlaybackMode): String? = when (mode) {
        PlaybackMode.NATIVE_HLS -> androidx.media3.common.MimeTypes.APPLICATION_M3U8
        PlaybackMode.NATIVE_DASH -> androidx.media3.common.MimeTypes.APPLICATION_MPD
        PlaybackMode.NATIVE_MP4 -> androidx.media3.common.MimeTypes.VIDEO_MP4
        PlaybackMode.EMBEDDED_WEB -> null
    }

    /* ---------------------------------------------------------- transport */

    override fun play() { player.play() }
    override fun pause() { player.pause() }
    override fun seekTo(positionMs: Long) { player.seekTo(positionMs.coerceAtLeast(0L)) }
    override fun seekBy(deltaMs: Long) = seekTo(player.currentPosition + deltaMs)

    override fun setSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
        internalState = internalState.copy(speed = speed)
        emit()
    }

    override fun setQuality(qualityId: String?) {
        if (qualityId == null) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                .build()
            internalState = internalState.copy(currentQualityId = null)
            emit()
            return
        }
        val height = qualityId.substringAfter("h").toIntOrNull() ?: return
        // Cap the height instead of hard-pinning a group: keeps ABR working
        // within the selected ceiling, which survives playlist refreshes.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setMaxVideoSize(Int.MAX_VALUE, height)
            .build()
        internalState = internalState.copy(currentQualityId = qualityId)
        emit()
    }

    override fun setAudioTrack(trackId: String?) {
        val tracks = player.currentTracks
        if (trackId == null) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO).build()
            return
        }
        val group = findGroup(tracks, C.TRACK_TYPE_AUDIO, trackId) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
        internalState = internalState.copy(currentAudioId = trackId)
        emit()
    }

    override fun setSubtitleTrack(trackId: String?) {
        if (trackId == null) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            internalState = internalState.copy(currentTextId = null)
            emit()
            return
        }
        externalSubtitleIds[trackId]?.let { mediaItem ->
            // External subtitle: sideload it as an extra media item on the same
            // timeline so the renderer picks it up without touching the stream.
            player.addMediaItem(mediaItem)
            internalState = internalState.copy(currentTextId = trackId)
            emit()
            return
        }
        val group = findGroup(player.currentTracks, C.TRACK_TYPE_TEXT, trackId) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
        internalState = internalState.copy(currentTextId = trackId)
        emit()
    }

    /* --------------------------------------------------- external subtitles */

    private val externalSubtitleIds = LinkedHashMap<String, MediaItem>()

    /**
     * Downloads a subtitle file and converts it to WebVTT, then registers it as
     * a text track. Failures are swallowed: subtitles must never stop
     * playback, and the UI simply keeps showing the tracks that do work.
     */
    override fun addExternalSubtitles(tracks: List<SubtitleTrack>) {
        tracks.forEach { track ->
            val url = track.url ?: return@forEach
            val cached = SubtitleCache.get(context, url) ?: run {
                val body = runCatching { download(url) }.getOrNull() ?: return@forEach
                val vtt = SubtitleConverter.toWebVtt(body, track.format)
                SubtitleCache.put(context, url, vtt)
                vtt
            }
            val file = SubtitleCache.fileFor(context, url)
            runCatching { file.writeText(cached) }
            externalSubtitleIds[track.id] = MediaItem.Builder()
                .setUri(android.net.Uri.fromFile(file))
                .setMimeType(androidx.media3.common.MimeTypes.TEXT_VTT)
                .setMediaId(track.id)
                .setSubtitleConfigurations(
                    listOf(
                        MediaItem.SubtitleConfiguration.Builder(android.net.Uri.fromFile(file))
                            .setMimeType(androidx.media3.common.MimeTypes.TEXT_VTT)
                            .setLanguage(track.language)
                            .setLabel(track.label)
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build(),
                    ),
                )
                .build()
            internalState = internalState.copy(
                textTracks = internalState.textTracks + TrackOption(
                    id = track.id,
                    label = track.label,
                    language = track.language,
                    isExternalSubtitle = true,
                ),
            )
        }
        emit()
    }

    private fun download(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", io.flixora.app.core.config.AppConfig.USER_AGENT)
        }
        return try {
            val input = connection.inputStream
            val out = ByteArrayOutputStream()
            input.copyTo(out)
            out.toString("UTF-8")
        } finally {
            connection.disconnect()
        }
    }

    /* ------------------------------------------------------------- helpers */

    private fun findGroup(tracks: Tracks, type: Int, id: String): Tracks.Group? {
        tracks.groups.forEach { group ->
            if (group.type != type) return@forEach
            for (i in 0 until group.length) {
                if (trackKey(group, i) == id) return group
            }
        }
        return null
    }

    private fun trackKey(group: Tracks.Group, index: Int): String {
        val format = group.getTrackFormat(index)
        return "${group.mediaTrackGroup.id}#$index#${format.language.orEmpty()}#${format.height}"
    }

    private fun collectQualities(tracks: Tracks): List<QualityOption> {
        val seen = LinkedHashMap<Int, QualityOption>()
        tracks.groups.forEach { group ->
            if (group.type != C.TRACK_TYPE_VIDEO) return@forEach
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val height = format.height
                if (height <= 0) continue
                if (!seen.containsKey(height)) {
                    seen[height] = QualityOption(
                        id = trackKey(group, i),
                        label = "${height}p",
                        height = height,
                    )
                }
            }
        }
        return seen.values.sortedByDescending { it.height }
    }

    private fun collectAudio(tracks: Tracks): List<TrackOption> {
        val out = ArrayList<TrackOption>()
        tracks.groups.forEach { group ->
            if (group.type != C.TRACK_TYPE_AUDIO) return@forEach
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                out.add(
                    TrackOption(
                        id = trackKey(group, i),
                        label = format.label
                            ?: format.language?.let { languageName(it) }
                            ?: "Track ${out.size + 1}",
                        language = format.language,
                    ),
                )
            }
        }
        return out
    }

    private fun collectText(tracks: Tracks): List<TrackOption> {
        val out = ArrayList<TrackOption>()
        tracks.groups.forEach { group ->
            if (group.type != C.TRACK_TYPE_TEXT) return@forEach
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                out.add(
                    TrackOption(
                        id = trackKey(group, i),
                        label = format.label ?: format.language?.let { languageName(it) } ?: "Subtitles",
                        language = format.language,
                    ),
                )
            }
        }
        return out
    }

    private fun languageName(code: String): String = runCatching {
        java.util.Locale.forLanguageTag(code).getDisplayLanguage(java.util.Locale.getDefault())
            .ifBlank { code.uppercase() }
    }.getOrDefault(code.uppercase())

    private fun describe(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            "Network problem. Check your connection and try again."
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            "The source is no longer available."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED ->
            "This device can't decode this stream."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
            "The stream format isn't supported."
        else -> "Playback failed. Try another source."
    }

    private fun emit() {
        // Position is polled by the UI (a 250 ms tick) rather than pushed from a
        // handler thread, so Compose decides how often to recompose.
        listener?.invoke(internalState.copy(positionMs = player.currentPosition, durationMs = player.duration.coerceAtLeast(0)))
    }

    /** Called by the UI ticker so position/duration stay fresh without a thread. */
    fun tick() {
        if (player.playbackState == Player.STATE_READY) emit()
    }

    override fun release() {
        listener = null
        runCatching {
            player.stop()
            player.clearMediaItems()
            player.release()
        }
        SubtitleCache.clear(context)
    }
}
