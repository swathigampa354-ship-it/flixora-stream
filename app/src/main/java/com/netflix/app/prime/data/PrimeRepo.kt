package com.netflix.app.prime.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Prime catalogue, read from the same endpoints the website uses (the /pv endpoints).
 *
 * The home rails are the site's own rows, in the site's order, with the site's
 * artwork: `/pv/341/<id>.jpg` for the 16:9 cards. Nothing is generated here.
 */
object PrimeRepo {
    const val OTT = "pv"

    val rails = mutableStateListOf<Rail>()
    val hero = mutableStateListOf<Title>()

    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private val cache = LinkedHashMap<String, Title>()
    private val detailed = HashSet<String>()
    private var loaded = false

    suspend fun load(force: Boolean = false) {
        if (loading || (loaded && !force)) return
        loading = true
        error = null
        try {
            val home = PrimeSite.home()
            if (home.rails.isEmpty() && home.slides.isEmpty()) throw PrimeSite.SiteException("No Prime titles returned")

            // Hero: the site's slider. Artwork is Amazon's own banner + logo PNG.
            val slides = home.slides.map { s ->
                val base = cache[s.id] ?: stub(s.id, s.title, PrimeSite.poster(s.id))
                base.copy(
                    name = s.title.ifBlank { base.name },
                    synopsis = s.synopsis.ifBlank { base.synopsis },
                    maturity = s.maturity.ifBlank { base.maturity },
                    backdrop = s.image.ifBlank { PrimeSite.backdrop(s.id) },
                    logo = s.logo,
                ).also { cache[s.id] = it }
            }
            hero.clear()
            hero.addAll(slides)

            rails.clear()
            home.rails.forEach { r ->
                val items = r.ids.distinct().map { id ->
                    cache[id] ?: stub(id, "", PrimeSite.poster(id)).also { cache[id] = it }
                }
                if (items.isNotEmpty()) rails += Rail(r.title, RailStyle.Landscape, items)
            }

            // The slider gives ids and copy but no names; the site shows a logo
            // image there. Resolve the names for the few hero cards so the app
            // has something to show until the logo loads.
            resolveHeroNames(slides.map { it.id })
            loaded = true
        } catch (e: Exception) {
            error = e.message ?: "Couldn't load Prime"
        } finally {
            loading = false
        }
    }

    private suspend fun resolveHeroNames(ids: List<String>) {
        if (ids.isEmpty()) return
        val posts = coroutineScope {
            ids.map { id ->
                async(Dispatchers.IO) { runCatching { PrimeSite.post(id) }.getOrNull() }
            }.awaitAll()
        }
        posts.filterNotNull().forEach { json ->
            val id = json.optString("id").ifBlank { return@forEach }
            val t = toTitle(id, json)
            cache[id] = t
            val i = hero.indexOfFirst { it.id == id }
            if (i >= 0) {
                hero[i] = hero[i].copy(name = t.name, kind = t.kind, year = t.year, minutes = t.minutes, genres = t.genres)
            }
        }
    }

    fun byId(id: String): Title? = cache[id]

    /** Never crashes on an id that has not been resolved yet. */
    fun titleOrStub(id: String): Title = cache[id] ?: stub(id, "", PrimeSite.poster(id)).also { cache[id] = it }

    /** Full metadata for the details page (post.php), cached. */
    suspend fun details(id: String): Title? = withContext(Dispatchers.IO) {
        val known = cache[id]
        if (known != null && id in detailed) return@withContext known
        val json = runCatching { PrimeSite.post(id) }.getOrNull() ?: return@withContext known
        val t = toTitle(id, json)
        cache[id] = t
        detailed += id
        val i = hero.indexOfFirst { it.id == id }
        if (i >= 0) hero[i] = hero[i].copy(kind = t.kind, year = t.year, minutes = t.minutes, genres = t.genres)
        t
    }

    suspend fun search(query: String): List<Title> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        PrimeSite.search(query).map { hit ->
            val kind = if (hit.runtime.contains("season", true) || hit.runtime.equals("series", true)) Kind.Series else Kind.Movie
            val year = hit.year.filter { it.isDigit() }.toIntOrNull() ?: 0
            val minutes = parseDuration(hit.runtime)
            val existing = cache[hit.id]
            if (existing != null && existing.name.isNotBlank()) existing
            else Title(
                id = hit.id,
                name = hit.title.ifBlank { "Untitled" },
                kind = kind,
                year = year,
                maturity = "",
                minutes = minutes,
                rating = 0.0,
                genres = emptyList(),
                synopsis = "",
                c1 = 0xFF0B2A33,
                c2 = 0xFF1399FF,
                motif = hit.id.hashCode().and(0x7fffffff) % 8,
                original = false,
                videoUrl = hit.id,
                cast = emptyList(),
                director = "",
                poster = PrimeSite.poster(hit.id),
                backdrop = PrimeSite.backdrop(hit.id),
            ).also { cache[hit.id] = it }
        }
    }

    fun related(t: Title): List<Title> {
        val seen = HashSet<String>()
        val out = ArrayList<Title>()
        for (rail in rails) {
            for (item in rail.items) {
                if (item.id == t.id || !seen.add(item.id)) continue
                out += item
                if (out.size >= 12) return out
            }
        }
        return out
    }

    /** Episode id for a series episode, otherwise the title id the site plays. */
    fun playId(title: Title, season: Int, episode: Int): String {
        if (title.kind == Kind.Series && season > 0) {
            title.seasons.getOrNull(season - 1)?.episodes?.getOrNull(episode - 1)
                ?.videoUrl?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return title.id
    }

    suspend fun playerUrl(playId: String): String = PrimeSite.playerUrl(playId)

    // ---------------------------------------------------------------- mapping

    private fun stub(id: String, name: String, poster: String): Title = Title(
        id = id,
        name = name.ifBlank { "" },
        kind = Kind.Movie,
        year = 0,
        maturity = "",
        minutes = 0,
        rating = 0.0,
        genres = emptyList(),
        synopsis = "",
        c1 = 0xFF0B2A33,
        c2 = 0xFF1399FF,
        motif = id.hashCode().and(0x7fffffff) % 8,
        original = false,
        videoUrl = id,
        cast = emptyList(),
        director = "",
        poster = poster,
        backdrop = PrimeSite.backdrop(id),
    )

    private suspend fun toTitle(id: String, post: JSONObject): Title {
        val kind = if (post.optString("type") == "m") Kind.Movie else Kind.Series
        val genres = post.optString("genre")
            .split(',').map { it.trim() }.filter { it.isNotBlank() }
            .ifEmpty { listOf("Drama") }
        val cast = post.optString("cast")
            .split(',').map { it.trim() }.filter { it.isNotBlank() }
        val rating = Regex("([0-9]+(?:\\.[0-9]+)?)").find(post.optString("match"))
            ?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val minutes = parseDuration(post.optString("runtime"))
        val hash = id.hashCode().and(0x7fffffff)

        val seasons = if (kind == Kind.Series) seasonList(id, post) else emptyList()

        return Title(
            id = id,
            name = post.optString("title").ifBlank { "Untitled" },
            kind = kind,
            year = post.optString("year").filter { it.isDigit() }.toIntOrNull() ?: 0,
            maturity = post.optString("ua"),
            minutes = minutes,
            rating = rating,
            genres = genres,
            synopsis = post.optString("desc"),
            c1 = 0xFF0B2A33 or (hash % 0x00FFFFFF).toLong(),
            c2 = 0xFF1399FF.toLong(),
            motif = hash % 8,
            original = false,
            videoUrl = id,
            cast = cast,
            director = post.optString("director"),
            seasons = seasons,
            progress = null,
            poster = PrimeSite.poster(id),
            backdrop = PrimeSite.backdrop(id),
        )
    }

    /**
     * post.php returns one season of episodes plus the `season[]` index. Older
     * seasons are fetched from episodes.php; a series opens with every season
     * populated so the season picker works.
     */
    private suspend fun seasonList(id: String, post: JSONObject): List<Season> {
        val refs = post.optJSONArray("season")
        val inlineObjs = post.optJSONArray("episodes")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        }.orEmpty()
        if (refs == null && inlineObjs.isEmpty()) return emptyList()

        fun episodesOf(objs: List<JSONObject>): List<Episode> {
            val out = ArrayList<Episode>()
            objs.forEachIndexed { i, o ->
                val epId = o.optString("id")
                if (epId.isBlank()) return@forEachIndexed
                val epNo = o.optString("ep").filter { it.isDigit() }.toIntOrNull() ?: (i + 1)
                val seasonNo = o.optString("s").filter { it.isDigit() }.toIntOrNull() ?: 1
                out += Episode(
                    season = seasonNo,
                    number = epNo,
                    title = o.optString("t").ifBlank { "Episode $epNo" },
                    minutes = parseDuration(o.optString("time")),
                    synopsis = o.optString("ep_desc"),
                    videoUrl = epId,
                    airDate = o.optString("r_date"),
                )
            }
            return out
        }

        // The post's own episodes are the current season, matched by their `s`.
        val current = episodesOf(inlineObjs)
        val currentNumber = current.firstOrNull()?.season ?: 1

        val numbers = ArrayList<Pair<Int, String>>() // season number -> season id
        if (refs != null) {
            for (i in 0 until refs.length()) {
                val o = refs.optJSONObject(i) ?: continue
                val sid = o.optString("id")
                val num = o.optString("s").filter { it.isDigit() }.toIntOrNull() ?: (i + 1)
                if (sid.isNotBlank()) numbers += num to sid
            }
        }
        if (numbers.isEmpty()) return listOf(Season(currentNumber, current))

        val fetched = HashMap<Int, List<Episode>>()
        if (current.isNotEmpty()) fetched[currentNumber] = current
        val rest = numbers.filter { it.first != currentNumber }.take(12)

        coroutineScope {
            val gate = Semaphore(3)
            rest.map { (num, sid) ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        val objs = runCatching { PrimeSite.episodes(id, sid) }.getOrDefault(emptyList())
                        num to episodesOf(objs)
                    }
                }
            }.awaitAll()
        }.forEach { (num, eps) -> fetched[num] = eps }

        return numbers.sortedBy { it.first }.map { (num, _) -> Season(num, fetched[num].orEmpty()) }
    }

    private fun parseDuration(label: String): Int {
        if (label.isBlank()) return 0
        if (label.contains("Season", true) || label.contains("episode", true)) return 0
        val hours = Regex("(\\d+)\\s*h", RegexOption.IGNORE_CASE)
            .find(label)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val minutes = Regex("(\\d+)\\s*m", RegexOption.IGNORE_CASE)
            .find(label)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        return hours * 60 + minutes
    }
}
