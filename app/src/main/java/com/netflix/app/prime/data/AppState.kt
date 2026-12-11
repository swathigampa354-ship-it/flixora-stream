package com.netflix.app.prime.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class DlStatus { Queued, Downloading, Paused, Done }

data class DlState(val progress: Float, val status: DlStatus, val sizeMb: Int)

/**
 * Prime state, partitioned by the profile selected in the app.
 *
 * Watchlist, continue-watching positions, downloads, likes and the Favorites
 * picks all live in per-profile stores keyed by the selected profile's id, so
 * a new profile starts with nothing and switching back restores its own data.
 * Watchlist and positions are persisted per profile.
 */
object AppState {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val jobs = mutableMapOf<String, Job>()

    // ------------------------------------------------------------- profile

    /** Id of the profile chosen at the app's profile picker. */
    val profileId: String
        get() = com.netflix.app.data.AppState.profile.value?.id ?: "guest"

    val profileName: String
        get() = com.netflix.app.data.AppState.profile.value?.name ?: "Guest"

    // --------------------------------------------------- per-profile stores

    private val watchlists = HashMap<String, MutableList<String>>()
    private val likeds = HashMap<String, MutableList<String>>()
    private val dislikeds = HashMap<String, MutableList<String>>()
    private val hiddenContinues = HashMap<String, MutableList<String>>()
    private val leagueLists = HashMap<String, MutableList<String>>()
    private val downloadMaps = HashMap<String, MutableMap<String, DlState>>()
    private val progressMaps = HashMap<String, MutableMap<String, Progress>>()
    private val audioMaps = HashMap<String, MutableMap<String, String>>()
    private val loaded = HashSet<String>()

    private fun <T> listFor(map: HashMap<String, MutableList<T>>, id: String): MutableList<T> {
        map[id]?.let { return it }
        val list = mutableStateListOf<T>()
        map[id] = list
        return list
    }

    private fun <T> mapFor(map: HashMap<String, MutableMap<String, T>>, id: String): MutableMap<String, T> {
        map[id]?.let { return it }
        val m = mutableStateMapOf<String, T>()
        map[id] = m
        return m
    }

    val watchlist: MutableList<String>
        get() {
            val id = profileId
            val list = listFor(watchlists, id)
            ensureLoaded(id)
            return list
        }

    val liked: MutableList<String>
        get() = listFor(likeds, profileId)

    val disliked: MutableList<String>
        get() = listFor(dislikeds, profileId)

    val hiddenContinue: MutableList<String>
        get() = listFor(hiddenContinues, profileId)

    val leagues: MutableList<String>
        get() = listFor(leagueLists, profileId)

    val downloads: MutableMap<String, DlState>
        get() = mapFor(downloadMaps, profileId)

    fun hideContinue(id: String) {
        val list = hiddenContinue
        if (id !in list) list.add(id)
    }

    /** Settings choices: label -> selected option. Global, not per profile. */
    val choices = mutableStateMapOf(
        "Streaming quality" to "Better",
        "Download quality" to "Good",
        "Download audio language" to "Original language only",
        "Auto Downloads" to "On",
        "Cast data usage" to "Unlimited",
        "Notifications" to "Off",
        "Autoplay" to "On",
        "Home region" to "India",
        "Languages" to "English",
        "Viewing restrictions" to "U/A 16+",
    )

    /** Settings switches. Global, not per profile. */
    val toggles = mutableStateMapOf(
        "Download on wifi only" to true,
        "Stream on wifi only" to false,
        "Notify when watching on mobile data" to true,
        "Use hardware acceleration" to true,
        "Show live scores" to true,
        "Hide spoilers" to false,
        "Require PIN for purchases" to false,
        "Personalised recommendations" to true,
        "Share usage data (demo, nothing is sent)" to false,
        "Use highest quality on wifi" to true,
    )

    /** Writes a choice and persists it: quality settings survive restarts. */
    fun setChoice(key: String, value: String) {
        choices[key] = value
        saveSettings()
    }

    fun setToggle(key: String, value: Boolean) {
        toggles[key] = value
        saveSettings()
    }

    private fun saveSettings() {
        val p = store ?: return
        val c = JSONObject()
        choices.forEach { (k, v) -> c.put(k, v) }
        val t = JSONObject()
        toggles.forEach { (k, v) -> t.put(k, v) }
        p.edit().putString("choices", c.toString()).putString("toggles", t.toString()).apply()
    }

    fun toggleDislike(id: String) {
        val d = disliked
        if (id in d) d.remove(id) else { d.add(id); liked.remove(id) }
    }

    /** Starts every episode of a season that isn't already downloaded or downloading. */
    fun downloadSeason(id: String, season: Int, episodes: Int) {
        for (e in 1..episodes) {
            val k = epKey(id, season, e)
            if (!downloads.containsKey(k)) start(k)
        }
    }

    fun epKey(id: String, s: Int, e: Int) = "$id:$s:$e"

    // ------------------------------------------------------- resume / continue

    data class Progress(
        val fraction: Float,
        val playId: String,
        val season: Int,
        val episode: Int,
        val updatedAt: Long,
    )

    /** Title id -> playback position for the current profile. */
    val progress: MutableMap<String, Progress>
        get() {
            val id = profileId
            val m = mapFor(progressMaps, id)
            ensureLoaded(id)
            return m
        }

    private var store: SharedPreferences? = null

    fun init(context: Context) {
        if (store == null) {
            store = context.applicationContext.getSharedPreferences("prime_state", Context.MODE_PRIVATE)
        }
        val p = store ?: return
        runCatching {
            p.getString("choices", null)?.let { raw ->
                val o = JSONObject(raw)
                o.keys().forEach { k -> choices[k] = o.optString(k) }
            }
            p.getString("toggles", null)?.let { raw ->
                val o = JSONObject(raw)
                o.keys().forEach { k -> toggles[k] = o.optBoolean(k) }
            }
        }
    }

    /** Loads this profile's persisted watchlist and positions once. */
    private fun ensureLoaded(id: String) {
        if (!loaded.add(id)) return
        val p = store ?: return
        runCatching {
            p.getString("w_$id", null)?.let { raw ->
                val arr = JSONArray(raw)
                val list = watchlists.getOrPut(id) { mutableStateListOf() }
                for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { list.add(it) }
            }
        }
        runCatching {
            p.getString("p_$id", null)?.let { raw ->
                val obj = JSONObject(raw)
                val map = progressMaps.getOrPut(id) { mutableStateMapOf() }
                obj.keys().forEach { key ->
                    val o = obj.optJSONObject(key) ?: return@forEach
                    val f = o.optDouble("f", 0.0).toFloat()
                    if (f <= 0.001f) return@forEach
                    map[key] = Progress(
                        fraction = f,
                        playId = o.optString("p"),
                        season = o.optInt("s", 0),
                        episode = o.optInt("e", 0),
                        updatedAt = o.optLong("t", 0L),
                    )
                }
            }
        }
    }

    fun progressFor(id: String): Progress? = progress[id]

    fun setProgress(id: String, fraction: Float, playId: String, season: Int, episode: Int) {
        if (fraction <= 0.001f) return
        if (fraction >= 0.95f) {
            clearProgress(id)
            return
        }
        progress[id] = Progress(fraction, playId, season, episode, System.currentTimeMillis())
        saveProgress(profileId)
    }

    fun clearProgress(id: String) {
        if (progress.remove(id) != null) saveProgress(profileId)
    }

    private fun saveProgress(id: String) {
        val p = store ?: return
        val obj = JSONObject()
        progressMaps[id]?.forEach { (key, v) ->
            obj.put(key, JSONObject().apply {
                put("f", v.fraction.toDouble())
                put("p", v.playId)
                put("s", v.season)
                put("e", v.episode)
                put("t", v.updatedAt)
            })
        }
        p.edit().putString("p_$id", obj.toString()).apply()
    }

    // --------------------------------------------------------------- watchlist

    fun toggleWatchlist(id: String) {
        val list = watchlist
        if (id in list) list.remove(id) else list.add(0, id)
        saveWatchlist(profileId)
    }

    private fun saveWatchlist(id: String) {
        val p = store ?: return
        val arr = JSONArray()
        watchlists[id]?.forEach { arr.put(it) }
        p.edit().putString("w_$id", arr.toString()).apply()
    }

    // --------------------------------------------------------------- downloads

    /** Extra audio track chosen in the download sheet, per profile. */
    val downloadAudio: MutableMap<String, String>
        get() = mapFor(audioMaps, profileId)

    /** Starts a download with the chosen extra track (null = primary only). */
    fun beginDownload(key: String, extraLanguage: String?) {
        if (extraLanguage.isNullOrBlank()) downloadAudio.remove(key) else downloadAudio[key] = extraLanguage
        onDownloadTap(key)
    }

    fun toggleLike(id: String) {
        val l = liked
        if (id in l) l.remove(id) else { l.add(id); disliked.remove(id) }
    }

    /** Tap behaviour of a download button: start -> pause -> resume. Done is handled by the caller. */
    fun onDownloadTap(key: String) {
        val d = downloads[key]
        when (d?.status) {
            null -> start(key)
            DlStatus.Queued, DlStatus.Downloading -> pause(key)
            DlStatus.Paused -> resume(key)
            DlStatus.Done -> Unit
        }
    }

    private fun start(key: String) {
        // "Download quality" scales the stored size the way Prime's estimates do
        // (Best 0.54 GB/h ... Data Saver 0.13 GB/h).
        val factor = when (choices["Download quality"]) {
            "Best" -> 1f
            "Better" -> 0.56f
            "Data Saver" -> 0.24f
            "Always ask" -> 0.56f
            else -> 0.43f // Good
        }
        val base = 300 + (key.hashCode() and 0x7fffffff) % 1500
        val size = (base * factor).toInt()
        downloads[key] = DlState(0f, DlStatus.Queued, size)
        run(profileId, key, queueDelay = 900)
    }

    fun pause(key: String) {
        jobKey(profileId, key).let { jobs.remove(it)?.cancel() }
        downloads[key]?.let { downloads[key] = it.copy(status = DlStatus.Paused) }
    }

    fun resume(key: String) {
        downloads[key]?.let { downloads[key] = it.copy(status = DlStatus.Queued) }
        run(profileId, key, queueDelay = 500)
    }

    fun delete(key: String) {
        jobKey(profileId, key).let { jobs.remove(it)?.cancel() }
        downloads.remove(key)
    }

    private fun jobKey(profile: String, key: String) = "$profile|$key"

    private fun run(profile: String, key: String, queueDelay: Long) {
        val jk = jobKey(profile, key)
        jobs[jk]?.cancel()
        jobs[jk] = scope.launch {
            delay(queueDelay)
            val map = mapFor(downloadMaps, profile)
            var d = map[key] ?: return@launch
            d = d.copy(status = DlStatus.Downloading)
            map[key] = d
            while (d.progress < 1f) {
                delay(100)
                d = d.copy(progress = (d.progress + 0.012f).coerceAtMost(1f))
                map[key] = d
            }
            map[key] = d.copy(status = DlStatus.Done)
            jobs.remove(jk)
        }
    }
}
