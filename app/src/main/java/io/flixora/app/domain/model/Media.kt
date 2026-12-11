package io.flixora.app.domain.model

/**
 * Provider-neutral identity for a piece of media.
 *
 * The NetMirror build keyed everything off one opaque string that only that
 * backend understood. Catalogue items can now be identified by any of the
 * upstream ids we know about, plus a stable local key used by the database and
 * navigation routes.
 */
data class MediaId(
    /** TMDB numeric id, when the title comes from TMDB. */
    val tmdb: Int? = null,
    /** AniList numeric id, when the title comes from AniList. */
    val anilist: Int? = null,
    /** IMDb id (`tt…`), used by some providers. */
    val imdb: String? = null,
    /** Where this entry was first discovered. */
    val source: Source = Source.TMDB,
    /** Series/movie discriminator as TMDB understands it. */
    val kind: MediaKind = MediaKind.MOVIE,
) {
    enum class Source { TMDB, ANILIST }

    /** Stable key for Room + navigation. Never changes for the same title. */
    val key: String
        get() = when {
            source == Source.ANILIST && anilist != null -> "anilist:$anilist"
            tmdb != null -> "tmdb:$tmdb:$kindKey"
            anilist != null -> "anilist:$anilist"
            imdb != null -> "imdb:$imdb"
            else -> "unknown"
        }

    private val kindKey: String
        get() = if (kind == MediaKind.TV) "tv" else "movie"

    companion object {
        /** An id we could not parse (legacy or corrupted local row). */
        fun kindless() = MediaId(source = Source.TMDB, kind = MediaKind.MOVIE)

        fun movie(tmdb: Int) = MediaId(tmdb = tmdb, source = Source.TMDB, kind = MediaKind.MOVIE)
        fun tv(tmdb: Int) = MediaId(tmdb = tmdb, source = Source.TMDB, kind = MediaKind.TV)
        fun anime(anilist: Int) = MediaId(anilist = anilist, source = Source.ANILIST, kind = MediaKind.TV)

        /** Parses the key produced by [key]; used by navigation routes. */
        fun fromKey(key: String): MediaId? {
            val parts = key.split(":")
            return when {
                parts.size == 3 && parts[0] == "tmdb" ->
                    parts[1].toIntOrNull()?.let {
                        MediaId(tmdb = it, source = Source.TMDB,
                            kind = if (parts[2] == "tv") MediaKind.TV else MediaKind.MOVIE)
                    }
                parts.size == 2 && parts[0] == "anilist" ->
                    parts[1].toIntOrNull()?.let { MediaId(anilist = it, source = Source.ANILIST) }
                parts.size == 2 && parts[0] == "imdb" -> MediaId(imdb = parts[1])
                else -> null
            }
        }
    }
}

enum class MediaKind { MOVIE, TV, ANIME }

/** One episode, normalised across TMDB and AniList. */
data class EpisodeInfo(
    val seasonNumber: Int,
    /** Episode number within the season (1-based). */
    val number: Int,
    /** Absolute episode number, when the metadata source provides one. */
    val absoluteNumber: Int? = null,
    val title: String,
    val overview: String = "",
    val runtimeMinutes: Int = 0,
    val stillUrl: String? = null,
    val airDate: String? = null,
    val rating: Double? = null,
)

data class SeasonInfo(
    val number: Int,
    val name: String = "",
    val overview: String = "",
    val posterUrl: String? = null,
    val airDate: String? = null,
    val episodeCount: Int = 0,
    val episodes: List<EpisodeInfo> = emptyList(),
)

data class PersonCredit(
    val name: String,
    val character: String = "",
    val profileUrl: String? = null,
)

/** A catalogue item as the UI understands it (images already absolute URLs). */
data class MediaItem(
    val id: MediaId,
    val title: String,
    /** Original-language title, when different from [title]. */
    val originalTitle: String = "",
    val kind: MediaKind,
    val overview: String = "",
    val year: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    val runtimeMinutes: Int = 0,
    val certification: String = "",
    val seasons: Int = 0,
    val episodes: Int = 0,
)

/** Full detail page payload. */
data class MediaDetail(
    val item: MediaItem,
    val tagline: String = "",
    val status: String = "",
    val studio: String = "",
    val cast: List<PersonCredit> = emptyList(),
    val crew: List<PersonCredit> = emptyList(),
    val seasonList: List<SeasonInfo> = emptyList(),
    val recommendations: List<MediaItem> = emptyList(),
    val similar: List<MediaItem> = emptyList(),
    val trailerUrl: String? = null,
    /** Absolute URL of an external review/see-more page, if any. */
    val homepage: String? = null,
) {
    val isSeries: Boolean get() = item.kind != MediaKind.MOVIE
}

/** A titled rail of items (Home rows, Categories, etc.). */
data class MediaRow(
    val title: String,
    val items: List<MediaItem>,
    val style: RowStyle = RowStyle.POSTER,
)

enum class RowStyle { POSTER, TOP10, CONTINUE, LARGE }

/** Paged result wrapper used by search/discover/browse. */
data class Page<T>(
    val results: List<T>,
    val page: Int = 1,
    val totalPages: Int = 1,
    val totalResults: Int = 0,
) {
    val hasMore: Boolean get() = page < totalPages
}

/** Everything the player needs to start a stream, from any provider. */
data class PlaybackTarget(
    val url: String,
    val mode: PlaybackMode,
    val providerId: String,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val audioLanguages: List<String> = emptyList(),
)

enum class PlaybackMode { NATIVE_HLS, NATIVE_DASH, NATIVE_MP4, EMBEDDED_WEB }

/** A subtitle track, already resolvable by the player. */
data class SubtitleTrack(
    val id: String,
    val language: String,
    val label: String,
    /** Direct .srt/.vtt URL, or null when the track is embedded in the stream. */
    val url: String? = null,
    val format: String = "srt",
    val isHearingImpaired: Boolean = false,
    val isAiTranslated: Boolean = false,
    val source: String? = null,
)
