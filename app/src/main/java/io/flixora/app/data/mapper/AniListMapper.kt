package io.flixora.app.data.mapper

import io.flixora.app.core.config.AppConfig
import io.flixora.app.domain.model.EpisodeInfo
import io.flixora.app.domain.model.MediaDetail
import io.flixora.app.domain.model.MediaId
import io.flixora.app.domain.model.MediaItem
import io.flixora.app.domain.model.MediaKind
import io.flixora.app.domain.model.PersonCredit
import io.flixora.app.domain.model.SeasonInfo
import org.json.JSONObject

/**
 * Maps AniList GraphQL payloads (`data.Page.media[]` and `data.Page.media[0]`)
 * into the same domain models TMDB uses, so one set of composables renders both.
 *
 * Anime is marked [MediaKind.ANIME] but still carries [MediaId.anilist] as its
 * identity, which is what the provider layer needs for anime-specific routes.
 */
object AniListMapper {

    private fun JSONObject.str(key: String): String {
        if (isNull(key)) return ""
        return optString(key, "").takeIf { it != "null" } ?: ""
    }

    /** AniList sends `title { romaji english native }`; prefer English. */
    private fun titleOf(json: JSONObject): String {
        val t = json.optJSONObject("title") ?: return ""
        return t.str("english").ifBlank { t.str("romaji") }.ifBlank { t.str("native") }
    }

    private fun coverOf(json: JSONObject): String? {
        val c = json.optJSONObject("coverImage") ?: return null
        return c.str("extraLarge").ifBlank { c.str("large") }.takeIf { it.startsWith("https://") }
    }

    private fun genresOf(json: JSONObject): List<String> {
        val arr = json.optJSONArray("genres") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
    }

    fun item(json: JSONObject): MediaItem {
        val id = json.optInt("id", 0)
        val episodes = if (json.isNull("episodes")) 0 else json.optInt("episodes", 0)
        val year = json.optJSONObject("startDate")?.optInt("year", 0) ?: 0
        val score = if (json.isNull("averageScore")) null
        else json.optInt("averageScore", 0).takeIf { it > 0 }?.let { it / 10.0 }
        return MediaItem(
            id = MediaId.anime(id),
            title = titleOf(json),
            originalTitle = json.optJSONObject("title")?.str("native").orEmpty(),
            kind = MediaKind.ANIME,
            overview = cleanDescription(json.str("description")),
            year = if (year > 0) year.toString() else "",
            posterUrl = coverOf(json),
            backdropUrl = json.str("bannerImage").takeIf { it.startsWith("https://") },
            rating = score,
            genres = genresOf(json),
            episodes = episodes,
            runtimeMinutes = if (json.isNull("duration")) 0 else json.optInt("duration", 0),
            seasons = 1,
        )
    }

    fun items(json: JSONObject): List<MediaItem> {
        val media = json.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media")
            ?: return emptyList()
        val out = ArrayList<MediaItem>(media.length())
        for (i in 0 until media.length()) {
            val row = media.optJSONObject(i) ?: continue
            out.add(item(row))
        }
        return out
    }

    fun detail(json: JSONObject): MediaDetail? {
        val media = json.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media")
            ?: return null
        val row = media.optJSONObject(0) ?: return null
        val base = item(row)

        val studios = mutableListOf<String>()
        row.optJSONObject("studios")?.optJSONArray("nodes")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.str("name")?.takeIf { it.isNotBlank() }?.let(studios::add)
            }
        }

        val recommendations = mutableListOf<MediaItem>()
        row.optJSONObject("recommendations")?.optJSONArray("nodes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val mediaRec = arr.optJSONObject(i)?.optJSONObject("mediaRecommendation") ?: continue
                recommendations.add(item(mediaRec))
            }
        }

        // AniList does not expose per-episode data; episodes are synthesised from
        // the episode count so the season/episode picker still works.
        val episodes = mutableListOf<EpisodeInfo>()
        val count = base.episodes
        val year = row.optJSONObject("startDate")?.optInt("year", 0) ?: 0
        val next = row.optJSONObject("nextAiringEpisode")?.optInt("episode", 0) ?: 0
        val airingCount = if (next > 0) next - 1 else count
        for (n in 1..maxOf(airingCount, count)) {
            episodes.add(
                EpisodeInfo(
                    seasonNumber = 1,
                    number = n,
                    absoluteNumber = n,
                    title = "Episode $n",
                    overview = "",
                    runtimeMinutes = base.runtimeMinutes,
                    airDate = if (year > 0) year.toString() else null,
                ),
            )
        }

        return MediaDetail(
            item = base,
            tagline = "",
            status = row.str("status"),
            studio = studios.firstOrNull().orEmpty(),
            cast = emptyList<PersonCredit>(),
            crew = emptyList(),
            seasonList = if (episodes.isEmpty()) emptyList() else listOf(
                SeasonInfo(
                    number = 1,
                    name = "All episodes",
                    episodeCount = episodes.size,
                    episodes = episodes,
                    posterUrl = base.posterUrl,
                ),
            ),
            recommendations = recommendations,
            similar = emptyList(),
        )
    }

    /** AniList descriptions contain light HTML; the UI shows plain text. */
    fun cleanDescription(raw: String): String = raw
        .replace(Regex("<br\\s*/?>"), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&#039;", "'")
        .replace("&mdash;", "—")
        .trim()

    /** Convenience for the image CDN base, used by tests. */
    internal fun cdnBase(): String = AppConfig.ANILIST_IMAGE_BASE
}
