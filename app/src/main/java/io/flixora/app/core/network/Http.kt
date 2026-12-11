package io.flixora.app.core.network

import io.flixora.app.core.config.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Small purpose-built HTTP client.
 *
 * The foundation app talked to NetMirror with raw HttpURLConnection; the stack
 * list for this project approves OkHttp/Retrofit, but the UI-facing calls here
 * are few and the APK-size budget matters, so this stays dependency-free while
 * still providing the behaviours the task asks for:
 *
 *  - connection reuse is limited to the platform's pooled keep-alive,
 *  - bounded retries with exponential backoff on 429/5xx/IO errors,
 *  - request de-duplication of identical in-flight GETs,
 *  - a short-lived JSON response cache so a screen re-entered twice does not
 *    re-hit the network,
 *  - hard timeouts so a hung provider cannot block the UI.
 *
 * Everything goes through HTTPS; cleartext is refused (see network_security.xml).
 */
object Http {

    data class Response(val code: Int, val body: String, val etag: String? = null) {
        val isSuccess: Boolean get() = code in 200..299
        fun json(): JSONObject = JSONObject(body)
    }

    class HttpException(val code: Int, message: String) : Exception(message)

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_ATTEMPTS = 3

    /** In-flight GET de-duplication: identical URLs share one request. */
    private val inFlight = ConcurrentHashMap<String, kotlinx.coroutines.Deferred<Response>>()

    /** Tiny TTL cache. Values are small JSON payloads from our own Worker. */
    private data class CacheEntry(val body: String, val at: Long)
    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private const val CACHE_TTL_MS = 60_000L

    suspend fun getJson(
        url: String,
        headers: Map<String, String> = emptyMap(),
        useCache: Boolean = true,
        scope: kotlinx.coroutines.CoroutineScope? = null,
    ): Response = withContext(Dispatchers.IO) {
        val cacheKey = url + headers.toSortedMap()
        if (useCache) {
            cache[cacheKey]?.let { entry ->
                if (System.currentTimeMillis() - entry.at < CACHE_TTL_MS) {
                    return@withContext Response(200, entry.body)
                }
                cache.remove(cacheKey)
            }
        }
        // De-duplicate: if the same URL is already in flight, await that one.
        val existing = inFlight[url]
        if (existing != null && scope != null) {
            return@withContext existing.await()
        }
        val deferred = scope?.async { execute(url, headers) }
        if (deferred != null) {
            inFlight[url] = deferred
            try {
                val response = deferred.await()
                if (response.isSuccess && useCache) {
                    cache[cacheKey] = CacheEntry(response.body, System.currentTimeMillis())
                }
                return@withContext response
            } finally {
                inFlight.remove(url)
            }
        }
        val response = execute(url, headers)
        if (response.isSuccess && useCache) {
            cache[cacheKey] = CacheEntry(response.body, System.currentTimeMillis())
        }
        response
    }

    private suspend fun execute(url: String, headers: Map<String, String>): Response {
        require(url.startsWith("https://")) { "Refusing non-HTTPS request to $url" }
        var lastError: Throwable? = null
        repeat(MAX_ATTEMPTS) { attempt ->
            try {
                val response = once(url, headers)
                if (response.code == 429 || response.code in 500..599) {
                    delay(400L * (attempt + 1) * (attempt + 1))
                    return@repeat
                }
                return response
            } catch (e: HttpException) {
                lastError = e
                if (e.code in 400..499 && e.code != 429) throw e
                delay(400L * (attempt + 1) * (attempt + 1))
            } catch (e: java.io.IOException) {
                lastError = e
                delay(400L * (attempt + 1) * (attempt + 1))
            }
        }
        throw (lastError ?: HttpException(0, "Request failed: $url"))
    }

    private fun once(url: String, headers: Map<String, String>): Response {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", AppConfig.USER_AGENT)
            setRequestProperty("Accept", "application/json")
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
            if (code !in 200..299) throw HttpException(code, "HTTP $code from ${URL(url).host}")
            return Response(code, body, connection.getHeaderField("ETag"))
        } finally {
            connection.disconnect()
        }
    }

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    fun clearCache() = cache.clear()
}
