package io.flixora.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

/**
 * Disk-backed library state, one bundle per profile.
 *
 * Three small JSON blobs per profile — My List, ratings, watch marks — are
 * cheap enough for SharedPreferences, and `apply()` writes are async but
 * ordered, so a mutation followed by a process kill cannot lose the newer
 * value. Keys are namespaced by profile id so switching profiles swaps the
 * library the way the real app does.
 *
 * Watch marks store the play id alongside the fraction: a series' progress
 * belongs to one episode, and resuming the next episode at the old fraction
 * would drop the viewer into the middle of a cold open.
 */
object AppStore {

    private const val PREFS = "flixora_state"
    private const val KEY_PROFILE = "last_profile"
    private const val KEY_HOME_CACHE = "home_cache"
    private const val KEY_PROFILES = "profiles"

    private fun key(kind: String, profileId: String) = "$kind.$profileId"

    @Volatile
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }
    }

    /** The profile whose library was open last, so a cold start comes back to it. */
    fun lastProfile(): String? = prefs?.getString(KEY_PROFILE, null)

    fun setLastProfile(profileId: String) {
        prefs?.edit { putString(KEY_PROFILE, profileId) }
    }

    /** Last successful home feed, serialized so a cold start has content instantly. */
    fun homeCache(): String? = prefs?.getString(KEY_HOME_CACHE, null)

    fun homeFromWeb(): Boolean = prefs?.getBoolean("home_from_web", false) == true

    fun setHomeFromWeb(value: Boolean) {
        prefs?.edit { putBoolean("home_from_web", value) }
    }

    fun setHomeCache(json: String) {
        prefs?.edit { putString(KEY_HOME_CACHE, json) }
    }

    /** Serialized custom profile list. Defaults live in Repository when absent. */
    fun profilesJson(): String? = prefs?.getString(KEY_PROFILES, null)

    /** True when this install already has state, i.e. it is an upgrade, not a first run. */
    fun hasState(): Boolean = prefs?.all.orEmpty().isNotEmpty()

    fun setProfilesJson(json: String) {
        prefs?.edit { putString(KEY_PROFILES, json) }
    }

    // ----------------------------------------------------------------- my list

    fun myList(profileId: String): List<String> {
        val raw = prefs?.getString(key("mylist", profileId), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
        }.getOrDefault(emptyList())
    }

    fun setMyList(profileId: String, ids: List<String>) {
        val arr = JSONArray()
        ids.forEach(arr::put)
        prefs?.edit { putString(key("mylist", profileId), arr.toString()) }
    }

    // ------------------------------------------------------------------ ratings

    fun liked(profileId: String): Map<String, Int> {
        val raw = prefs?.getString(key("liked", profileId), null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { id ->
                    val v = obj.optInt(id, 0)
                    if (v != 0) put(id, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun setLiked(profileId: String, values: Map<String, Int>) {
        val obj = JSONObject()
        values.forEach { (id, v) -> obj.put(id, v) }
        prefs?.edit { putString(key("liked", profileId), obj.toString()) }
    }

    // ------------------------------------------------------------- watch marks

    fun progress(profileId: String): Map<String, Float> {
        val raw = prefs?.getString(key("progress", profileId), null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { id ->
                    val p = obj.optDouble(id, 0.0).toFloat()
                    if (p > 0f) put(id, p)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun setProgress(profileId: String, values: Map<String, Float>) {
        val obj = JSONObject()
        values.forEach { (id, p) -> obj.put(id, p.toDouble()) }
        prefs?.edit { putString(key("progress", profileId), obj.toString()) }
    }

    fun lastPlay(profileId: String): Map<String, String> {
        val raw = prefs?.getString(key("lastplay", profileId), null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { id ->
                    val playId = obj.optString(id)
                    if (playId.isNotBlank()) put(id, playId)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun setLastPlay(profileId: String, values: Map<String, String>) {
        val obj = JSONObject()
        values.forEach { (id, playId) -> obj.put(id, playId) }
        prefs?.edit { putString(key("lastplay", profileId), obj.toString()) }
    }

    /**
     * Wipes **all** local personal data: profiles, lists, ratings, progress and
     * the cached feed. This is what the Settings "Reset local data" action calls;
     * uninstalling has the same effect because nothing leaves the device.
     */
    fun clearAll() {
        prefs?.edit { clear() }
    }

    /** Wipes a profile's library. */
    fun clear(profileId: String) {
        prefs?.edit {
            remove(key("mylist", profileId))
            remove(key("liked", profileId))
            remove(key("progress", profileId))
            remove(key("lastplay", profileId))
        }
    }
}
