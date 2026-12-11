package io.flixora.app.core.di

import android.content.Context
import io.flixora.app.core.config.BackendSettings

/**
 * Deliberately tiny service locator.
 *
 * The task asks for DI "without introducing unnecessary framework overhead";
 * Hilt would add an annotation processor, generated code and ~200 KB for the
 * handful of singletons this app needs.
 */
object ServiceLocator {

    fun init(context: Context) {
        BackendSettings.init(context)
    }

    /** Runtime override (Settings) falls back to the build-time default. */
    fun backendBaseUrl(): String = BackendSettings.effectiveUrl()

    fun setBackendBaseUrl(url: String?) {
        if (url.isNullOrBlank()) BackendSettings.clear() else BackendSettings.save(url)
    }
}
