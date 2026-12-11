package com.netflix.app.prime.data

import android.webkit.CookieManager
import com.netflix.app.data.NetMirrorSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * The Prime side of the site the user actually watches.
 *
 * The website (net11.cc) is a Vite SPA whose data comes from `/pv endpoints`. Its
 * own player calls `POST /pv/play.php` with a title id and gets back the real
 * player URL on net52.cc (`/pv/player.php?...&in=...`). That is the same
 * session and the same catalogue, so the app reads and plays exactly what the
 * site shows, with the WebView's cookies.
 *
 * Verified live:
 *   GET  /pv/homepage.php          -> slider[] + post[] rails (ids + cate)
 *   GET  /pv/post.php?id=          -> full metadata + episodes + season[]
 *   GET  /pv/episodes.php?s=&series=&page= -> one season's episodes
 *   GET  /pv/search.php?s=         -> id / t / y / r
 *   POST /pv/play.php  (id=)       -> { h: "https://net52.cc/pv/player.php?..." }
 */
object PrimeSite {
    const val ORIGIN = "https://net11.cc"
    const val API = "$ORIGIN/pv"
    const val HOME = "$ORIGIN/home"
    const val IMG = "https://imgcdn.kim/pv"

    class SiteException(message: String, val code: Int = 0) : Exception(message)

    data class Slide(
        val id: String,
        val title: String,
        val image: String,
        val logo: String,
        val synopsis: String,
        val maturity: String,
    )

    data class RailRef(val title: String, val ids: List<String>)

    data class Home(val slides: List<Slide>, val rails: List<RailRef>)

    data class Hit(val id: String, val title: String, val year: String, val runtime: String)

    fun poster(id: String) = "$IMG/341/$id.jpg"
    fun logo(id: String) = "$IMG/n/341/$id.jpg"
    fun backdrop(id: String) = "$IMG/c/$id.jpg"

    /**
     * The jar's cookies with the provider forced to pv: the Netflix side of the
     * same site keeps its own ott cookie, and whichever was written last must
     * not decide what this API returns.
     */
    private fun cookies(): String {
        val raw = CookieManager.getInstance().getCookie(ORIGIN).orEmpty()
        val kept = raw.split(';').map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("ott=") }
        return (kept + "ott=pv").joinToString("; ")
    }

    // ---------------------------------------------------------------- transport

    private fun call(
        url: String,
        method: String = "GET",
        body: String? = null,
        referer: String = HOME,
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 25_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", NetMirrorSession.WEB_UA)
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("Accept-Language", "en-IN,en;q=0.9")
            setRequestProperty("Referer", referer)
            val ck = cookies()
            if (ck.isNotBlank()) setRequestProperty("Cookie", ck)
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                setRequestProperty("X-Requested-With", "XMLHttpRequest")
                setRequestProperty("Origin", ORIGIN)
            }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
            if (code !in 200..299) throw SiteException("HTTP $code from ${URL(url).host}", code)
            return text
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) { call(API + path) }

    // -------------------------------------------------------------------- home

    suspend fun home(): Home = withContext(Dispatchers.IO) {
        val json = JSONObject(call("$API/homepage.php"))
        val slides = ArrayList<Slide>()
        json.optJSONArray("slider")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                slides += Slide(
                    id = id,
                    title = o.optString("title"),
                    image = o.optString("img"),
                    logo = o.optString("namelogo"),
                    synopsis = o.optString("desc"),
                    maturity = o.optString("ua"),
                )
            }
        }
        val rails = ArrayList<RailRef>()
        json.optJSONArray("post")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val cate = o.optString("cate").ifBlank { "Prime" }
                val ids = o.optString("ids").split(',').map { it.trim() }.filter { it.isNotBlank() }
                if (ids.isNotEmpty()) rails += RailRef(cate, ids)
            }
        }
        Home(slides, rails)
    }

    // ------------------------------------------------------------------ detail

    suspend fun post(id: String): JSONObject = withContext(Dispatchers.IO) {
        val json = JSONObject(call("$API/post.php?id=$id"))
        if (json.optString("status") != "y") {
            throw SiteException(json.optString("error").ifBlank { "Title not found" })
        }
        json
    }

    suspend fun episodes(seriesId: String, seasonId: String): List<JSONObject> = withContext(Dispatchers.IO) {
        val out = ArrayList<JSONObject>()
        var page = 1
        while (page <= 8) {
            val json = JSONObject(call("$API/episodes.php?s=$seasonId&series=$seriesId&page=$page"))
            val arr: JSONArray = json.optJSONArray("episodes") ?: break
            if (arr.length() == 0) break
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out += it }
            if (json.optInt("nextPageShow", 0) != 1) break
            page++
        }
        out
    }

    // ------------------------------------------------------------------ search

    suspend fun search(query: String): List<Hit> = withContext(Dispatchers.IO) {
        val url = "$API/search.php?s=" + java.net.URLEncoder.encode(query, "UTF-8")
        val json = JSONObject(call(url))
        val arr = json.optJSONArray("searchResult") ?: return@withContext emptyList()
        val out = ArrayList<Hit>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isBlank()) continue
            out += Hit(id, o.optString("t"), o.optString("y"), o.optString("r"))
        }
        out
    }

    // ------------------------------------------------------------------ player

    /** Exact URL the site's own `<iframe>` loads: net52's `/pv/player.php`. */
    suspend fun playerUrl(playId: String): String = withContext(Dispatchers.IO) {
        val body = "id=" + java.net.URLEncoder.encode(playId, "UTF-8")
        val json = JSONObject(call("$API/play.php", method = "POST", body = body))
        val h = json.optString("h")
        if (h.isBlank()) throw SiteException("Player returned no link")
        h
    }
}
