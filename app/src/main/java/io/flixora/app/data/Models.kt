package io.flixora.app.data

import androidx.compose.ui.graphics.Color

enum class TitleType { MOVIE, SERIES }

data class Episode(
    /** NetMirror play id — what player.php takes. */
    val id: String,
    val number: Int,
    val title: String,
    val synopsis: String,
    val durationMin: Int,
    val still: String,
)

data class Season(
    /** NetMirror season id — what episodes.php takes. */
    val id: String,
    val number: Int,
    val episodes: List<Episode>,
)

data class Title(
    /** NetMirror main id — what post.php takes. */
    val id: String,
    val name: String,
    val type: TitleType,
    val year: Int,
    val maturity: String,
    val synopsis: String,
    val genres: List<String>,
    val cast: List<String>,
    val creators: String,
    val poster: String,
    val backdrop: String,
    val durationMin: Int = 0,
    val seasons: List<Season> = emptyList(),
    /** Season NetMirror marks as current (usually the latest) — what the detail page opens on. */
    val defaultSeason: Int = 1,
    val matchPct: Int = 95,
    val isOriginal: Boolean = false,
    val isNew: Boolean = false,
    val top10Rank: Int? = null,
    val tags: List<String> = emptyList(),
    /** Raw metadata from the metadata provider (key/value extras). */
    val details: Map<String, String> = emptyMap(),
    /**
     * Which catalogue identified this title: "tmdb" or "anilist".
     * The UI does not need to care; providers and subtitle lookups do.
     */
    val provider: String = "tmdb",
) {
    val meta: String
        get() = when (type) {
            TitleType.MOVIE -> if (durationMin > 0) "${durationMin / 60}h ${durationMin % 60}m" else ""
            TitleType.SERIES -> when {
                seasons.size == 1 -> "${seasons[0].episodes.size} Episodes"
                seasons.size > 1 -> "${seasons.size} Seasons"
                else -> ""
            }
        }

    /**
     * The 16:9 card artwork the website's home shows for this id
     * (`imgcdn.kim/poster/341/<id>.jpg`). `poster` is the portrait 2:3 art.
     */
    val widePoster: String
        get() {
            // Only numeric ids have the 16:9 `/poster/341/` asset.
            if (id.isBlank() || id.any { !it.isDigit() }) return poster
            val host = Regex("^(https?://[^/]+)").find(poster)?.groupValues?.getOrNull(1)
                ?: "https://imgcdn.kim"
            return "$host/poster/341/$id.jpg"
        }
}

data class Row(val title: String, val items: List<Title>, val style: RowStyle = RowStyle.POSTER)

enum class RowStyle { POSTER, TOP10, CONTINUE, LARGE }

data class Profile(
    val id: String,
    val name: String,
    val color: Color,
    val face: Int,
    val isKids: Boolean = false,
    /** Optional square/portrait artwork used instead of the classic face. */
    val avatarUrl: String = "",
    val autoplayNext: Boolean = true,
    val autoplayPreviews: Boolean = true,
    val pin: String = "",
)

data class ContinueItem(val title: Title, val progress: Float, val label: String)
