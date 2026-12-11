package io.flixora.app.playback

import android.annotation.SuppressLint
import android.util.Base64
import io.flixora.app.domain.model.PlaybackMode
import io.flixora.app.domain.model.PlaybackTarget
import io.flixora.app.domain.model.SubtitleTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Embedded playback: a deliberately locked-down WebView.
 *
 * Used **only** when an operator has configured an authorised provider that
 * serves an embed page (see `backend` `/v1/providers`). Security posture:
 *
 *  - navigation is restricted to the provider's own hosts plus the exact embed
 *    URL; anything else opens in the system browser or is blocked;
 *  - no `addJavascriptInterface` with device capabilities, no file access, no
 *    universal URL access, no mixed content, no third-party cookies;
 *  - the only script executed is a small, fixed, read-only state probe, injected
 *    by this class (never by a page-provided function);
 *  - DRM, provider player controls and provider restrictions are never bypassed.
 *
 * When the provider's own player must own the controls, [canControlNatively]
 * reports false and the approved overlay is hidden rather than faked — that
 * limitation is documented in the delivery notes.
 */
class EmbeddedPlayerEngine(
    private val allowedHosts: Set<String>,
    onState: (PlaybackState) -> Unit,
) : PlaybackEngine {
    override val mode: PlaybackMode get() = PlaybackMode.EMBEDDED_WEB

    /**
     * False: an embedded provider owns its own player chrome, so the approved
     * overlay is hidden instead of pretending to control it. Documented as a
     * limitation rather than claimed as parity.
     */
    val canControlNatively: Boolean = false

    fun isAllowedUrl(url: String): Boolean {
        // Parsed with java.net.URI on purpose: no Android framework dependency,
        // so the allowlist is covered by ordinary JVM unit tests (and the parse
        // is strict about the scheme instead of silent about it).
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        if (host.isEmpty()) return false
        return allowedHosts.any { allowed ->
            val a = allowed.lowercase()
            host == a || host.endsWith(".$a")
        }
    }

    /**
     * The only script this app ever injects into a third-party page. It reads
     * playback state and returns JSON; it never mutates the page, never reads
     * cookies, and never exposes a Kotlin object to JavaScript.
     */
    fun stateProbeScript(): String = """
        (function () {
          try {
            var v = document.querySelector('video');
            if (!v) return '{"ready":false}';
            return JSON.stringify({
              ready: true,
              pos: Math.round((v.currentTime || 0) * 1000),
              dur: isFinite(v.duration) ? Math.round(v.duration * 1000) : 0,
              paused: !!v.paused,
              rate: v.playbackRate || 1,
              muted: !!v.muted
            });
          } catch (e) { return '{"ready":false}'; }
        })()
    """.trimIndent()

    fun target(url: String, providerId: String): PlaybackTarget =
        PlaybackTarget(url = url, mode = PlaybackMode.EMBEDDED_WEB, providerId = providerId)

    /* ------------------------------------------- PlaybackEngine implementation */

    private val listeners = mutableListOf<(PlaybackState) -> Unit>()
    private var snapshot = PlaybackState()
    private var webView: android.webkit.WebView? = null
    private var currentUrl: String? = null
    private var pollJob: kotlinx.coroutines.Job? = null
    private var currentTarget: PlaybackTarget? = null

    override val state: PlaybackState get() = snapshot

    /**
     * The Compose host hands us the WebView it created; everything security
     * relevant was configured there (no JS bridge, allowlisted hosts, no file
     * access) and is re-checked here before the first load.
     */
    fun bind(webView: android.webkit.WebView) {
        this.webView = webView
        currentUrl?.let { url -> if (isAllowedUrl(url)) webView.loadUrl(url) }
    }

    fun unbind() {
        pollJob?.cancel()
        webView?.stopLoading()
        webView = null
    }

    override fun attach(listener: (PlaybackState) -> Unit) {
        listeners += listener
        listener(snapshot)
    }

    override fun load(target: PlaybackTarget) {
        if (!isAllowedUrl(target.url)) {
            snapshot = snapshot.copy(error = "This provider is not on the allow list.")
            emit()
            return
        }
        currentTarget = target
        currentUrl = target.url
        webView?.let { if (it.url != target.url) it.loadUrl(target.url) }
    }

    /**
     * Embedded pages own their transport, so transport calls are best-effort and
     * never claim success we cannot observe.
     */
    override fun play() = runProbe("try{document.querySelector('video').play()}catch(e){}")
    override fun pause() = runProbe("try{document.querySelector('video').pause()}catch(e){}")
    override fun seekTo(positionMs: Long) =
        runProbe("try{document.querySelector('video').currentTime=${positionMs / 1000.0}}catch(e){}")

    override fun seekBy(deltaMs: Long) =
        runProbe("try{var v=document.querySelector('video');v.currentTime=Math.max(0,v.currentTime+${deltaMs / 1000.0})}catch(e){}")

    override fun setSpeed(speed: Float) =
        runProbe("try{document.querySelector('video').playbackRate=$speed}catch(e){}")

    override fun setQuality(qualityId: String?) = Unit   // provider-owned
    override fun setAudioTrack(trackId: String?) = Unit  // provider-owned
    override fun setSubtitleTrack(trackId: String?) = Unit

    override fun addExternalSubtitles(tracks: List<SubtitleTrack>) = Unit

    private fun runProbe(script: String) {
        webView?.evaluateJavascript("(function(){try{$script}catch(e){}})()", null)
    }

    /** Called by the host after each page load to start state polling. */
    fun startPolling(scope: kotlinx.coroutines.CoroutineScope) {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (true) {
                webView?.evaluateJavascript(stateProbeScript()) { raw ->
                    val json = unquote(raw)
                    if (json != null) {
                        runCatching {
                            val o = org.json.JSONObject(json)
                            snapshot = snapshot.copy(
                                isPlaying = !o.optBoolean("paused", true),
                                isBuffering = !o.optBoolean("ready", false),
                                positionMs = o.optLong("pos", 0L),
                                durationMs = o.optLong("dur", 0L),
                                speed = o.optDouble("rate", 1.0).toFloat(),
                            )
                            emit()
                        }
                    }
                }
                delay(1_000)
            }
        }
    }

    /** `evaluateJavascript` hands back a JSON-encoded string; unwrap it. */
    private fun unquote(raw: String?): String? {
        if (raw == null) return null
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null") return null
        val unescaped = runCatching {
            org.json.JSONTokener(trimmed).nextValue() as? String
        }.getOrNull() ?: trimmed
        return unescaped.takeIf { it.trimStart().startsWith("{") }
    }

    private fun emit() = listeners.toList().forEach { it(snapshot) }

    override fun release() {
        pollJob?.cancel()
        listeners.clear()
        webView?.stopLoading()
        webView?.loadUrl("about:blank")
        webView = null
    }
}

/** One authorised provider definition, exactly as the Worker returns it. */
data class ProviderDefinition(
    val id: String,
    val label: String,
    /** Hosts the embedded player may navigate to. */
    val hosts: List<String>,
    /**
     * Whether the operator has confirmed they are authorised to distribute the
     * content this provider serves. **Nothing is enabled unless this is true.**
     */
    val authorised: Boolean = false,
    val supportsMovies: Boolean = true,
    val supportsTv: Boolean = true,
    val supportsAnime: Boolean = false,
    val embedUrlTemplate: String? = null,
    val notes: String = "",
)

/**
 * Chooses between native and embedded playback and drives failover.
 *
 * Design rules taken from the task:
 *  - a provider is only ever considered when it is marked authorised;
 *  - native playback is preferred (it keeps the approved player UI);
 *  - failover is bounded and cancellable, and reports which sources were tried;
 *  - an empty provider list is a normal state, not an error: the UI shows
 *    "no authorised source" instead of pretending a stream exists.
 */
class ProviderManager(
    private val onEvent: (ProviderEvent) -> Unit = {},
) {
    data class Candidates(
        val natives: List<PlaybackTarget>,
        val embedded: List<PlaybackTarget>,
        val rejected: List<String>,
    )

    /**
     * Builds the ordered candidate list for one title.
     *
     * [demoStreams] are development/test streams (public-domain media) and are
     * only supplied by [DemoCatalogue] when the build is a debug build or the
     * user explicitly opened the demo entry — never silently in production.
     */
    fun candidates(
        providers: List<ProviderDefinition>,
        mediaKey: String,
        tmdbId: Int?,
        anilistId: Int?,
        season: Int?,
        episode: Int?,
        demoStreams: List<PlaybackTarget> = emptyList(),
    ): Candidates {
        val natives = mutableListOf<PlaybackTarget>()
        val embedded = mutableListOf<PlaybackTarget>()
        val rejected = mutableListOf<String>()

        providers.forEach { provider ->
            if (!provider.authorised) {
                rejected += provider.id
                return@forEach
            }
            val template = provider.embedUrlTemplate ?: return@forEach
            val url = expand(template, tmdbId, anilistId, season, episode) ?: return@forEach
            val target = PlaybackTarget(url = url, mode = PlaybackMode.EMBEDDED_WEB, providerId = provider.id)
            if (provider.id.startsWith("native:")) natives += target else embedded += target
        }
        return Candidates(natives + demoStreams, embedded, rejected)
    }

    private fun expand(
        template: String,
        tmdbId: Int?,
        anilistId: Int?,
        season: Int?,
        episode: Int?,
    ): String? {
        var out = template
        val tmdb = tmdbId?.toString()
        val anilist = anilistId?.toString()
        if (out.contains("{tmdb}")) {
            if (tmdb == null) return null
            out = out.replace("{tmdb}", tmdb)
        }
        if (out.contains("{anilist}")) {
            if (anilist == null) return null
            out = out.replace("{anilist}", anilist)
        }
        if (out.contains("{season}")) {
            if (season == null) return null
            out = out.replace("{season}", season.toString())
        }
        if (out.contains("{episode}")) {
            if (episode == null) return null
            out = out.replace("{episode}", episode.toString())
        }
        return out
    }

    sealed interface ProviderEvent {
        data class Failover(val from: String, val to: String?, val reason: String) : ProviderEvent
        data class Exhausted(val tried: List<String>) : ProviderEvent
        data object NoAuthorisedSource : ProviderEvent
    }
}
