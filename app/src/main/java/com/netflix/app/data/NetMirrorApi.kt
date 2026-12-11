package com.netflix.app.data

import android.util.Base64
import com.netflix.app.util.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * NetMirror (net11.cc / net52.cc / net77.cc) client.
 *
 * Wire protocol, verified live:
 *  1. API host discovery: GET https://mobiledetects.com/checknewtv.php with
 *     X-Requested-With: NetmirrorNewTV v1.0 -> { token_hash: base64(apiBase) }
 *  2. Search:  {apiBase}/newtv/search.php?s=<query>   (empty query = Top Searches)
 *  3. Detail:  {apiBase}/newtv/post.php?id=<mainId>    (seasons + selected season episodes)
 *  4. Season:  {apiBase}/newtv/episodes.php?id=<seasonId>&page=<n>
 *  5. Player:  {apiBase}/newtv/player.php?id=<playId> -> video_link (HLS)
 *
 * The returned HLS master playlist answers 404 unless the request carries
 * `Referer: https://net52.cc/`; the player must send it on every segment.
 * All of the above answer without the Cloudflare `t_hash_t` cookie — only the
 * site's HTML is challenge-gated, the mobile API is not.
 */
object NetMirrorApi {

    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:136.0) Gecko/20100101 Firefox/136.0"
    const val REFERER = "https://net52.cc/"
    const val DEFAULT_ORIGIN = "https://imgcdn.kim"

    private const val MIN_GAP_MS = 260L

    private const val DEFAULT_API_BASE = "https://tv.imgcdn.kim"
    private val DISCOVERY_HOSTS = listOf(
        "https://mobiledetects.com",
        "https://mobiledetect.app",
        "https://mobidetect.art",
        "https://mobidetect.cc",
        "https://mobidetect.live",
        "https://mobidetect.vip",
        "https://mobidetect.xyz",
    )

    @Volatile
    private var apiBase: String? = null

    class NetException(message: String, val code: Int = 0) : Exception(message)

    /** NetMirror's CDN answers with its "Too Many Requests" clip when the IP is hammered. */
    class ThrottledException(message: String) : Exception(message)

    // ------------------------------------------------------------------ pacing
    //
    // The API tolerates roughly one call every few hundred ms. Firing a whole
    // home feed at once gets the IP flagged and the CDN starts serving its
    // anti-abuse clip in place of the movie. Two in flight, 260 ms apart.

    private val slots = Semaphore(2)
    private val pacer = Mutex()
    private var lastAt = 0L

    private suspend fun pace() {
        pacer.withLock {
            val wait = MIN_GAP_MS - (System.currentTimeMillis() - lastAt)
            if (wait > 0) delay(wait)
            lastAt = System.currentTimeMillis()
        }
    }

    /** Paced, retried API GET. Retries only on the codes the API uses when it is busy. */
    private suspend fun apiGet(url: String, headers: Map<String, String>): String = slots.withPermit {
        pace()
        var lastError: NetException? = null
        repeat(2) { attempt ->
            try {
                return@withPermit withContext(Dispatchers.IO) { get(url, headers) }
            } catch (e: NetException) {
                lastError = e
                if (e.code != 429 && e.code != 403 && e.code != 503 && e.code != 0) throw e
                delay(2_500L * (attempt + 1))
            }
        }
        throw lastError ?: NetException("Request failed")
    }

    // ---------------------------------------------------------------- transport

    private fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 20_000): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept-Encoding", "identity")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
            if (code !in 200..299) throw NetException("HTTP $code from ${URL(url).host}", code)
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun apiHeaders(ott: String = "nf") = mapOf(
        "X-Requested-With" to "NetmirrorNewTV v1.0",
        "Accept" to "application/json, text/plain, */*",
        "Ott" to ott,
        "Referer" to REFERER,
        "Cache-Control" to "no-cache, no-store, must-revalidate",
    )

    suspend fun baseUrl(): String = withContext(Dispatchers.IO) {
        apiBase ?: discoverBase()
    }

    /** Drop the cached API host so the next call re-runs discovery. */
    fun reset() {
        apiBase = null
        synchronized(variantOwner) {
            variantOwner.clear()
            placeholderKeys.clear()
        }
    }

    private fun discoverBase(): String {
        for (host in DISCOVERY_HOSTS) {
            val body = runCatching {
                get(
                    "$host/checknewtv.php",
                    mapOf(
                        "X-Requested-With" to "NetmirrorNewTV v1.0",
                        "Accept" to "application/json",
                    ),
                    8_000,
                )
            }.getOrNull() ?: continue
            val token = runCatching { JSONObject(body).optString("token_hash") }.getOrNull()
            if (!token.isNullOrBlank()) {
                val decoded = runCatching {
                    String(Base64.decode(token, Base64.NO_WRAP), Charsets.UTF_8)
                }.getOrNull()?.trim()?.trimEnd('/')
                if (!decoded.isNullOrBlank() && decoded.startsWith("http")) {
                    apiBase = decoded
                    return decoded
                }
            }
        }
        apiBase = DEFAULT_API_BASE
        return DEFAULT_API_BASE
    }

    // -------------------------------------------------------------------- search

    data class Hit(val id: String, val title: String)

    data class SearchResult(val hits: List<Hit>, val origin: String, val head: String)

    suspend fun search(query: String, ott: String = "nf"): SearchResult = withContext(Dispatchers.IO) {
        val base = baseUrl()
        val url = "$base/newtv/search.php?s=" + URLEncoder.encode(query, "UTF-8")
        val json = JSONObject(apiGet(url, apiHeaders(ott)))
        val arr = json.optJSONArray("searchResult") ?: JSONArray()
        val hits = ArrayList<Hit>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isBlank()) continue
            hits += Hit(id, o.optString("t"))
        }
        SearchResult(
            hits = hits,
            origin = originOf(json.optString("imgcdn")) ?: DEFAULT_ORIGIN,
            head = json.optString("head").ifBlank { "Top Searches" },
        )
    }

    // -------------------------------------------------------------------- detail

    data class SeasonRef(val id: String, val label: String, val number: Int, val selected: Boolean)

    data class EpisodeRef(
        val id: String,
        val number: Int,
        val title: String,
        val synopsis: String,
        val durationMin: Int,
        val season: Int,
    )

    data class Post(
        val id: String,
        val title: String,
        val year: Int,
        val maturity: String,
        val type: String,
        val runtime: String,
        val synopsis: String,
        val details: Map<String, String>,
        val seasons: List<SeasonRef>,
        val episodes: List<EpisodeRef>,
        val suggest: List<String>,
        val origin: String,
    )

    suspend fun post(id: String, ott: String = "nf"): Post = withContext(Dispatchers.IO) {
        val base = baseUrl()
        parsePost(id, JSONObject(apiGet("$base/newtv/post.php?id=$id", apiHeaders(ott))))
    }

    private fun parsePost(id: String, json: JSONObject): Post {
        val details = LinkedHashMap<String, String>()
        json.optJSONArray("moredetails")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val k = o.optString("k")
                val v = o.optString("v")
                if (k.isNotBlank() && v.isNotBlank()) details[k] = v
            }
        }

        val seasons = ArrayList<SeasonRef>()
        json.optJSONArray("season")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val seasonId = o.optString("id")
                if (seasonId.isBlank()) continue
                val label = o.optString("s")
                val number = Regex("Season\\s*(\\d+)", RegexOption.IGNORE_CASE)
                    .find(label)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: (i + 1)
                seasons += SeasonRef(seasonId, label, number, o.optBoolean("selected"))
            }
        }

        val selectedSeason = seasons.firstOrNull { it.selected }?.number
            ?: seasons.firstOrNull()?.number ?: 1

        val suggest = ArrayList<String>()
        json.optJSONArray("suggest")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val sid = o.optString("id")
                if (sid.isNotBlank()) suggest += sid
            }
        }

        return Post(
            id = id,
            title = json.optString("title").ifBlank { "Untitled" },
            year = json.optString("year").filter { it.isDigit() }.toIntOrNull() ?: 0,
            maturity = json.optString("ua"),
            type = json.optString("type").ifBlank { "m" },
            runtime = json.optString("runtime"),
            synopsis = json.optString("desc"),
            details = details,
            seasons = seasons,
            episodes = parseEpisodes(json.optJSONArray("episodes"), selectedSeason),
            suggest = suggest,
            origin = originOf(json.optString("main_poster"))
                ?: originOf(json.optString("ep_poster"))
                ?: DEFAULT_ORIGIN,
        )
    }

    private fun parseEpisodes(arr: JSONArray?, season: Int): List<EpisodeRef> {
        if (arr == null) return emptyList()
        val out = ArrayList<EpisodeRef>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isBlank()) continue
            val info = o.optJSONArray("info")
            val durationLabel = if (info != null && info.length() > 0) info.optString(info.length() - 1) else ""
            out += EpisodeRef(
                id = id,
                number = o.optString("ep").filter { it.isDigit() }.toIntOrNull() ?: (i + 1),
                title = o.optString("t").ifBlank { "Episode ${i + 1}" },
                synopsis = o.optString("ep_desc"),
                durationMin = parseDuration(durationLabel),
                season = season,
            )
        }
        return out
    }

    // ------------------------------------------------------------------ episodes

    suspend fun seasonEpisodes(seasonId: String, ott: String = "nf"): List<EpisodeRef> =
        withContext(Dispatchers.IO) {
            val base = baseUrl()
            val out = ArrayList<EpisodeRef>()
            var page = 1
            // episodes.php pages by 10; walk until the server says no more (cap guards a runaway)
            while (page <= 8) {
                val json = JSONObject(
                    apiGet("$base/newtv/episodes.php?id=$seasonId&page=$page", apiHeaders(ott)),
                )
                val arr = json.optJSONArray("episodes") ?: break
                if (arr.length() == 0) break
                out += parseEpisodes(arr, 0)
                if (json.optInt("nextPageShow", 0) != 1) break
                page++
            }
            out
        }

    // -------------------------------------------------------------------- stream

    data class Stream(val url: String, val referer: String)

    /**
     * Which media object a master playlist actually points at.
     *
     * A real master names one variant per rendition, and that variant path is
     * unique to the title. When NetMirror is rate-limiting, its generator still
     * answers 200 with a well-formed master — but every title's variant resolves
     * to the same fixed file (`files/220884/…`, a 600 s "STOP Abuse" clip). The
     * file id is server-assigned and can move, so instead of hardcoding it we
     * learn it: the first time two different play ids claim the same variant,
     * that variant is the placeholder and stays quarantined for the session.
     */
    private fun variantKey(master: String, fallback: String): String {
        if (!master.contains("#EXT-X-STREAM-INF")) return fallback
        return Regex("(?m)^(https?://\\S+)$").find(master)?.groupValues?.getOrNull(1) ?: fallback
    }

    private val variantOwner = HashMap<String, String>()
    private val placeholderKeys = HashSet<String>()

    /**
     * File ids observed serving the "STOP Abuse" clip. NetMirror assigns these
     * server-side, so the list can move between deployments — the duplicate
     * variant check below is the durable invariant; this is the first-play
     * shortcut so a single title never plays the warning.
     */
    private val knownPlaceholderFiles = setOf("220884")

    private fun fileIdOf(variantUrl: String): String? =
        Regex("/files/(\\d+)/").find(variantUrl)?.groupValues?.getOrNull(1)

    /** True when this variant is already known to be the anti-abuse placeholder. */
    private fun isPlaceholder(key: String, playId: String): Boolean = synchronized(variantOwner) {
        fileIdOf(key)?.let { if (it in knownPlaceholderFiles) return true }
        when {
            placeholderKeys.contains(key) -> true
            variantOwner[key] == null -> {
                variantOwner[key] = playId
                false
            }
            variantOwner[key] == playId -> false
            else -> {
                placeholderKeys.add(key)
                true
            }
        }
    }

    private const val BUSY_COPY =
        "NetMirror is rate-limiting this network and is serving its \"Too Many Requests\" clip instead of the title. Wait a few minutes, then tap Retry."

    /** Player endpoint only: no playlist probe, for CDNs that reject HEAD-style reads. */
    suspend fun playerInfo(playId: String, ott: String = "nf"): Stream = withContext(Dispatchers.IO) {
        val base = baseUrl()
        val json = JSONObject(apiGet("$base/newtv/player.php?id=$playId", apiHeaders(ott)))
        val link = json.optString("video_link")
        if (link.isBlank()) throw NetException("Player returned no video link")
        Stream(link, json.optString("referer").ifBlank { REFERER })
    }

    suspend fun stream(playId: String, ott: String = "nf"): Stream = withContext(Dispatchers.IO) {
        val base = baseUrl()
        val json = JSONObject(apiGet("$base/newtv/player.php?id=$playId", apiHeaders(ott)))
        val link = json.optString("video_link")
        if (link.isBlank()) {
            throw NetException("Player returned \"${json.optString("status")}\" with no video link")
        }
        val master = try {
            apiGet(link, apiHeaders(ott))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ""
        }
        // No playlist at all, or a body that is not a playlist: the CDN answered
        // with something other than media.
        if (master.isBlank() || !master.contains("#EXTM3U")) throw ThrottledException(BUSY_COPY)
        if (isPlaceholder(variantKey(master, link), playId)) throw ThrottledException(BUSY_COPY)
        Stream(link, json.optString("referer").ifBlank { REFERER })
    }

    // --------------------------------------------------------------------- utils

    fun originOf(url: String): String? =
        Regex("^(https?://[^/]+)").find(url)?.groupValues?.getOrNull(1)

    fun poster(id: String, origin: String = DEFAULT_ORIGIN) = "$origin/poster/v/$id.jpg"

    fun backdrop(id: String, origin: String = DEFAULT_ORIGIN) = "$origin/poster/h/$id.jpg"

    fun still(episodeId: String, origin: String = DEFAULT_ORIGIN) = "$origin/epimg/150/$episodeId.jpg"

    fun parseDuration(label: String): Int {
        if (label.isBlank()) return 0
        val hours = Regex("(\\d+)\\s*h", RegexOption.IGNORE_CASE)
            .find(label)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val minutes = Regex("(\\d+)\\s*m", RegexOption.IGNORE_CASE)
            .find(label)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        return hours * 60 + minutes
    }

    /**
     * Fetch a batch of title details with bounded concurrency. Used to turn
     * bare ids (Top Searches, suggestions) into full cards.
     */
    suspend fun posts(ids: List<String>, concurrency: Int = 2): List<Post> = coroutineScope {
        val gate = Semaphore(concurrency)
        ids.distinct().map { id ->
            async(Dispatchers.IO) {
                gate.withPermit { runCatchingCancellable { post(id) }.getOrNull() }
            }
        }.awaitAll().filterNotNull()
    }
}
