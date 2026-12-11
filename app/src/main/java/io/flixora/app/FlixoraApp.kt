package io.flixora.app

import android.app.Application
import android.webkit.WebView
import coil.ImageLoader
import coil.ImageLoaderFactory
import io.flixora.app.core.di.ServiceLocator
import io.flixora.app.data.AppState
import io.flixora.app.data.AppStore
import io.flixora.app.data.Catalogue
import io.flixora.app.data.OfflineDownloads

/**
 * Application entry point.
 *
 * Nothing here talks to a streaming site any more: the NetMirror session, the
 * cookie jar flushing and the `Referer`-spoofing image interceptor were all
 * removed with that backend. Images now load straight from the TMDB/AniList
 * CDNs, which are public and need no special headers.
 */
class FlixoraApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
        AppStore.init(this)
        Catalogue.loadProfiles()
        AppState.restore()
        OfflineDownloads.init(this)
        // Only debuggable builds allow remote DOM inspection of any WebView.
        val debuggable =
            applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (debuggable) WebView.setWebContentsDebuggingEnabled(true)
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .crossfade(true)
            .respectCacheHeaders(false)
            .build()
}
