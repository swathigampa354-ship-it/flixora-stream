package com.netflix.app.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.netflix.app.data.NetMirrorSession
import com.netflix.app.ui.Nav
import com.netflix.app.ui.components.AppIcons
import com.netflix.app.ui.theme.FxColors

/**
 * NetMirror's own site, in a WebView.
 *
 * Why this exists: the mobile API hands back a well-formed HLS master whose
 * variant points at the CDN's "STOP Abuse" clip for every title when the client
 * has no site session (`usertoken: "none"`). The site plays because the Google
 * sign-in leaves a session cookie that the player uses to mint a real stream.
 * So playback runs where the session lives.
 *
 * Google refuses OAuth inside a WebView whose UA carries the "wv" token, hence
 * the plain Chrome mobile UA from NetMirrorSession â€” that is the whole reason
 * sign-in works here.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPlayerScreen(startUrl: String?, nav: Nav) {
    val context = LocalContext.current
    val home = remember(startUrl) { startUrl?.takeIf { it.isNotBlank() } ?: NetMirrorSession.SITE_HOME }

    var webView by remember { mutableStateOf<WebView?>(null) }
    var pageUrl by remember { mutableStateOf(home) }
    var pageTitle by remember { mutableStateOf("NetMirror") }
    var progress by remember { mutableIntStateOf(0) }
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var sniffedStream by remember { mutableStateOf<String?>(null) }
    var nativeStream by remember { mutableStateOf<String?>(null) }

    val main = remember { Handler(Looper.getMainLooper()) }

    fun leaveFullscreen() {
        (fullscreenView?.parent as? ViewGroup)?.removeView(fullscreenView)
        fullscreenView = null
    }

    BackHandler {
        when {
            nativeStream != null -> nativeStream = null
            fullscreenView != null -> leaveFullscreen()
            webView?.canGoBack() == true -> webView?.goBack()
            else -> nav.back()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
            // Slim chrome bar: back, address, reload, hand-off to a real browser.
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B0B0B))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AppIcons.Back,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier
                        .size(40.dp)
                        .clickable {
                            when {
                                fullscreenView != null -> leaveFullscreen()
                                webView?.canGoBack() == true -> webView?.goBack()
                                else -> nav.back()
                            }
                        }
                        .padding(8.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        pageTitle,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        pageUrl.toUri().host ?: pageUrl,
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Reload",
                    tint = Color.White,
                    modifier = Modifier
                        .size(40.dp)
                        .clickable { webView?.reload() }
                        .padding(9.dp),
                )
                Icon(
                    Icons.Default.OpenInBrowser,
                    contentDescription = "Open in browser",
                    tint = Color.White,
                    modifier = Modifier
                        .size(40.dp)
                        .clickable {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, pageUrl.toUri()))
                            }
                        }
                        .padding(9.dp),
                )
            }

            if (progress in 1..99) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.08f))) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0, 100) / 100f)
                            .height(2.dp)
                            .background(FxColors.Red),
                    )
                }
            }

            Box(Modifier.weight(1f)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            settings.userAgentString = NetMirrorSession.WEB_UA
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.setSupportZoom(false)
                            settings.builtInZoomControls = false
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            // Keep every link inside this WebView so the session never
                            // bounces out to Chrome mid-login.
                            settings.setSupportMultipleWindows(false)
                            val self = this
                            CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                setAcceptThirdPartyCookies(self, true)
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val u = request.url
                                    val scheme = u.scheme ?: return false
                                    if (scheme == "http" || scheme == "https") return false
                                    // intent://, market://, upi:// â€” hand to the system.
                                    return runCatching {
                                        view.context.startActivity(Intent(Intent.ACTION_VIEW, u))
                                        true
                                    }.getOrDefault(false)
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): WebResourceResponse? {
                                    val u = request.url?.toString().orEmpty()
                                    if (u.contains(".m3u8", ignoreCase = true)) {
                                        main.post { if (sniffedStream == null) sniffedStream = u }
                                    }
                                    return null
                                }

                                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                    url?.let { pageUrl = it }
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    url?.let { pageUrl = it }
                                    view.title?.takeIf { it.isNotBlank() }?.let { pageTitle = it }
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    title?.takeIf { it.isNotBlank() }?.let { pageTitle = it }
                                }

                                override fun onShowCustomView(view: View, callback: CustomViewCallback?) {
                                    (view.parent as? ViewGroup)?.removeView(view)
                                    fullscreenView = view
                                }

                                override fun onHideCustomView() {
                                    leaveFullscreen()
                                }
                            }

                            loadUrl(home)
                            webView = this
                        }
                    },
                    onRelease = { it.stopLoading() },
                )

                // The site's player asks for a fullscreen surface; host it above the WebView.
                fullscreenView?.let { view ->
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { view },
                    )
                }

                sniffedStream?.takeIf { nativeStream == null }?.let { stream ->
                    Row(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 28.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.Black.copy(alpha = 0.82f))
                            .clickable { nativeStream = stream }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = FxColors.Red,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Play in native player",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        nativeStream?.let { stream ->
            NativeStreamOverlay(
                url = stream,
                referer = runCatching { pageUrl.toUri().let { "${it.scheme}://${it.host}/" } }
                    .getOrDefault(NetMirrorSession.SITE_HOME),
                onClose = { nativeStream = null },
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            main.removeCallbacksAndMessages(null)
            leaveFullscreen()
            CookieManager.getInstance().flush()
            webView?.stopLoading()
            webView?.destroy()
        }
    }
}

/** Native playback of a stream sniffed from the site, carrying its session cookies. */
@OptIn(UnstableApi::class)
@Composable
private fun NativeStreamOverlay(url: String, referer: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val player = remember(url) {
        val headers = mutableMapOf("Referer" to referer, "User-Agent" to NetMirrorSession.WEB_UA)
        CookieManager.getInstance().getCookie(url)?.let { headers["Cookie"] = it }
        val source = DefaultHttpDataSource.Factory().setDefaultRequestProperties(headers)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(url))
                prepare()
                playWhenReady = true
            }
    }

    DisposableEffect(player) { onDispose { player.release() } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
        )
        Icon(
            Icons.Default.Close,
            contentDescription = "Close",
            tint = Color.White,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(28.dp)
                .clickable { onClose() },
        )
    }
}
