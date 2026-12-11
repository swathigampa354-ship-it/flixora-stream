package io.flixora.app.domain

import io.flixora.app.domain.model.MediaId
import io.flixora.app.domain.model.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The local identity scheme is the key everything else (routes, DB) relies on. */
class MediaIdTest {

    @Test
    fun movieKeyIncludesKind() {
        assertEquals("tmdb:603:movie", MediaId.movie(603).key)
    }

    @Test
    fun tvKeyIncludesKind() {
        assertEquals("tmdb:1399:tv", MediaId.tv(1399).key)
    }

    @Test
    fun animeKeyUsesAniList() {
        assertEquals("anilist:21", MediaId.anime(21).key)
    }

    @Test
    fun imdbOnlyKey() {
        assertEquals("imdb:tt0111161", MediaId(imdb = "tt0111161").key)
    }

    @Test
    fun roundTripThroughKey() {
        listOf(MediaId.movie(603), MediaId.tv(1399), MediaId.anime(21)).forEach { id ->
            val parsed = MediaId.fromKey(id.key)
            assertEquals("round trip failed for ${id.key}", id.key, parsed?.key)
        }
    }

    @Test
    fun parsedKindSurvives() {
        val tv = MediaId.fromKey("tmdb:1399:tv")!!
        assertEquals(MediaKind.TV, tv.kind)
        val movie = MediaId.fromKey("tmdb:603:movie")!!
        assertEquals(MediaKind.MOVIE, movie.kind)
    }

    @Test
    fun garbageKeyIsRejectedRatherThanGuessed() {
        assertNull(MediaId.fromKey(""))
        assertNull(MediaId.fromKey("netmirror:abc"))
        assertNull(MediaId.fromKey("tmdb:notanumber:movie"))
        assertNull(MediaId.fromKey("tmdb:603:movie:extra"))
    }

    @Test
    fun unknownIdNeverProducesAKeyCollision() {
        assertTrue(MediaId().key == "unknown")
    }
}
