package io.flixora.app.core.network

import org.json.JSONObject

/**
 * Thin typed accessor for our own Cloudflare Worker (see `backend/`).
 *
 * Every method maps to one documented route; the client never builds a URL for
 * a third-party host, which is what keeps API keys out of the APK and gives the
 * backend a single place to validate and cache.
 */
class BackendClient(private val baseUrlProvider: () -> String) {

    private val base: String
        get() = baseUrlProvider().trimEnd('/')

    val isConfigured: Boolean get() = base.startsWith("https://")

    suspend fun health(): JSONObject = Http.getJson("$base/health", useCache = false).json()

    suspend fun config(): JSONObject = Http.getJson("$base/v1/config").json()

    /** `kind` is one of trending|popular|top_rated|upcoming|now_playing. */
    suspend fun movieList(kind: String, page: Int = 1, region: String? = null): JSONObject {
        val extra = buildString {
            if (page > 1) append("?page=$page")
            if (region != null) append(if (contains('?')) "&" else "?").append("region=$region")
        }
        return Http.getJson("$base/v1/movies/$kind$extra").json()
    }

    /** `kind` is one of trending|popular|top_rated|on_the_air|airing_today. */
    suspend fun tvList(kind: String, page: Int = 1): JSONObject =
        Http.getJson("$base/v1/tv/$kind" + if (page > 1) "?page=$page" else "").json()

    suspend fun movie(id: Int): JSONObject = Http.getJson("$base/v1/movies/$id").json()

    suspend fun tv(id: Int): JSONObject = Http.getJson("$base/v1/tv/$id").json()

    suspend fun season(id: Int, season: Int): JSONObject =
        Http.getJson("$base/v1/tv/$id/season/$season").json()

    suspend fun search(query: String, type: String = "multi", page: Int = 1): JSONObject =
        Http.getJson("$base/v1/search?q=${Http.encode(query)}&type=$type&page=$page").json()

    suspend fun discover(type: String, genreId: String?, sortBy: String?, page: Int): JSONObject {
        val q = buildString {
            append("type=$type&page=$page")
            if (genreId != null) append("&with_genres=$genreId")
            if (sortBy != null) append("&sort_by=${Http.encode(sortBy)}")
        }
        return Http.getJson("$base/v1/discover?$q").json()
    }

    suspend fun animeList(kind: String, page: Int = 1): JSONObject =
        Http.getJson("$base/v1/anime/$kind" + if (page > 1) "?page=$page" else "").json()

    suspend fun anime(id: Int): JSONObject = Http.getJson("$base/v1/anime/$id").json()

    suspend fun animeSearch(query: String): JSONObject =
        Http.getJson("$base/v1/anime/search?q=${Http.encode(query)}").json()

    suspend fun subtitles(id: Int, type: String, season: Int?, episode: Int?, language: String?): JSONObject {
        val q = buildString {
            append("id=$id&type=$type")
            if (season != null) append("&season=$season")
            if (episode != null) append("&episode=$episode")
            if (language != null) append("&language=$language")
        }
        return Http.getJson("$base/v1/subtitles?$q").json()
    }

    /** Authorised provider definitions (empty until an operator adds them). */
    suspend fun providers(): JSONObject = Http.getJson("$base/v1/providers").json()

    companion object {
        /**
         * Probes an arbitrary base URL without touching the app's configured
         * one — used by Settings → Backend so a typed URL can be validated
         * before it is saved. `/health` is unauthenticated by design.
         */
        suspend fun healthCheck(baseUrl: String): Boolean {
            val url = baseUrl.trimEnd('/') + "/health"
            val response = runCatching { Http.getJson(url, useCache = false) }.getOrNull() ?: return false
            if (!response.isSuccess) return false
            return runCatching { response.json().optBoolean("ok", true) }.getOrDefault(true)
        }

        /** True when [baseUrl] is an absolute https URL we would accept. */
        fun isValidBaseUrl(baseUrl: String): Boolean {
            val uri = runCatching { java.net.URI(baseUrl.trim()) }.getOrNull() ?: return false
            return uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()
        }
    }
}
