package io.flixora.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-id parsing and template expansion drive every provider URL we build. */
class PlaybackResolverTest {

    @Test
    fun movieUnitsHaveNoSeasonOrEpisode() {
        val (season, episode) = PlaybackResolver.parseUnit("tmdb:603:movie")
        assertNull(season)
        assertNull(episode)
    }

    @Test
    fun episodeUnitsParse() {
        val (season, episode) = PlaybackResolver.parseUnit("tmdb:1399:tv|s1|e2")
        assertEquals(1, season)
        assertEquals(2, episode)
    }

    @Test
    fun malformedUnitFailsClosed() {
        assertEquals(null to null, PlaybackResolver.parseUnit("nonsense"))
        assertEquals(null to null, PlaybackResolver.parseUnit("a|s1"))
    }

    @Test
    fun noLocalSubtitleHackExists() {
        assertNull(PlaybackResolver.localSubtitle())
    }

    @Test
    fun candidateMapsToPlaybackTargetWithoutLosingIdentity() {
        val c = PlaybackResolver.Candidate(
            providerId = "vidsrc",
            providerLabel = "VidSrc",
            url = "https://vsembed.su/embed/movie/603",
            mode = io.flixora.app.domain.model.PlaybackMode.EMBEDDED_WEB,
            hosts = setOf("vsembed.su"),
            providerOwnsControls = true,
        )
        val target = c.toTarget()
        assertEquals("vidsrc", target.providerId)
        assertEquals("https://vsembed.su/embed/movie/603", target.url)
        assertTrue(c.providerOwnsControls)
    }
}
