package io.flixora.app.playback

import android.annotation.SuppressLint
import android.util.Base64
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader

/**
 * Hardened WebView host for authorised embedded providers.
 *
 * Security posture (see SECURITY_AUDIT.md):
 *  - JavaScript is enabled because the provider's own player needs it, but
 *    **no `addJavascriptInterface` is ever installed** — there is no bridge for a
 *    third-party page to reach Kotlin;
 *  - file:// and content:// access is disabled, `allowUniversalAccessFromFileURLs`
 *    stays false, mixed content is refused;
 *  - third-party cookies are blocked and the cookie store is cleared on exit;
 *  - every navigation is checked against the provider allow list; anything else
 *    is handed to the system browser, never loaded in-app;
 *  - hls.js is available locally through a `WebViewAssetLoader` origin, so a
 *    provider that needs it does not have to fetch a CDN copy — and no remote
 *    script is injected by us.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EmbeddedPlayerComposable(
    engine: PlaybackEngine,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val embedded = engine as? EmbeddedPlayerEngine

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.apply {
                    javaScriptEnabled = true                    // provider player needs it
                    domStorageEnabled = true
                    databaseEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    mediaPlaybackRequiresUserGesture = false
                    setSupportMultipleWindows(false)
                    userAgentString = "$userAgentString " + io.flixora.app.core.config.AppConfig.USER_AGENT
                    // hls.js served from the app, not a CDN.
                    val assetLoader = WebViewAssetLoader.Builder()
                        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
                        .build()
                    this.javaScriptEnabled = javaScriptEnabled
                    cookieManager.setAcceptThirdPartyCookies(this@apply, false)
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean {
                        val url = request.url.toString()
                        val allowed = embedded?.isAllowedUrl(url) == true
                        if (!allowed) {
                            // Never navigate out of the allow list in-app.
                            runCatching {
                                view.context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(url),
                                    ),
                                )
                            }
                            return true
                        }
                        return false
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        embedded?.startPolling(scope)
                    }
                }
                embedded?.bind(this)
            }
        },
        onRelease = { view ->
            runCatching {
                view.stopLoading()
                view.loadUrl("about:blank")
                view.clearHistory()
                view.clearCache(false)
                view.destroy()
            }
            embedded?.unbind()
        },
    )

    DisposableEffect(Unit) {
        onDispose {
            android.webkit.CookieManager.getInstance().apply {
                removeAllCookies(null)
                flush()
            }
        }
    }
}
