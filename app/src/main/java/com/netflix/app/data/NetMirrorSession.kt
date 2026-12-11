package com.netflix.app.data

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import androidx.core.content.edit

/**
 * The NetMirror website session.
 *
 * The mobile API answers `usertoken: "none"` for clients that never signed in,
 * and its HLS layer then hands back the CDN's "STOP Abuse" clip instead of the
 * title. The website itself plays fine because the Google handshake leaves a
 * session cookie behind. So the app signs in once, in a WebView, and reuses that
 * cookie jar for every stream it resolves.
 */
object NetMirrorSession {

    const val SITE_HOME = "https://net11.cc/"

    /**
     * Plain Chrome mobile UA. Google refuses OAuth inside a WebView whose UA
     * carries the "wv" token, so this is what makes sign-in possible at all.
     */
    const val WEB_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Mobile Safari/537.36"

    private const val PREFS = "netmirror_session"
    private const val KEY_SIGNED_IN = "signed_in"

    @Volatile
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }
    }

    /** Every cookie the site holds right now, ready for a `Cookie:` header. */
    fun siteCookies(): String = CookieManager.getInstance().getCookie(SITE_HOME).orEmpty()

    fun hasCookies(): Boolean = siteCookies().isNotBlank()

    /** Set once the user confirms the sign-in screen; survives restarts. */
    var signedIn: Boolean
        get() = prefs?.getBoolean(KEY_SIGNED_IN, false) == true
        set(value) {
            prefs?.edit { putBoolean(KEY_SIGNED_IN, value) }
        }

    /** Wipes the site's cookies, then reports back on the main thread. */
    fun clear(onCleared: (() -> Unit)? = null) {
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            signedIn = false
            onCleared?.invoke()
        }
    }
}
