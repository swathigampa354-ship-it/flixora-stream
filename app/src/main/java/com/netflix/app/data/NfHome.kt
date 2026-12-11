package com.netflix.app.data

import android.util.Log
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * The rows the NetMirror Netflix website shows on its home, in its own order.
 *
 * The page is server-rendered (no public JSON home feed), so the row titles and
 * the card ids are read from the HTML it returns to the app's own session:
 * every card carries `data-post="<netflix id>"` and its art is
 * `imgcdn.kim/poster/341/<id>.jpg`. The ids are the same ids `post.php` answers
 * for, so details and playback keep working untouched.
 */
object NfHome {

    private const val HOME = "https://net11.cc/home"

    data class Rail(val title: String, val ids: List<String>)

    @Volatile
    private var cached: List<Rail>? = null

    suspend fun rails(force: Boolean = false): List<Rail> = withContext(Dispatchers.IO) {
        if (!force) cached?.let { return@withContext it }
        val parsed = parse(fetch())
        if (parsed.isNotEmpty()) cached = parsed
        parsed
    }

    private fun fetch(): String {
        val conn = (URL(HOME).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", NetMirrorSession.WEB_UA)
            setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            setRequestProperty("Accept-Language", "en-IN,en;q=0.9")
            // The home HTML is Cloudflare-gated; the WebView's own jar carries
            // the clearance cookie that makes the page answer.
            val raw = CookieManager.getInstance().getCookie("https://net11.cc").orEmpty()
            val kept = raw.split(';').map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("ott=") }
            setRequestProperty("Cookie", (kept + "ott=nf").joinToString("; "))
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw NetMirrorApi.NetException("Home HTTP $code", code)
            val body = conn.inputStream.bufferedReader().use(BufferedReader::readText)
            Log.i("NfHome", "home HTTP $code len=${body.length} rows=${parse(body).size}")
            return body
        } finally {
            conn.disconnect()
        }
    }

    fun parse(html: String): List<Rail> {
        val header = Regex("<div class=\"row-header-title\"[^>]*>([^<]*)</div>")
        val heads = header.findAll(html).toList()
        val out = ArrayList<Rail>()
        heads.forEachIndexed { i, m ->
            val title = m.groupValues[1].trim()
            if (title.isBlank()) return@forEachIndexed
            val start = m.range.last + 1
            val end = heads.getOrNull(i + 1)?.range?.first ?: minOf(html.length, start + 30_000)
            if (end <= start) return@forEachIndexed
            val ids = Regex("data-post=\"(\\d+)\"").findAll(html.substring(start, end))
                .map { it.groupValues[1] }
                .distinct()
                .take(24)
                .toList()
            if (ids.size >= 2) out += Rail(title, ids)
        }
        return out
    }
}
