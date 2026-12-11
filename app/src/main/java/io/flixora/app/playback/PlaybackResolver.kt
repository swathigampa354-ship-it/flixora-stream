package io.flixora.app.playback

import android.content.Context
import io.flixora.app.BuildConfig
import io.flixora.app.core.network.BackendClient
import io.flixora.app.domain.model.MediaId
import androidx.media3.common.util.UnstableApi
import io.flixora.app.domain.model.PlaybackMode
import io.flixora.app.domain.model.PlaybackTarget
import io.flixora.app.domain.model.SubtitleTrack
import org.json.JSONObject

/**
 * Turns "this title + this episode" into a concrete, playable target.
 *
 * Order of preference:
 *  1. an authorised provider from the backend (`/v1/providers`), native URLs first;
 *  2. in **debug builds only**, a public-domain demo stream so the player can be
 *     exercised end-to-end without any content authorisation.
 *
 * In a release build with no authorised provider the result is `null`, and the
 * UI says so plainly. This is the honest behaviour the task requires: no
 * fabricated sources, no pretending that every TMDB title is playable.
 */
object PlaybackResolver {

    data class Prepared(
        val engine: PlaybackEngine,
        val target: PlaybackTarget,
        val subtitles: List<SubtitleTrack> = emptyList(),
    )

    /** Public-domain / openly licensed test media (see NETWORK_ENDPOINTS.md §C). */
    private val demoNative = PlaybackTarget(
        url = "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8",
        mode = PlaybackMode.NATIVE_HLS,
        providerId = "demo:tears-of-steel",
    )
    private val demoMp4 = PlaybackTarget(
        url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
        mode = PlaybackMode.NATIVE_MP4,
        providerId = "demo:big-buck-bunny",
    )

    @androidx.annotation.OptIn(UnstableApi::class)
    fun resolve(
        context: Context,
        mediaKey: String,
        unitId: String,
    ): Prepared? {
        val id = MediaId.fromKey(mediaKey)

        // 1. Authorised providers, if an operator configured any.
        val providerTarget = runCatching { authorisedTarget(id, unitId) }.getOrNull()
        if (providerTarget != null) {
            return when (providerTarget.mode) {
                PlaybackMode.EMBEDDED_WEB -> Prepared(
                    engine = EmbeddedPlayerEngine(
                        allowedHosts = providerTarget.hosts,
                        onState = {},
                    ),
                    target = providerTarget.toTarget(),
                )
                else -> Prepared(
                    engine = NativePlayerEngine(context) {},
                    target = providerTarget.toTarget(),
                    subtitles = subtitlesFor(id, unitId),
                )
            }
        }

        // 2. Demo media, debug builds only.
        if (BuildConfig.DEBUG) {
            return Prepared(
                engine = NativePlayerEngine(context) {},
                target = demoNative,
                subtitles = subtitlesFor(id, unitId),
            )
        }

        // 3. Nothing authorised.
        return null
    }

    private data class Resolved(
        val url: String,
        val mode: PlaybackMode,
        val providerId: String,
        val hosts: Set<String> = emptySet(),
    ) {
        fun toTarget() = PlaybackTarget(url = url, mode = mode, providerId = providerId)
    }

    private fun authorisedTarget(id: MediaId?, unitId: String): Resolved? {
        if (id == null) return null
        val client = BackendClient { io.flixora.app.core.di.ServiceLocator.backendBaseUrl() }
        if (!client.isConfigured) return null
        val body = kotlinx.coroutines.runBlocking { runCatching { client.providers() }.getOrNull() } ?: return null
        val providers = body.optJSONArray("providers") ?: return null
        val (season, episode) = parseUnit(unitId)
        for (i in 0 until providers.length()) {
            val provider = providers.optJSONObject(i) ?: continue
            if (!provider.optBoolean("authorised", false)) continue
            val kind = if (id.kind == io.flixora.app.domain.model.MediaKind.MOVIE) "movie" else "tv"
            val template = provider.optString("${kind}Url", "").ifBlank {
                provider.optString("embedUrlTemplate", "")
            }
            if (template.isBlank()) continue
            val url = expand(template, id, season, episode) ?: continue
            val mode = when (provider.optString("mode", "embed")) {
                "hls" -> PlaybackMode.NATIVE_HLS
                "dash" -> PlaybackMode.NATIVE_DASH
                "mp4" -> PlaybackMode.NATIVE_MP4
                else -> PlaybackMode.EMBEDDED_WEB
            }
            val hosts = provider.optJSONArray("hosts")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { h -> h.isNotBlank() } }.toSet()
            }.orEmpty()
            return Resolved(url, mode, provider.optString("id", "provider$i"), hosts)
        }
        return null
    }

    private fun expand(template: String, id: MediaId, season: Int?, episode: Int?): String? {
        var out = template
        for ((token, value) in mapOf(
            "{tmdb}" to id.tmdb,
            "{anilist}" to id.anilist,
            "{season}" to season,
            "{episode}" to episode,
        )) {
            if (!out.contains(token)) continue
            val v = value ?: return null
            out = out.replace(token, v.toString())
        }
        return out.takeIf { it.startsWith("https://") }
    }

    /** `key|s1|e2` → (1, 2); movies have no season/episode. */
@androidx.annotation.OptIn(UnstableApi::class)
    fun parseUnit(unitId: String): Pair<Int?, Int?> {
        val parts = unitId.split("|")
        if (parts.size != 3) return null to null
        return parts[1].removePrefix("s").toIntOrNull() to parts[2].removePrefix("e").toIntOrNull()
    }

    private fun subtitlesFor(id: MediaId?, unitId: String): List<SubtitleTrack> {
        if (id == null || id.tmdb == null) return emptyList()
        val (season, episode) = parseUnit(unitId)
        val client = BackendClient { io.flixora.app.core.di.ServiceLocator.backendBaseUrl() }
        if (!client.isConfigured) return emptyList()
        val type = if (id.kind == io.flixora.app.domain.model.MediaKind.MOVIE) "movie" else "tv"
        // Never let a subtitle failure affect playback: any error → no tracks.
        return runCatching {
            kotlinx.coroutines.runBlocking {
                io.flixora.app.data.mapper.SubtitleMapper.tracks(
                    client.subtitles(id.tmdb, type, season, episode, null),
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Local subtitle file support is disabled until downloads exist. */
@androidx.annotation.OptIn(UnstableApi::class)
    fun localSubtitle(): JSONObject? = null
}
