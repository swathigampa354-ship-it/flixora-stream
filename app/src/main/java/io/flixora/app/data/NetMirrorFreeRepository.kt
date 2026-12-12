package io.flixora.app.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import io.flixora.app.core.network.BackendClient
import io.flixora.app.data.mapper.SubtitleMapper
import io.flixora.app.data.mapper.TmdbMapper
import io.flixora.app.domain.model.MediaDetail
import io.flixora.app.domain.model.MediaId
import io.flixora.app.domain.model.MediaItem
import io.flixora.app.domain.model.MediaKind
import io.flixora.app.domain.model.MediaRow
import io.flixora.app.domain.model.Page
import io.flixora.app.domain.model.SeasonInfo
import io.flixora.app.domain.model.SubtitleTrack
import io.flixora.app.domain.repository.CatalogueRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Replaces the NetMirror-backed `Repository` while keeping the exact UI-facing
 * types (`Title`, `Row`, `RowStyle`) the approved screens already consume.
 *
 * Data sources: TMDB and AniList via our Cloudflare Worker (see [BackendClient]).
 * Nothing in this class knows a NetMirror host, cookie, header or id.
 *
 * `Title.id` keeps its original *shape* (a string) but is now the provider-
 * neutral `MediaId.key`, so navigation routes and bookmark keys keep working
 * while ids are independent of any backend response format.
 */
object Catalogue : CatalogueRepository {

    // ---- UI-observable state (same fields the screens already read) ----------
    val rows = mutableStateListOf<Row>()
    val loading = mutableStateOf(false)
    val error = mutableStateOf<String?>(null)
    val loaded = mutableStateOf(false)
    var fromWebHome: Boolean = false
        private set

    /** Every item we have seen, keyed by [MediaId.key] — acts as the detail cache. */
    private val cache = LinkedHashMap<String, Title>()

    private val client = BackendClient { io.flixora.app.core.di.ServiceLocator.backendBaseUrl() }

    /** Bound concurrency so a weak device and a free Worker plan are both happy. */
    private val gate = Semaphore(4)

    fun byId(id: String): Title? = cache[id]

    /** Every title currently on the home feed (what the old `Repository.catalog` was). */
    val catalog: List<Title>
        get() = rows.flatMap { it.items }.distinctBy { it.id }

    /** Genre list for the Categories panel, derived from loaded rows. */
    val genres: List<String>
        get() = catalog.flatMap { it.genres }.distinct().sortedBy { it.lowercase() }

    /** Kept for call-site compatibility; anime now arrives in the home feed. */
    val animeSeeds: List<Title>
        get() = catalog.filter { isAnime(it) }

    private suspend fun <T> guarded(block: suspend () -> T): T? = gate.withPermit {
        withTimeoutOrNull(20_000) { runCatching { block() }.getOrNull() }
    }

    /* ------------------------------------------------------------ home feed */

    override suspend fun home(refresh: Boolean): List<MediaRow> {
        if (!client.isConfigured) {
            error.value = "Backend not configured. Add your Worker URL in Settings."
            return rows.map { it.toDomain() }
        }
        if (loaded.value && !refresh) return rows.map { it.toDomain() }
        loading.value = true
        error.value = null
        try {
            coroutineScope {
                val trendingMovie = async { guarded { client.movieList("trending") } }
                val trendingTv = async { guarded { client.tvList("trending") } }
                val popularMovie = async { guarded { client.movieList("popular") } }
                val popularTv = async { guarded { client.tvList("popular") } }
                val topRated = async { guarded { client.movieList("top_rated") } }
                val nowPlaying = async { guarded { client.movieList("now_playing") } }
                val onAir = async { guarded { client.tvList("on_the_air") } }

                val tmdbMovie = trendingMovie.await()?.let { TmdbMapper.items(it, MediaKind.MOVIE) }.orEmpty()
                val tmdbTv = trendingTv.await()?.let { TmdbMapper.items(it, MediaKind.TV) }.orEmpty()
                val popMovie = popularMovie.await()?.let { TmdbMapper.items(it, MediaKind.MOVIE) }.orEmpty()
                val popTv = popularTv.await()?.let { TmdbMapper.items(it, MediaKind.TV) }.orEmpty()
                val top = topRated.await()?.let { TmdbMapper.items(it, MediaKind.MOVIE) }.orEmpty()
                val now = nowPlaying.await()?.let { TmdbMapper.items(it, MediaKind.MOVIE) }.orEmpty()
                val air = onAir.await()?.let { TmdbMapper.items(it, MediaKind.TV) }.orEmpty()

                val fresh = buildList {
                    if (tmdbMovie.isNotEmpty()) add(Row("Trending Now", tmdbMovie.map { it.toTitle() }))
                    if (tmdbTv.isNotEmpty()) add(Row("Trending Series", tmdbTv.map { it.toTitle() }, RowStyle.LARGE))
                    if (top.isNotEmpty()) add(Row("Top 10 in Movies Today", rank(top).map { it.toTitle() }, RowStyle.TOP10))
                    // Anime rail: an anime-labelled TMDB query, so the catalogue never
                    // depends on a second upstream being reachable.
                    val animeSeed = guarded {
                        client.discover("tv", GenreIds.ANIMATION, "popularity.desc", 1)
                    }?.let { TmdbMapper.items(it, MediaKind.TV) }.orEmpty()
                    if (animeSeed.isNotEmpty()) add(Row("Anime Spotlight", animeSeed.map { it.toTitle() }))
                    if (popMovie.isNotEmpty()) add(Row("Popular Movies", popMovie.map { it.toTitle() }))
                    if (popTv.isNotEmpty()) add(Row("Popular Series", popTv.map { it.toTitle() }))
                    if (now.isNotEmpty()) add(Row("Now Playing", now.map { it.toTitle() }))
                    if (air.isNotEmpty()) add(Row("Airing Today", air.map { it.toTitle() }, RowStyle.LARGE))
                }
                if (fresh.isEmpty()) {
                    error.value = "Could not reach the catalogue service."
                } else {
                    rows.clear()
                    rows.addAll(fresh)
                    loaded.value = true
                }
            }
        } finally {
            loading.value = false
        }
        return rows.map { it.toDomain() }
    }

    private fun rank(items: List<MediaItem>): List<MediaItem> = items.take(10).mapIndexed { i, it ->
        it.copy() // ranking is applied in toTitle(rank = i + 1)
    }

    /** Continue Watching, derived from locally stored progress. */
    fun continueWatching(profileId: String): Row? {
        val progress = AppState.progress
        if (progress.isEmpty()) return null
        val items = progress.entries
            .sortedByDescending { it.value }
            .mapNotNull { (key, fraction) ->
                cache[key]?.takeIf { fraction in 0.01f..0.98f }?.let { title ->
                    ContinueItem(title, fraction, "${(fraction * 100).toInt()}% watched")
                }
            }
        if (items.isEmpty()) return null
        return Row("Continue Watching", items.map { it.title }, RowStyle.CONTINUE)
    }

    /* --------------------------------------------------------------- search */

    override suspend fun search(query: String, kind: MediaKind?, page: Int): Page<MediaItem> {
        if (query.isBlank() || !client.isConfigured) return Page(emptyList())
        val tmdbType = when (kind) {
            MediaKind.MOVIE -> "movie"
            MediaKind.TV, MediaKind.ANIME -> "tv"
            null -> "multi"
        }
        val tmdbPage = guarded { client.search(query, tmdbType, page) }
            ?.let { TmdbMapper.items(it, kind) }.orEmpty()
        // Anime is searched through TMDB's multilingual text search; see
        // docs/ANIME_SOURCE_DECISION.md for why AniList is not the source here.
        val merged = tmdbPage.distinctBy { it.id.key }
        cacheAll(merged)
        return Page(merged, page, if (merged.isEmpty()) 1 else page + 1, merged.size)
    }

    override suspend fun browse(kind: MediaKind?, genre: String?, page: Int): Page<MediaItem> {
        if (!client.isConfigured) return Page(emptyList())
        val tmdbType = if (kind == MediaKind.ANIME) "tv" else if (kind == MediaKind.MOVIE) "movie" else "tv"
        val body = guarded { client.discover(tmdbType, GenreIds.idFor(genre), "popularity.desc", page) }
        val items = body?.let { TmdbMapper.items(it, if (tmdbType == "movie") MediaKind.MOVIE else MediaKind.TV) }.orEmpty()
        cacheAll(items)
        val totalPages = body?.optInt("total_pages", 1) ?: 1
        return Page(items, page, totalPages, body?.optInt("total_results", items.size) ?: items.size)
    }

    /* --------------------------------------------------------------- detail */

    override suspend fun detail(key: String): MediaDetail? {
        val id = MediaId.fromKey(key) ?: return null
        val body = when {
            id.tmdb != null && id.kind == MediaKind.TV -> guarded { client.tv(id.tmdb) }
                ?.let { TmdbMapper.detail(it, MediaKind.TV) }
            id.tmdb != null -> guarded { client.movie(id.tmdb) }?.let { TmdbMapper.detail(it, MediaKind.MOVIE) }
            else -> null
        } ?: return null
        cacheAll(listOf(body.item) + body.recommendations + body.similar)
        // Anime seasons are synthesised; TMDB seasons still need their episodes.
        if (id.tmdb != null && body.seasonList.isNotEmpty() && body.seasonList.all { it.episodes.isEmpty() }) {
            // Episode lists load on demand in [season]; nothing to prefetch here.
        }
        return body
    }

    override suspend fun season(key: String, season: Int): SeasonInfo? {
        val id = MediaId.fromKey(key) ?: return null
        if (id.tmdb == null) {
            // Anime: derive from the detail payload (synthesised episode list).
            return detail(key)?.seasonList?.firstOrNull { it.number == season }
        }
        val body = guarded { client.season(id.tmdb, season) } ?: return null
        val info = TmdbMapper.seasonInfo(body)
        cacheAll(emptyList())
        return info
    }

    override suspend fun subtitles(
        key: String,
        season: Int?,
        episode: Int?,
        language: String?,
    ): List<SubtitleTrack> {
        val id = MediaId.fromKey(key) ?: return emptyList()
        // Only TMDB ids are supported by the subtitle service; anime falls back
        // to the same id space when TMDB lists it, otherwise no subtitles.
        val tmdb = id.tmdb ?: return emptyList()
        val type = if (id.kind == MediaKind.MOVIE) "movie" else "tv"
        val body = guarded { client.subtitles(tmdb, type, season, episode, language) } ?: return emptyList()
        return SubtitleMapper.tracks(body)
    }

    /* ------------------------------------------------------------- helpers */

    fun cacheAll(items: List<MediaItem>) {
        items.forEach { item ->
            val existing = cache[item.id.key]
            val rank = existing?.top10Rank
            cache[item.id.key] = item.toTitle(rank)
        }
    }

    fun isAnime(t: Title): Boolean = t.id.startsWith("anilist:") || t.genres.any { it == "Animation" && t.id.startsWith("anilist:") }

    /* ------------------------------------- legacy-compatible detail accessors */

    /**
     * Detail payload expressed as the `Title` the approved details screen
     * renders (seasons included, episodes loaded lazily by [seasonEpisodes]).
     */
    suspend fun detailTitle(key: String): Title? {
        val detail = detail(key) ?: return null
        val item = detail.item
        val base = item.toTitle()
        val seasons = detail.seasonList.map { it.toSeason(item.id.key) }
        cacheAll(listOf(item) + detail.recommendations + detail.similar)
        val merged = base.copy(
            cast = detail.cast.map { it.name },
            creators = detail.crew.joinToString(", ") { it.name },
            synopsis = item.overview.ifBlank { base.synopsis },
            seasons = seasons,
            defaultSeason = seasons.firstOrNull { it.episodes.isNotEmpty() }?.number ?: 1,
            details = buildMap {
                if (detail.tagline.isNotBlank()) put("Tagline", detail.tagline)
                if (detail.status.isNotBlank()) put("Status", detail.status)
                if (detail.studio.isNotBlank()) put("Studio", detail.studio)
                if (item.certification.isNotBlank()) put("Certification", item.certification)
                if (item.runtimeMinutes > 0) put("Runtime", "${item.runtimeMinutes} min")
            },
            tags = detail.recommendations.take(6).map { it.title },
        )
        cache[key] = merged
        return merged
    }

    /** Episodes for one season, using the synthetic season id from [toSeason]. */
    suspend fun seasonEpisodes(mediaKey: String, seasonId: String): List<Episode> {
        val number = seasonId.substringAfterLast("|s").toIntOrNull() ?: return emptyList()
        val info = season(mediaKey, number) ?: return emptyList()
        return info.episodes.map { it.toEpisode(mediaKey) }
    }

    /** Recommendations / similar titles for the "More Like This" tab. */
    suspend fun related(mediaKey: String): List<Title> {
        val detail = detail(mediaKey) ?: return emptyList()
        val pool = (detail.recommendations + detail.similar).distinctBy { it.id.key }
        cacheAll(pool)
        return pool.take(20).map { it.toTitle() }
    }

    /* Current profile ------------------------------------------------------- */

    /**
     * Profiles still live in the existing local store ([AppState]); this is a
     * thin bridge so screens that used `Repository.profiles` keep compiling.
     */
    val profiles: List<Profile>
        get() = LocalProfiles.all

    fun loadProfiles() {
        // No-op: profiles are read from disk on first access. Kept so the
        // Application startup path does not change shape.
    }

    fun clear() {
        rows.clear()
        cache.clear()
        loaded.value = false
        error.value = null
    }

}


/**
 * Local-only profiles. The old app kept them in the removed NetMirror-spanning
 * `Repository`; they now live in the same SharedPreferences store the rest of
 * the local user data uses, and can be reset from Settings.
 */
object LocalProfiles {
    /** Default single-user profile, used on a fresh install (no sign-in). */
    private val default = listOf(
        Profile(
            id = "p1",
            name = "You",
            color = androidx.compose.ui.graphics.Color(0xFF1E6FE8),
            face = 1,
        ),
    )

    val all: List<Profile>
        get() {
            val raw = AppStore.profilesJson() ?: return default
            val arr = runCatching { org.json.JSONArray(raw) }.getOrNull() ?: return default
            if (arr.length() == 0) return default
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Profile(
                    id = o.optString("id", "p${i + 1}"),
                    name = o.optString("name", "Profile"),
                    color = androidx.compose.ui.graphics.Color(o.optLong("color", 0xFF1E6FE8)),
                    face = o.optInt("face", 1),
                    isKids = o.optBoolean("kids", false),
                    avatarUrl = o.optString("avatar", ""),
                    autoplayNext = o.optBoolean("autoplayNext", true),
                    autoplayPreviews = o.optBoolean("autoplayPreviews", false),
                    pin = o.optString("pin", ""),
                )
            }.ifEmpty { default }
        }

    /** Creates or replaces a profile, keeping the on-disk order stable. */
    fun upsert(profile: Profile): List<Profile> {
        val current = all
        val next = if (current.any { it.id == profile.id }) {
            current.map { if (it.id == profile.id) profile else it }
        } else {
            current + profile
        }
        save(next)
        return next
    }

    /** Removes a profile; the last one cannot be deleted (there is no sign-in). */
    fun delete(id: String): Boolean {
        val current = all
        if (current.size <= 1) return false
        if (current.none { it.id == id }) return false
        save(current.filterNot { it.id == id })
        return true
    }

    fun save(profiles: List<Profile>) {
        val arr = org.json.JSONArray()
        profiles.forEach { p ->
            arr.put(
                org.json.JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("color", p.color.value.toLong())
                    .put("face", p.face)
                    .put("kids", p.isKids)
                    .put("avatar", p.avatarUrl)
                    .put("autoplayNext", p.autoplayNext)
                    .put("autoplayPreviews", p.autoplayPreviews)
                    .put("pin", p.pin),
            )
        }
        AppStore.setProfilesJson(arr.toString())
    }
}

/** TMDB genre ids used by the discover/browse endpoint. */
internal object GenreIds {
    /** TMDB Animation genre — drives the Anime rail and Anime filter. */
    const val ANIMATION = "16"

    private val byName = mapOf(
        "Action" to "28", "Adventure" to "12", "Animation" to "16", "Comedy" to "35",
        "Crime" to "80", "Documentary" to "99", "Drama" to "18", "Family" to "10751",
        "Fantasy" to "14", "History" to "36", "Horror" to "27", "Music" to "10402",
        "Mystery" to "9648", "Romance" to "10749", "Science Fiction" to "878",
        "TV Movie" to "10770", "Thriller" to "53", "War" to "10752", "Western" to "37",
        "Action & Adventure" to "10759", "Kids" to "10762", "News" to "10763",
        "Reality" to "10764", "Sci-Fi & Fantasy" to "10765", "Soap" to "10766",
        "Talk" to "10767", "War & Politics" to "10768",
    )

    fun idFor(genre: String?): String? {
        if (genre.isNullOrBlank() || genre.equals("all", true)) return null
        byName[genre]?.let { return it }
        val key = byName.keys.firstOrNull { it.equals(genre, true) }
        return key?.let { byName[it] }
    }

    fun names(): List<String> = byName.keys.toList()
}
