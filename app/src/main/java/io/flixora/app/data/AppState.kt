package io.flixora.app.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf

/**
 * Per-profile library state: My List, ratings and watch marks.
 *
 * Carried over from the approved app unchanged in behaviour — every mutation is
 * written straight through to [AppStore] (SharedPreferences), so a process
 * death loses at most the seconds since the last flush. It was moved out of the
 * deleted `Repository` because it has nothing to do with the catalogue source:
 * it is purely local user data.
 *
 * Clearing app data or uninstalling resets all of it (see `AppStore.clearAll`).
 */
object AppState {
    val profile = mutableStateOf<Profile?>(null)
    val myList = mutableStateListOf<String>()
    val liked = mutableStateMapOf<String, Int>()   // 1 = like, 2 = love, -1 = not for me
    val progress = mutableStateMapOf<String, Float>()

    /** Which unit (episode or movie) each title's mark belongs to. */
    private val lastPlay = mutableStateMapOf<String, String>()
    private var loadedFor: String? = null

    /** Reopens the profile whose library was last in use. */
    fun restore() {
        val id = AppStore.lastProfile() ?: return
        LocalProfiles.all.firstOrNull { it.id == id }?.let(::selectProfile)
    }

    /** Re-reads the current profile after a name/icon/colour edit. */
    fun refreshProfile() {
        val current = profile.value ?: return
        LocalProfiles.all.firstOrNull { it.id == current.id }?.let { profile.value = it }
    }

    fun selectProfile(p: Profile) {
        profile.value = p
        loadedFor = p.id
        AppStore.setLastProfile(p.id)
        myList.clear(); myList.addAll(AppStore.myList(p.id))
        liked.clear(); liked.putAll(AppStore.liked(p.id))
        progress.clear(); progress.putAll(AppStore.progress(p.id))
        lastPlay.clear(); lastPlay.putAll(AppStore.lastPlay(p.id))
    }

    private fun pid(): String =
        loadedFor ?: profile.value?.id ?: LocalProfiles.all.firstOrNull()?.id.orEmpty()

    // ------------------------------------------------------------- My List

    fun toggleMyList(id: String) {
        if (id in myList) myList.remove(id) else myList.add(0, id)
        AppStore.setMyList(pid(), myList.toList())
    }

    fun inMyList(id: String): Boolean = id in myList

    // ------------------------------------------------------------- ratings

    fun rate(id: String, value: Int?) {
        if (value == null) liked.remove(id) else liked[id] = value
        AppStore.setLiked(pid(), liked.toMap())
    }

    // ------------------------------------------------------ watch progress

    /**
     * Records a watch mark against the exact unit it was captured on.
     * A finished title (>= 95%) drops its mark so Continue Watching does not
     * resurrect it; a rewind during the same session never loses the furthest
     * point already reached.
     */
    fun setProgress(titleId: String, unitId: String, fraction: Float) {
        if (!fraction.isFinite()) return
        val f = fraction.coerceIn(0f, 1f)
        if (f >= 0.95f) { clearProgress(titleId); return }
        if (f <= 0f) return
        val marked = lastPlay[titleId]
        val existing = progress[titleId]
        if (marked == unitId && existing != null && f < existing) return
        progress[titleId] = f
        lastPlay[titleId] = unitId
        flush()
    }

    /**
     * Claims a title for a newly selected episode before the first media state
     * arrives, so switching episodes and leaving quickly still resumes correctly.
     */
    fun beginPlayback(titleId: String, unitId: String) {
        progress[titleId] = 0.001f
        lastPlay[titleId] = unitId
        flush()
    }

    fun clearProgress(titleId: String) {
        if (titleId !in progress && titleId !in lastPlay) return
        progress.remove(titleId)
        lastPlay.remove(titleId)
        flush()
    }

    /** The unit (episode or movie) of the last watch mark, if any. */
    fun resumeUnit(titleId: String): String? = lastPlay[titleId]

    /** Fraction to resume at, or null when the mark belongs to another episode. */
    fun resumeFraction(titleId: String, unitId: String?): Float? {
        val p = progress[titleId]?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: return null
        if (p <= 0f || p >= 0.95f) return null
        val marked = lastPlay[titleId] ?: return p
        return if (unitId == null || marked == unitId) p else null
    }

    /** Batched write so frequent progress ticks do not thrash SharedPreferences. */
    private var lastFlushAt = 0L
    private fun flush(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastFlushAt < 1_000L) return
        lastFlushAt = now
        AppStore.setProgress(pid(), progress.toMap())
        AppStore.setLastPlay(pid(), lastPlay.toMap())
    }

    fun flushNow() = flush(force = true)

    // ------------------------------------------------------ continue watching

    fun continueWatching(): List<ContinueItem> = progress.entries
        .filter { it.value > 0f && it.value < 0.95f }
        .sortedByDescending { it.value }
        .mapNotNull { (id, p) ->
            val title = Catalogue.byId(id) ?: return@mapNotNull null
            val label = if (title.type == TitleType.SERIES) {
                "Resume"
            } else {
                "${((1 - p) * title.durationMin).toInt()}m left"
            }
            ContinueItem(title, p, label)
        }
}
