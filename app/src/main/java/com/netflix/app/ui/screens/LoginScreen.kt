package com.netflix.app.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.netflix.app.data.NetMirrorSession
import com.netflix.app.ui.components.AppIcons
import com.netflix.app.ui.theme.FxColors

/**
 * In-app sign-in for the NetMirror website.
 *
 * Runs the real site so the Google handshake (and its session cookie) happens
 * exactly as it does in a browser. As soon as the site renders the account menu,
 * the app records the session and moves on to profile selection â€” there is no
 * confirm step, because the site itself is the source of truth.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(onDone: () -> Unit, onSkip: () -> Unit) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var pageTitle by remember { mutableStateOf("NetMirror") }
    var progress by remember { mutableIntStateOf(0) }
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var advanced by remember { mutableStateOf(false) }
    var watcher by remember { mutableStateOf<Runnable?>(null) }

    val main = remember { Handler(Looper.getMainLooper()) }

    fun stopWatching() {
        watcher?.let { main.removeCallbacks(it) }
        watcher = null
    }

    fun leaveFullscreen() {
        (fullscreenView?.parent as? ViewGroup)?.removeView(fullscreenView)
        fullscreenView = null
    }

    fun finish() {
        if (advanced) return
        advanced = true
        stopWatching()
        NetMirrorSession.signedIn = true
        CookieManager.getInstance().flush()
        onDone()
    }

    // The account dropdown only exists once the site knows who is signed in;
    // while logged out it carries the "Sign in" copy.
    val probe = remember {
        "(function(){try{var d=document.querySelector('.account-drop-down');" +
            "var t=d?d.innerText.replace(/\\s+/g,' ').trim():'';" +
            "return (t&&!/sign\\s*in|log\\s*in|login/i.test(t))?'1':'0'}catch(e){return '0'}})()"
    }

    fun watch(view: WebView) {
        // onPageFinished fires for every redirect; without replacing the previous
        // tick each finish left another 1.5 s polling loop running for the session.
        stopWatching()
        val tick = object : Runnable {
            override fun run() {
                if (advanced || watcher !== this) return
                view.evaluateJavascript(probe) { value ->
                    if (advanced || watcher !== this) return@evaluateJavascript
                    if (value?.contains("1") == true) finish() else main.postDelayed(this, 1500)
                }
            }
        }
        watcher = tick
        main.postDelayed(tick, 1500)
    }

    BackHandler {
        when {
            fullscreenView != null -> leaveFullscreen()
            webView?.canGoBack() == true -> webView?.goBack()
            else -> onSkip()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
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
                        .clickable { onSkip() }
                        .padding(8.dp),
                )
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(
                        "Sign in to NetMirror",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        pageTitle,
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    "Skip",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clickable { onSkip() }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Reload",
                    tint = Color.White,
                    modifier = Modifier
                        .size(40.dp)
                        .clickable { webView?.reload() }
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
                                    return runCatching {
                                        view.context.startActivity(Intent(Intent.ACTION_VIEW, u))
                                        true
                                    }.getOrDefault(false)
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): WebResourceResponse? = null

                                override fun onPageFinished(view: WebView, url: String?) {
                                    view.title?.takeIf { it.isNotBlank() }?.let { pageTitle = it }
                                    watch(view)
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    title?.takeIf { it.isNotBlank() }?.let { pageTitle = it }
                                }

                                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                                    (view.parent as? ViewGroup)?.removeView(view)
                                    fullscreenView = view
                                }

                                override fun onHideCustomView() {
                                    leaveFullscreen()
                                }
                            }

                            loadUrl(NetMirrorSession.SITE_HOME)
                            webView = this
                        }
                    },
                )

                fullscreenView?.let { view ->
                    AndroidView(modifier = Modifier.fillMaxSize(), factory = { view })
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopWatching()
            leaveFullscreen()
            CookieManager.getInstance().flush()
            webView?.stopLoading()
            webView?.destroy()
        }
    }
}
