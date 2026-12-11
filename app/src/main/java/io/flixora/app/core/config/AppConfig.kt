package io.flixora.app.core.config

import io.flixora.app.BuildConfig

/**
 * Build-time configuration. **No API keys live here** — the client only knows
 * the base URL of our own Cloudflare Worker, which holds the TMDB and Wyzie
 * credentials as Worker secrets.
 *
 * `BACKEND_BASE_URL` comes from `local.properties`/`gradle.properties`
 * (`FLIXORA_BACKEND_URL`) and is overridable at runtime in Settings for
 * development, so the APK is never coupled to one deployment.
 */
object AppConfig {

    /** Compile-time default; empty means "not configured yet". */
    val defaultBackendBaseUrl: String = BuildConfig.BACKEND_BASE_URL

    /** TMDB image CDN — public, no key required. */
    const val TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p"

    /** AniList image CDN — public. */
    const val ANILIST_IMAGE_BASE = "https://s4.anilist.co/file/anilistcdn"

    const val USER_AGENT = "Flixora/2.0 (Android)"

    /** Poster/backdrop sizes actually used by the UI, so we never over-fetch. */
    object ImageSize {
        const val POSTER = "w342"
        const val POSTER_LARGE = "w500"
        const val BACKDROP = "w780"
        const val STILL = "w300"
        const val LOGO = "w92"
    }
}
