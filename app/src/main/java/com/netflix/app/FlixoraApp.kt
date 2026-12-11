package com.netflix.app

import android.app.Application
import android.webkit.WebView
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.netflix.app.data.AppState
import com.netflix.app.data.AppStore
import com.netflix.app.data.NetMirrorApi
import com.netflix.app.data.NetMirrorSession
import com.netflix.app.data.OfflineDownloads
import com.netflix.app.data.Repository
import com.netflix.app.prime.data.AppState as PrimeAppState
import okhttp3.OkHttpClient

/**
 * Global Coil loader. NetMirror's image CDN answers 403 to any request that
 * arrives without `Referer: https://net52.cc/`, so the header is injected on
 * every fetch here rather than at each call site.
 */
class FlixoraApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        NetMirrorSession.init(this)
        AppStore.init(this)
        Repository.loadProfiles()
        AppState.restore()
        PrimeAppState.init(this)
        OfflineDownloads.init(this)
        // Only debuggable builds expose the hidden player's WebView so its DOM
        // can be inspected over chrome://inspect; installed builds stay sealed.
        val debuggable = applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (debuggable) WebView.setWebContentsDebuggingEnabled(true)
    }

    override fun newImageLoader(): ImageLoader {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("Referer", NetMirrorApi.REFERER)
                        .header("User-Agent", NetMirrorApi.USER_AGENT)
                        .build(),
                )
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(client)
            .crossfade(true)
            .build()
    }
}
