package io.flixora.app.data

import io.flixora.app.domain.model.EpisodeInfo
import io.flixora.app.domain.model.MediaId
import io.flixora.app.domain.model.MediaItem
import io.flixora.app.domain.model.MediaKind
import io.flixora.app.domain.model.MediaRow
import io.flixora.app.domain.model.SeasonInfo

/**
 * Adapters between the provider-neutral domain models and the `Title`/`Row`
 * shapes the approved composables already render.
 *
 * Keeping this in one file means the UI does not change when the catalogue
 * source changes again, and it documents exactly which legacy fields are now
 * derived from which domain field.
 */

fun MediaItem.toTitle(top10Rank: Int? = null): Title = Title(
    id = id.key,
    name = title,
    type = if (kind == MediaKind.MOVIE) TitleType.MOVIE else TitleType.SERIES,
    year = year.toIntOrNull() ?: 0,
    maturity = certification,
    synopsis = overview,
    genres = genres,
    cast = emptyList(),
    creators = "",
    poster = posterUrl.orEmpty(),
    backdrop = backdropUrl ?: posterUrl.orEmpty(),
    durationMin = runtimeMinutes,
    seasons = emptyList(),
    defaultSeason = 1,
    matchPct = rating?.let { (it * 10).toInt().coerceIn(50, 99) } ?: 95,
    isOriginal = false,
    isNew = false,
    top10Rank = top10Rank,
    tags = emptyList(),
    details = emptyMap(),
    provider = id.source.name.lowercase(),
)

fun Title.toDomainItem(): MediaItem {
    val parsed = MediaId.fromKey(id)
    val kind = when {
        parsed?.anilist != null || provider == "anilist" -> MediaKind.ANIME
        type == TitleType.MOVIE -> MediaKind.MOVIE
        else -> MediaKind.TV
    }
    return MediaItem(
        id = parsed ?: MediaId.kindless(),
        title = name,
        kind = kind,
        overview = synopsis,
        year = if (year > 0) year.toString() else "",
        posterUrl = poster.takeIf { it.isNotBlank() },
        backdropUrl = backdrop.takeIf { it.isNotBlank() },
        rating = matchPct / 10.0,
        genres = genres,
        runtimeMinutes = durationMin,
        certification = maturity,
    )
}

private fun MediaId.Companion.kindless(): MediaId = MediaId()

fun Row.toDomain(): MediaRow = MediaRow(
    title = title,
    items = items.map { it.toDomainItem() },
    style = when (style) {
        RowStyle.TOP10 -> io.flixora.app.domain.model.RowStyle.TOP10
        RowStyle.CONTINUE -> io.flixora.app.domain.model.RowStyle.CONTINUE
        RowStyle.LARGE -> io.flixora.app.domain.model.RowStyle.LARGE
        else -> io.flixora.app.domain.model.RowStyle.POSTER
    },
)

fun MediaRow.toRow(): Row = Row(
    title = title,
    items = items.map { it.toTitle() },
    style = when (style) {
        io.flixora.app.domain.model.RowStyle.TOP10 -> RowStyle.TOP10
        io.flixora.app.domain.model.RowStyle.CONTINUE -> RowStyle.CONTINUE
        io.flixora.app.domain.model.RowStyle.LARGE -> RowStyle.LARGE
        else -> RowStyle.POSTER
    },
)

/** Converts a domain episode into the legacy `Episode` the episode list renders. */
fun EpisodeInfo.toEpisode(mediaKey: String): Episode = Episode(
    id = "$mediaKey|s$seasonNumber|e$number",
    number = number,
    title = title,
    synopsis = overview,
    durationMin = runtimeMinutes,
    still = stillUrl.orEmpty(),
)

fun SeasonInfo.toSeason(mediaKey: String): Season = Season(
    id = "$mediaKey|s$number",
    number = number,
    episodes = episodes.map { it.toEpisode(mediaKey) },
)

/** Parses the synthetic episode id produced by [toEpisode]. */
fun parseEpisodeId(episodeId: String): Triple<String, Int?, Int?>? {
    val parts = episodeId.split("|")
    if (parts.size != 3) return null
    val mediaKey = parts[0]
    val season = parts[1].removePrefix("s").toIntOrNull()
    val episode = parts[2].removePrefix("e").toIntOrNull()
    return Triple(mediaKey, season, episode)
}
