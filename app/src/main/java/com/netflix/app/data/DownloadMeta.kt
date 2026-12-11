package com.netflix.app.data

import org.json.JSONObject

/** Everything the Downloads screen needs, stored inside DownloadRequest.data. */
data class DownloadMeta(
    val titleId: String,
    val playId: String,
    val title: String,
    val episode: String,
    val poster: String,
    val audio: String,
    val subtitle: String,
    val audioLanguage: String = "",
    val textLanguage: String = "",
    val resolution: String = "",
    val profileId: String = "",
) {
    fun toJson(): String = JSONObject().apply {
        put("titleId", titleId)
        put("playId", playId)
        put("title", title)
        put("episode", episode)
        put("poster", poster)
        put("audio", audio)
        put("subtitle", subtitle)
        put("audioLanguage", audioLanguage)
        put("textLanguage", textLanguage)
        put("resolution", resolution)
        put("profileId", profileId)
    }.toString()

    companion object {
        fun from(json: String?): DownloadMeta? {
            if (json.isNullOrBlank()) return null
            return runCatching {
                val o = JSONObject(json)
                DownloadMeta(
                    titleId = o.optString("titleId"),
                    playId = o.optString("playId"),
                    title = o.optString("title").ifBlank { "Untitled" },
                    episode = o.optString("episode"),
                    poster = o.optString("poster"),
                    audio = o.optString("audio"),
                    subtitle = o.optString("subtitle"),
                    audioLanguage = o.optString("audioLanguage"),
                    textLanguage = o.optString("textLanguage"),
                    resolution = o.optString("resolution"),
                    profileId = o.optString("profileId"),
                )
            }.getOrNull()
        }
    }
}
