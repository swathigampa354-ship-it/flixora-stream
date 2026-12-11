package io.flixora.app.playback

import io.flixora.app.domain.model.PlaybackMode
import io.flixora.app.domain.model.PlaybackTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The provider policy is the safety-critical part of the player: an
 * unauthorised provider must never produce a stream.
 */
class ProviderManagerTest {

    private val manager = ProviderManager()

    private fun provider(
        id: String,
        authorised: Boolean,
        template: String? = "https://example.test/embed/{tmdb}",
    ) = ProviderDefinition(id = id, label = id, hosts = listOf("example.test"), authorised = authorised, embedUrlTemplate = template)

    @Test
    fun unauthorisedProvidersAreRejectedAndReported() {
        val c = manager.candidates(
            providers = listOf(provider("pirate", authorised = false)),
            mediaKey = "tmdb:603:movie", tmdbId = 603, anilistId = null, season = null, episode = null,
        )
        assertTrue(c.natives.isEmpty())
        assertTrue(c.embedded.isEmpty())
        assertEquals(listOf("pirate"), c.rejected)
    }

    @Test
    fun authorisedEmbedProviderExpandsTemplate() {
        val c = manager.candidates(
            providers = listOf(provider("official", authorised = true)),
            mediaKey = "tmdb:603:movie", tmdbId = 603, anilistId = null, season = null, episode = null,
        )
        assertEquals(1, c.embedded.size)
        assertEquals("https://example.test/embed/603", c.embedded[0].url)
        assertEquals(PlaybackMode.EMBEDDED_WEB, c.embedded[0].mode)
    }

    @Test
    fun nativePrefixProvidersArePreferred() {
        val c = manager.candidates(
            providers = listOf(
                provider("embed", authorised = true),
                provider("native:cdn", authorised = true, template = "https://cdn.test/{tmdb}.m3u8"),
            ),
            mediaKey = "tmdb:603:movie", tmdbId = 603, anilistId = null, season = null, episode = null,
        )
        val ordered = c.natives + c.embedded
        assertEquals("native:cdn", ordered.first().providerId)
    }

    @Test
    fun missingTemplateVariablesSkipTheProviderInsteadOfGuessing() {
        val c = manager.candidates(
            providers = listOf(provider("needs-episode", authorised = true, template = "https://e.test/{episode}")),
            mediaKey = "tmdb:603:movie", tmdbId = 603, anilistId = null, season = 1, episode = null,
        )
        assertTrue(c.embedded.isEmpty())
    }

    @Test
    fun providerWithoutTemplateIsIgnored() {
        val c = manager.candidates(
            providers = listOf(provider("broken", authorised = true, template = null)),
            mediaKey = "x", tmdbId = 1, anilistId = null, season = null, episode = null,
        )
        assertTrue(c.natives.isEmpty() && c.embedded.isEmpty())
    }

    @Test
    fun demoStreamsAreAppendedOnlyWhenSupplied() {
        val demo = PlaybackTarget(url = "https://demo.test/a.m3u8", mode = PlaybackMode.NATIVE_HLS, providerId = "demo")
        val without = manager.candidates(emptyList(), "tmdb:1:movie", 1, null, null, null)
        val with = manager.candidates(emptyList(), "tmdb:1:movie", 1, null, null, null, demoStreams = listOf(demo))
        assertTrue(without.natives.isEmpty())
        assertEquals(1, with.natives.size)
    }

    @Test
    fun embeddedEngineBlocksNavigationOffItsAllowlist() {
        val engine = EmbeddedPlayerEngine(allowedHosts = setOf("player.example"), onState = {})
        assertTrue(engine.isAllowedUrl("https://player.example/embed/1"))
        assertTrue(engine.isAllowedUrl("https://cdn.player.example/embed/1"))
        assertFalse(engine.isAllowedUrl("https://evil.test/embed/1"))
        assertFalse("suffix tricks must not pass", engine.isAllowedUrl("https://notplayer.example/embed/1"))
        assertFalse("plain http is refused", engine.isAllowedUrl("http://player.example/embed/1"))
        assertFalse(engine.isAllowedUrl("file:///etc/passwd"))
        assertFalse(engine.isAllowedUrl("javascript:alert(1)"))
    }

    @Test
    fun onlyOneScriptIsInjectableAndItIsReadOnly() {
        val script = EmbeddedPlayerEngine(setOf("player.example")) {}.stateProbeScript()
        assertTrue(script.contains("querySelector('video')"))
        assertFalse(script.contains("document.cookie"))
        assertFalse(script.contains("localStorage"))
        assertFalse(script.contains("innerHTML"))
    }
}
