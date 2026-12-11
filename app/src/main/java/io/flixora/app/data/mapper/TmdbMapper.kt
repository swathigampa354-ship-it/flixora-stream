package io.flixora.app.data.mapper

import io.flixora.app.core.config.AppConfig.ImageSize
import io.flixora.app.domain.model.EpisodeInfo
import io.flixora.app.domain.model.MediaDetail
import io.flixora.app.domain.model.MediaId
import io.flixora.app.domain.model.MediaItem
import io.flixora.app.domain.model.MediaKind
import io.flixora.app.domain.model.PersonCredit
import io.flixora.app.domain.model.SeasonInfo
import org.json.JSONArray
import org.json.JSONObject

/**
 * Maps TMDB JSON into the app's own domain models.
 *
 * These functions are pure and total: they run against the payloads captured
 * from the live API, and the unit tests in `TmdbMapperTest` pin the behaviour
 * for missing fields, empty arrays, nulls and unexpected types.
 */
object TmdbMapper {

    fun image(path: String?, size: String): String? =
        if (path.isNullOrBlank()) null else "${io.flixora.app.core.config.AppConfig.TMDB_IMAGE_BASE}/$size$path"

    private fun JSONObject.str(key: String): String = optString(key, "").takeIf { it != "null" } ?: ""

    private fun JSONObject.intOr0(key: String): Int = if (isNull(key)) 0 else optInt(key, 0)

    private fun JSONArray?.names(key: String = "name"): List<String> {
        if (this == null) return emptyList()
        val out = ArrayList<String>(length())
        for (i in 0 until length()) {
            val name = optJSONObject(i)?.str(key) ?: ""
            if (name.isNotBlank()) out.add(name)
        }
        return out
    }

    /** Maps any list payload (`results` array) into items. */
    fun items(json: JSONObject, kindHint: MediaKind? = null): List<MediaItem> {
        val results = json.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<MediaItem>(results.length())
        for (i in 0 until results.length()) {
            val row = results.optJSONObject(i) ?: continue
            // /search/multi returns "person" rows we cannot render as titles.
            val mediaType = row.optString("media_type", "")
            if (mediaType == "person") continue
            val kind = kindHint ?: when (mediaType) {
                "tv" -> MediaKind.TV
                "movie" -> MediaKind.MOVIE
                else -> if (row.has("first_air_date")) MediaKind.TV else MediaKind.MOVIE
            }
            out.add(item(row, kind))
        }
        return out
    }

    fun item(json: JSONObject, kind: MediaKind): MediaItem {
        val tmdbId = json.optInt("id", 0)
        val title = json.optString("title", "").ifBlank { json.optString("name", "") }
        val original = json.optString("original_title", "").ifBlank { json.optString("original_name", "") }
        val date = json.optString("release_date", "").ifBlank { json.optString("first_air_date", "") }
        val year = date.take(4)
        val id = when (kind) {
            MediaKind.MOVIE -> MediaId.movie(tmdbId)
            else -> MediaId.tv(tmdbId)
        }
        return MediaItem(
            id = id,
            title = title,
            originalTitle = original,
            kind = kind,
            overview = json.str("overview"),
            year = year,
            posterUrl = image(json.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }, ImageSize.POSTER),
            backdropUrl = image(json.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" }, ImageSize.BACKDROP),
            rating = if (json.isNull("vote_average")) null else json.optDouble("vote_average", 0.0).takeIf { it > 0 },
            genres = json.optJSONArray("genres")?.names()
                ?: json.optJSONArray("genre_ids")?.let { ids ->
                    ids.let { arr -> (0 until arr.length()).mapNotNull { GenreTable.nameFor(arr.optInt(it)) } }
                }.orEmpty(),
            runtimeMinutes = json.intOr0("runtime"),
            seasons = json.intOr0("number_of_seasons"),
            episodes = json.intOr0("number_of_episodes"),
        )
    }

    fun detail(json: JSONObject, kind: MediaKind): MediaDetail {
        val base = item(json, kind)
        val credits = json.optJSONObject("credits")
        val cast = mutableListOf<PersonCredit>()
        credits?.optJSONArray("cast")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 20)) {
                val p = arr.optJSONObject(i) ?: continue
                cast.add(
                    PersonCredit(
                        name = p.str("name"),
                        character = p.str("character"),
                        profileUrl = image(p.optString("profile_path").takeIf { it.length > 1 }, "w185"),
                    ),
                )
            }
        }
        val crew = mutableListOf<PersonCredit>()
        var director = ""
        credits?.optJSONArray("crew")?.let { arr ->
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                if (p.optString("job") == "Director" || p.optString("job") == "Creator") {
                    if (director.isBlank()) director = p.str("name")
                    crew.add(PersonCredit(p.str("name"), p.str("job")))
                }
            }
        }

        // Certification differs by media type: /movie uses release_dates,
        // /tv uses content_ratings.
        var certification = ""
        json.optJSONObject("release_dates")?.optJSONArray("results")?.let { arr ->
            for (i in 0 until arr.length()) {
                val country = arr.optJSONObject(i) ?: continue
                if (country.optString("iso_3166_1") != "US") continue
                val dates = country.optJSONArray("release_dates") ?: continue
                for (j in 0 until dates.length()) {
                    val c = dates.optJSONObject(j)?.optString("certification", "").orEmpty()
                    if (c.isNotBlank()) { certification = c; break }
                }
            }
        }
        if (certification.isBlank()) {
            json.optJSONObject("content_ratings")?.optJSONArray("results")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val country = arr.optJSONObject(i) ?: continue
                    if (country.optString("iso_3166_1") == "US") {
                        certification = country.optString("rating", "")
                        break
                    }
                }
            }
        }

        // Trailer: prefer an official YouTube trailer.
        var trailer: String? = null
        json.optJSONObject("videos")?.optJSONArray("results")?.let { arr ->
            for (i in 0 until arr.length()) {
                val v = arr.optJSONObject(i) ?: continue
                if (v.optString("site") == "YouTube" && v.optString("type") == "Trailer") {
                    trailer = "https://www.youtube.com/watch?v=${v.optString("key")}"
                    break
                }
            }
        }

        val seasons = mutableListOf<SeasonInfo>()
        json.optJSONArray("seasons")?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                if (s.optInt("season_number", 0) <= 0) continue // skip specials on the picker
                seasons.add(
                    SeasonInfo(
                        number = s.optInt("season_number"),
                        name = s.str("name"),
                        overview = s.str("overview"),
                        posterUrl = image(s.optString("poster_path").takeIf { it.length > 1 }, ImageSize.POSTER),
                        airDate = s.optString("air_date", ""),
                        episodeCount = s.optInt("episode_count", 0),
                    ),
                )
            }
        }

        val studio = json.optJSONArray("production_companies")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.str("name") }.firstOrNull { it.isNotBlank() }
        } ?: json.optJSONArray("networks")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.str("name") }.firstOrNull { it.isNotBlank() }
        }.orEmpty()

        return MediaDetail(
            item = base,
            tagline = json.str("tagline"),
            status = json.str("status"),
            studio = studio,
            cast = cast,
            crew = crew.ifEmpty { if (director.isNotBlank()) listOf(PersonCredit(director, "Director")) else emptyList() },
            seasonList = seasons,
            recommendations = items(json.optJSONObject("recommendations") ?: JSONObject(), kind),
            similar = items(json.optJSONObject("similar") ?: JSONObject(), kind),
            trailerUrl = trailer,
            homepage = json.optString("homepage", "").takeIf { it.startsWith("https://") },
        )
    }

    fun seasonEpisodes(json: JSONObject, seasonNumber: Int): List<EpisodeInfo> {
        val arr = json.optJSONArray("episodes") ?: return emptyList()
        val out = ArrayList<EpisodeInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            out.add(
                EpisodeInfo(
                    seasonNumber = e.optInt("season_number", seasonNumber),
                    number = e.optInt("episode_number", i + 1),
                    absoluteNumber = null,
                    title = e.str("name").ifBlank { "Episode ${e.optInt("episode_number", i + 1)}" },
                    overview = e.str("overview"),
                    runtimeMinutes = e.intOr0("runtime"),
                    stillUrl = image(e.optString("still_path").takeIf { it.length > 1 }, ImageSize.STILL),
                    airDate = e.optString("air_date", "").takeIf { it.isNotBlank() && it != "null" },
                    rating = if (e.isNull("vote_average")) null else e.optDouble("vote_average", 0.0).takeIf { it > 0 },
                ),
            )
        }
        return out
    }

    fun seasonInfo(json: JSONObject): SeasonInfo = SeasonInfo(
        number = json.optInt("season_number", 1),
        name = json.str("name"),
        overview = json.str("overview"),
        posterUrl = image(json.optString("poster_path").takeIf { it.length > 1 }, ImageSize.POSTER),
        airDate = json.optString("air_date", ""),
        episodeCount = json.optJSONArray("episodes")?.length() ?: 0,
        episodes = seasonEpisodes(json, json.optInt("season_number", 1)),
    )
}

/** Minimal TMDB genre table so `genre_ids` from list endpoints can be shown. */
internal object GenreTable {
    private val names = mapOf(
        28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime",
        99 to "Documentary", 18 to "Drama", 10751 to "Family", 14 to "Fantasy", 36 to "History",
        27 to "Horror", 10402 to "Music", 9648 to "Mystery", 10749 to "Romance",
        878 to "Science Fiction", 10770 to "TV Movie", 53 to "Thriller", 10752 to "War", 37 to "Western",
        10759 to "Action & Adventure", 10762 to "Kids", 10763 to "News", 10764 to "Reality",
        10765 to "Sci-Fi & Fantasy", 10766 to "Soap", 10767 to "Talk", 10768 to "War & Politics",
    )
    fun nameFor(id: Int): String? = names[id]
}
