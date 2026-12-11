package io.flixora.app.playback

import android.content.Context
import java.io.File
import java.util.zip.ZipInputStream
import java.io.ByteArrayInputStream

/**
 * Subtitle plumbing shared by the native and embedded players.
 *
 * Everything here is best-effort: a malformed subtitle file must never break
 * playback, so every entry point returns null instead of throwing.
 */
object SubtitleConverter {

    /**
     * Media3 renders WebVTT natively, so SRT is converted and VTT/SSA/ASS are
     * passed through (SSA/ASS lose styling but stay readable, which is the
     * documented limitation).
     */
    fun toWebVtt(body: String, format: String): String = when (format.lowercase()) {
        "vtt" -> body
        "srt" -> srtToVtt(body)
        "ass", "ssa" -> assToVtt(body)
        else -> srtToVtt(body)
    }

    fun srtToVtt(srt: String): String {
        val normalised = srt
            .replace("\r\n", "\n")
            .replace('\uFEFF', ' ')
            .replace(Regex("(?m)^\\s*\\d+\\s*$"), "")      // cue numbers
            .replace(Regex("(\\d{2}:\\d{2}:\\d{2}),(\\d{3})"), "$1.$2")  // comma → dot
            .trim()
        return "WEBVTT\n\n" + normalised + "\n"
    }

    /** Minimal ASS/SSA → VTT: keeps timing and dialogue text, drops styling. */
    fun assToVtt(ass: String): String {
        val out = StringBuilder("WEBVTT\n\n")
        var index = 1
        ass.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (!line.startsWith("Dialogue:")) return@forEach
            val fields = line.removePrefix("Dialogue:").split(',')
            if (fields.size < 10) return@forEach
            val start = assTime(fields[1].trim()) ?: return@forEach
            val end = assTime(fields[2].trim()) ?: return@forEach
            val text = fields.drop(9).joinToString(",")
                .replace(Regex("\\{[^}]*}"), "")
                .replace("\\N", "\n")
                .trim()
            if (text.isEmpty()) return@forEach
            out.append(index++).append('\n')
            out.append(start).append(" --> ").append(end).append('\n')
            out.append(text).append("\n\n")
        }
        return out.toString()
    }

    private fun assTime(value: String): String? {
        // 0:00:12.34
        val parts = value.split(':', '.')
        if (parts.size < 4) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val s = parts[2].toIntOrNull() ?: return null
        val cs = parts[3].toIntOrNull() ?: 0
        return "%02d:%02d:%02d.%03d".format(h, m, s, cs * 10)
    }
}

/** Small on-disk cache for converted subtitles (never user data). */
object SubtitleCache {
    private fun dir(context: Context): File =
        File(context.cacheDir, "subs").apply { mkdirs() }

    fun fileFor(context: Context, url: String): File =
        File(dir(context), url.hashCode().toUInt().toString(16) + ".vtt")

    fun get(context: Context, url: String): String? =
        fileFor(context, url).takeIf { it.exists() }?.readText()

    fun put(context: Context, url: String, body: String) {
        runCatching { fileFor(context, url).writeText(body) }
    }

    fun clear(context: Context) {
        runCatching { dir(context).listFiles()?.forEach { it.delete() } }
    }
}

/** Extracts the first subtitle file from a ZIP payload (10 MB decompression cap). */
object SubtitleZip {
    private const val MAX_BYTES = 10 * 1024 * 1024

    fun firstSubtitle(bytes: ByteArray): Pair<String, String>? = runCatching {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.lowercase()
                if (name.endsWith(".srt") || name.endsWith(".vtt") ||
                    name.endsWith(".ass") || name.endsWith(".ssa")
                ) {
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val read = zip.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_BYTES) return@runCatching null
                        out.write(buffer, 0, read)
                    }
                    val format = name.substringAfterLast('.')
                    return@runCatching format to out.toString("UTF-8")
                }
                entry = zip.nextEntry
            }
            null
        }
    }.getOrNull()
}
