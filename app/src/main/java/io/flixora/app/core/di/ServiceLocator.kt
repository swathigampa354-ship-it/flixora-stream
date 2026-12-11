package io.flixora.app.core.di

import android.content.Context
import android.content.SharedPreferences
import io.flixora.app.core.config.AppConfig

/**
 * Deliberately tiny service locator.
 *
 * The task asks for DI "without introducing unnecessary framework overhead";
 * Hilt would add an annotation processor, generated code and ~200 KB for the
 * handful of singletons this app needs.
 */
object ServiceLocator {

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences("flixora_settings", Context.MODE_PRIVATE)
    }

    /** Runtime override (Settings) falls back to the build-time default. */
    fun backendBaseUrl(): String {
        val override = if (::prefs.isInitialized) prefs.getString(KEY_BACKEND, null) else null
        return override?.takeIf { it.startsWith("https://") } ?: AppConfig.defaultBackendBaseUrl
    }

    fun setBackendBaseUrl(url: String?) {
        prefs.edit().apply {
            if (url.isNullOrBlank()) remove(KEY_BACKEND) else putString(KEY_BACKEND, url)
        }.apply()
    }

    private const val KEY_BACKEND = "backend_base_url"
}
