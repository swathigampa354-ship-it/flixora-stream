package io.flixora.app.data.mapper

import io.flixora.app.domain.model.SubtitleTrack
import org.json.JSONObject

/**
 * Maps the Worker's normalised subtitle payload (`{results:[…]}`) to domain
 * tracks. The Worker already resolved relative Wyzie URLs and ranked entries;
 * this layer only enforces what the player needs (https, known format).
 */
object SubtitleMapper {

    fun tracks(json: JSONObject): List<SubtitleTrack> {
        val arr = json.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<SubtitleTrack>(arr.length())
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val url = row.optString("url", "")
            if (!url.startsWith("https://")) continue      // never load over cleartext
            val format = row.optString("format", "srt").lowercase()
            if (format !in setOf("srt", "vtt", "ass", "ssa")) continue
            out.add(
                SubtitleTrack(
                    id = row.optString("id", "sub$i"),
                    language = row.optString("language", "und"),
                    label = row.optString("display", "Subtitle").ifBlank { "Subtitle" },
                    url = url,
                    format = format,
                    isHearingImpaired = row.optBoolean("hearingImpaired", false),
                    isAiTranslated = row.optBoolean("aiTranslated", false),
                    source = row.optString("source", "").takeIf { it.isNotBlank() },
                ),
            )
        }
        return out
    }
}
