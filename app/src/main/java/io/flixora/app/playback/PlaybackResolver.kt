package io.flixora.app.playback

import android.content.Context
import io.flixora.app.BuildConfig
import io.flixora.app.core.di.ServiceLocator
import io.flixora.app.core.network.BackendClient
import io.flixora.app.domain.model.MediaId
import io.flixora.app.domain.model.MediaKind
import io.flixora.app.domain.model.PlaybackMode
import io.flixora.app.domain.model.PlaybackTarget
import io.flixora.app.domain.model.SubtitleTrack
import org.json.JSONObject

/**
 * Turns "this title + this episode" into an ordered list of playable targets.
 *
 * This is the native Kotlin counterpart of Streambert's provider resolution
 * (`resolveSource` / source switching in src/utils/api.js + src/ipc/player.js),
 * built on the registry the Worker serves at `/v1/providers`.
 *
 * Order of preference:
 *  1. providers the operator has authorised, ordered by the server;
 *  2. **debug builds only**, public-domain demo media, so the player can be
 *     exercised without any content authorisation.
 *
 * A release build with no authorised provider returns an empty list; the UI then
 * says "no authorised source" rather than inventing one. No provider here
 * bypasses DRM, a paywall or a provider's own security controls — the embedded
 * WebView simply shows the provider's page, with its controls intact.
 */
object PlaybackResolver {

    /** One resolvable candidate: where to go and how to play it. */
    data class Candidate(
        val providerId: String,
        val providerLabel: String,
        val url: String,
        val mode: PlaybackMode,
        /** Hosts the embedded WebView may navigate to (empty for native). */
        val hosts: Set<String>,
        /** The provider owns its controls and exposes no drivable <video>. */
        val providerOwnsControls: Boolean,
    ) {
        fun toTarget() = PlaybackTarget(url = url, mode = mode, providerId = providerId)
    }

    /** Everything the player needs for one unit: candidates in preference order. */
    data class Resolution(
        val candidates: List<Candidate>,
        val subtitles: List<SubtitleTrack>,
        val rejected: List<String>,
    ) {
        val isEmpty: Boolean get() = candidates.isEmpty()

        @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
        fun engineFor(context: Context, index: Int, onState: (PlaybackState) -> Unit): PlaybackEngine? {
            val c = candidates.getOrNull(index) ?: return null
            return when (c.mode) {
                PlaybackMode.EMBEDDED_WEB -> EmbeddedPlayerEngine(
                    allowedHosts = c.hosts,
                    onState = onState,
                )
                else -> NativePlayerEngine(context, onState)
            }
        }
    }

    /** Public-domain / openly licensed test media (docs/NETWORK_ENDPOINTS.md §C). */
    private val demoCandidates = listOf(
        Candidate(
            providerId = "demo:tears-of-steel",
            providerLabel = "Demo (public domain)",
            url = "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8",
            mode = PlaybackMode.NATIVE_HLS,
            hosts = emptySet(),
            providerOwnsControls = false,
        ),
        // NOTE: the old commondatastorage.googleapis.com Big Buck Bunny URL now
        // answers 403; this mirror verified 200 at build time.
        Candidate(
            providerId = "demo:big-buck-bunny",
            providerLabel = "Demo (public domain)",
            url = "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4",
            mode = PlaybackMode.NATIVE_MP4,
            hosts = emptySet(),
            providerOwnsControls = false,
        ),
    )

    /**
     * Resolves candidates for one unit. Never throws: any failure degrades to
     * "no candidates", and the caller decides what to show.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    suspend fun resolve(context: Context, mediaKey: String, unitId: String): Resolution {
        val id = runCatching { MediaId.fromKey(mediaKey) }.getOrNull()
        val subtitles = subtitlesFor(id, unitId)

        val (authorised, rejected) = authorisedCandidates(id, unitId)
        if (authorised.isNotEmpty()) {
            return Resolution(authorised, subtitles, rejected)
        }

        // Nothing authorised: debug builds may fall back to public-domain media so
        // the player, resume, tracks and subtitle plumbing stay testable.
        if (BuildConfig.DEBUG) {
            return Resolution(demoCandidates, subtitles, rejected)
        }
        return Resolution(emptyList(), subtitles, rejected)
    }

    /** Providers come from the Worker, so a host change needs no app release. */
    private suspend fun authorisedCandidates(id: MediaId?, unitId: String): Pair<List<Candidate>, List<String>> {
        if (id == null) return emptyList<Candidate>() to emptyList()
        val client = BackendClient { ServiceLocator.backendBaseUrl() }
        if (!client.isConfigured) return emptyList<Candidate>() to listOf("backend_not_configured")

        val body = runCatching { client.providers() }.getOrNull()
            ?: return emptyList<Candidate>() to listOf("providers_unreachable")
        val array = body.optJSONArray("providers") ?: return emptyList<Candidate>() to listOf("no_registry")

        val (season, episode) = parseUnit(unitId)
        val isMovie = id.kind == MediaKind.MOVIE
        val isAnime = id.anilist != null

        val out = mutableListOf<Candidate>()
        val rejected = mutableListOf<String>()

        for (i in 0 until array.length()) {
            val p = array.optJSONObject(i) ?: continue
            val pid = p.optString("id", "provider$i")
            if (!p.optBoolean("authorised", false)) {
                rejected += "$pid:unauthorised"
                continue
            }
            if (isMovie && !p.optBoolean("supportsMovies", false)) {
                rejected += "$pid:no_movies"
                continue
            }
            if (!isMovie && !p.optBoolean("supportsTv", false)) {
                rejected += "$pid:no_tv"
                continue
            }
            if (isAnime && !p.optBoolean("supportsAnime", false)) {
                rejected += "$pid:no_anime"
                continue
            }

            // Pick the template that matches this unit, then require the id type
            // that template consumes.
            val dedicatedAnime = isAnime && p.optBoolean("dedicatedAnimeRoute", false)
            val template = when {
                dedicatedAnime -> p.optString("animeUrlTemplate", "")
                isMovie -> p.optString("movieUrlTemplate", "")
                else -> p.optString("tvUrlTemplate", "")
            }
            if (template.isBlank()) {
                rejected += "$pid:no_template"
                continue
            }

            val replacement = when (p.optString("idType", "tmdb")) {
                "imdb" -> id.imdb
                "anilist" -> id.anilist?.toString()
                "kinopoisk" -> null // requires a Wikidata hop we do not do yet
                else -> id.tmdb?.toString()
            }
            if (replacement == null) {
                rejected += "$pid:missing_id"
                continue
            }

            val url = expand(template, replacement, season, episode, p.optString("lang", "sub"))
            if (url == null) {
                rejected += "$pid:bad_url"
                continue
            }

            val mode = when (p.optString("mode", "embed")) {
                "hls" -> PlaybackMode.NATIVE_HLS
                "dash" -> PlaybackMode.NATIVE_DASH
                "mp4" -> PlaybackMode.NATIVE_MP4
                else -> PlaybackMode.EMBEDDED_WEB
            }
            val hosts = p.optJSONArray("hosts")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }.toSet()
            }.orEmpty()
            // An embed with no allowlisted host would be un-navigable; refuse it
            // rather than opening an unrestricted WebView.
            if (mode == PlaybackMode.EMBEDDED_WEB && hosts.isEmpty()) {
                rejected += "$pid:no_hosts"
                continue
            }

            out += Candidate(
                providerId = pid,
                providerLabel = p.optString("label", pid),
                url = url,
                mode = mode,
                hosts = hosts,
                // Drivable only when the page is not nested AND reports progress.
                providerOwnsControls = !p.optBoolean("supportsProgress", false) ||
                    p.optBoolean("nestedFrames", false),
            )
        }
        return out to rejected
    }

    private fun expand(template: String, id: String, season: Int?, episode: Int?, lang: String): String? {
        var out = template.replace("{id}", id).replace("{lang}", lang)
        if (out.contains("{season}")) {
            out = out.replace("{season}", (season ?: return null).toString())
        }
        if (out.contains("{episode}")) {
            out = out.replace("{episode}", (episode ?: return null).toString())
        }
        return out.takeIf { it.startsWith("https://") }
    }

    /** `key|s1|e2` → (1, 2); movies have no season/episode. */
    fun parseUnit(unitId: String): Pair<Int?, Int?> {
        val parts = unitId.split("|")
        if (parts.size != 3) return null to null
        return parts[1].removePrefix("s").toIntOrNull() to parts[2].removePrefix("e").toIntOrNull()
    }

    private suspend fun subtitlesFor(id: MediaId?, unitId: String): List<SubtitleTrack> {
        if (id == null || id.tmdb == null) return emptyList()
        val (season, episode) = parseUnit(unitId)
        val client = BackendClient { ServiceLocator.backendBaseUrl() }
        if (!client.isConfigured) return emptyList()
        val type = if (id.kind == MediaKind.MOVIE) "movie" else "tv"
        // Never let a subtitle failure affect playback: any error → no tracks.
        return runCatching {
            io.flixora.app.data.mapper.SubtitleMapper.tracks(
                client.subtitles(id.tmdb, type, season, episode, null),
            )
        }.getOrDefault(emptyList())
    }

    /** Local subtitle file support is disabled until downloads exist. */
    fun localSubtitle(): JSONObject? = null
}
