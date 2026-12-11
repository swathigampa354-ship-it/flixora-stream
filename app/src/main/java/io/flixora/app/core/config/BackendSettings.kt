package io.flixora.app.core.config

import android.content.Context
import android.content.SharedPreferences

/**
 * Where the app finds its own backend (the Cloudflare Worker that holds the
 * TMDB/Wyzie keys).
 *
 * Two sources, in priority order:
 *  1. a runtime value the user typed in **Settings → Backend** (stored in
 *     SharedPreferences), so a sideloaded build can be pointed at a deployment
 *     without rebuilding;
 *  2. the compile-time default baked in from `FLIXORA_BACKEND_URL` (see
 *     `AppConfig.defaultBackendBaseUrl`).
 *
 * Neither is a secret: the Worker URL is public, and the TMDB/Wyzie credentials
 * stay inside Worker secrets where the APK cannot read them.
 */
object BackendSettings {

    private const val KEY_BACKEND = "backend_base_url"

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("flixora_settings", Context.MODE_PRIVATE)
    }

    /** The URL that will actually be used right now. Empty means "not set". */
    fun effectiveUrl(): String {
        val saved = prefs?.getString(KEY_BACKEND, null)?.let(::normalise)
        if (!saved.isNullOrEmpty()) return saved
        return normalise(AppConfig.defaultBackendBaseUrl)
    }

    /** What the user saved (null when they have not saved anything). */
    fun savedUrl(): String? = prefs?.getString(KEY_BACKEND, null)?.let(::normalise)?.takeIf { it.isNotEmpty() }

    /** True when the user has overridden the build-time default. */
    fun isOverridden(): Boolean = savedUrl() != null

    val compileTimeUrl: String get() = normalise(AppConfig.defaultBackendBaseUrl)

    /** Saves a user override. Returns false when the URL is not usable https. */
    fun save(url: String): Boolean {
        val cleaned = normalise(url)
        if (!isUsable(cleaned)) return false
        prefs?.edit()?.putString(KEY_BACKEND, cleaned)?.apply()
        return true
    }

    /** Drops the override and falls back to the build-time default. */
    fun clear() {
        prefs?.edit()?.remove(KEY_BACKEND)?.apply()
    }

    /** Accepts only absolute https URLs; an empty string is "not configured". */
    fun isUsable(url: String): Boolean {
        if (url.isBlank()) return false
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
        return uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()
    }

    /** Trims whitespace, strips trailing slashes, adds https:// if the user typed a bare host. */
    fun normalise(raw: String): String {
        var url = raw.trim()
        if (url.isEmpty()) return ""
        if (!url.contains("://")) url = "https://$url"
        return url.trimEnd('/')
    }
}
