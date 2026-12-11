package io.flixora.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleConverterTest {

    private val srt = """
        1
        00:00:01,000 --> 00:00:03,500
        Hello there.

        2
        00:00:04,000 --> 00:00:06,000
        General Kenobi.
    """.trimIndent()

    @Test
    fun srtBecomesWebVtt() {
        val vtt = SubtitleConverter.srtToVtt(srt)
        assertTrue(vtt.startsWith("WEBVTT"))
        assertTrue(vtt.contains("00:00:01.000 --> 00:00:03.500"))
        assertTrue(vtt.contains("Hello there."))
        assertFalse("cue numbers must be dropped", vtt.contains("\n1\n"))
    }

    @Test
    fun vttPassesThroughUnchanged() {
        val body = "WEBVTT\n\n00:00.000 --> 00:01.000\nhi\n"
        assertEquals(body, SubtitleConverter.toWebVtt(body, "vtt"))
    }

    @Test
    fun assKeepsTextAndTimingAndDropsStyling() {
        val ass = """
            [Script Info]
            ScriptType: v4.00+

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,{\i1}Hello{\i0} world
        """.trimIndent()
        val vtt = SubtitleConverter.assToVtt(ass)
        assertTrue(vtt.startsWith("WEBVTT"))
        assertTrue(vtt.contains("00:00:01.000 --> 00:00:03.000"))
        assertTrue(vtt.contains("Hello world"))
        assertFalse(vtt.contains("\\i1"))
    }

    @Test
    fun unknownFormatIsTreatedAsSrtInsteadOfThrowing() {
        val vtt = SubtitleConverter.toWebVtt(srt, "weird")
        assertTrue(vtt.startsWith("WEBVTT"))
    }

    @Test
    fun brokenInputDoesNotThrow() {
        val vtt = SubtitleConverter.assToVtt("Dialogue: nonsense")
        assertEquals("WEBVTT\n\n", vtt)
    }
}
