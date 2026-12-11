package io.flixora.app.domain.repository

import io.flixora.app.domain.model.MediaDetail
import io.flixora.app.domain.model.MediaItem
import io.flixora.app.domain.model.MediaKind
import io.flixora.app.domain.model.MediaRow
import io.flixora.app.domain.model.Page
import io.flixora.app.domain.model.SeasonInfo
import io.flixora.app.domain.model.SubtitleTrack

/**
 * One interface the UI depends on, so screen code never touches HTTP, JSON or a
 * provider-specific id again. Implemented by
 * [io.flixora.app.data.repository.CatalogueRepository].
 */
interface CatalogueRepository {

    /** Home rails. [refresh] bypasses the in-memory copy. */
    suspend fun home(refresh: Boolean = false): List<MediaRow>

    /** Browse/search. [kind] filters movies vs series vs anime. */
    suspend fun search(query: String, kind: MediaKind? = null, page: Int = 1): Page<MediaItem>

    suspend fun browse(kind: MediaKind?, genre: String?, page: Int = 1): Page<MediaItem>

    suspend fun detail(key: String): MediaDetail?

    suspend fun season(key: String, season: Int): SeasonInfo?

    /** Subtitle tracks for one item/episode. Empty list on any failure. */
    suspend fun subtitles(
        key: String,
        season: Int? = null,
        episode: Int? = null,
        language: String? = null,
    ): List<SubtitleTrack>
}
