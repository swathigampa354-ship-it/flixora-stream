package io.flixora.app.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import io.flixora.app.R

/**
 * Downloading is **disabled in this release** — an explicit product requirement
 * for v2.0.
 *
 * The approved UI keeps every download affordance (icons, progress ring, the
 * Downloads tab, the per-episode state), but there is no worker, no queue, no
 * HLS segment fetcher, no foreground service and no storage permission any
 * more. Every entry point ends in [unavailableMessage] with [Result.Refused].
 *
 * The type surface mirrors the previous implementation so the approved
 * composables did not need redesigning; that also keeps a future real
 * implementation behind the same call sites.
 */
object OfflineDownloads {

    const val unavailableMessage = "Downloads are coming in a future release."

    /** Always empty: nothing is ever stored locally in this release. */
    val downloads: SnapshotStateList<DownloadEntry> = mutableStateListOf()

    fun refresh() = Unit

    fun init(context: android.content.Context) = Unit

    fun get(downloadId: String): DownloadEntry? = null

    fun hasForPlay(playId: String, profileId: String = ""): Boolean = false

    fun statusForPlay(playId: String, profileId: String = ""): PlayDownloadStatus =
        PlayDownloadStatus(playId = playId, state = DlState.Unavailable)

    fun enqueue(
        url: String,
        meta: DownloadMeta,
        audioLanguage: String = "",
        textLanguage: String = "",
        height: Int = 720,
        onResult: (Result<DownloadEntry>) -> Unit,
    ) {
        onResult(Result.failure(Unavailable()))
    }

    fun delete(downloadId: String) = Unit

    fun resume(downloadId: String) = Unit

    fun pause(downloadId: String) = Unit

    fun deleteForProfile(profileId: String) = Unit

    /** No local media exists in this release. */
    fun mediaSource(downloadId: String): String? = null

    /**
     * The player asks for local media through this; a null result means "not
     * downloaded", so playback always falls through to the provider path.
     */
    fun mediaSourceOrNull(downloadId: String?): String? = null

    val messageRes: Int = R.string.downloads_unavailable

    class Unavailable : Exception(unavailableMessage)

    enum class DlState { Unavailable }

    /** Shape the approved ring/progress UI already understands. */
    data class PlayDownloadStatus(
        val playId: String,
        val state: DlState = DlState.Unavailable,
        val progress: Float = 0f,
        val ready: Boolean = false,
        val id: String = playId,
    ) {
        val isDownloading: Boolean get() = false
        val isDone: Boolean get() = false
        val hasError: Boolean get() = false

        // Names the approved download composables already read. Every one is a
        // constant false because nothing is ever downloaded in this release.
        val completed: Boolean get() = false
        val paused: Boolean get() = false
        val queued: Boolean get() = false
        val percent: Int get() = 0
    }

    /** Legacy row type for the Downloads list (never populated). */
    data class DownloadEntry(
        val request: DownloadMeta,
        val state: DlState = DlState.Unavailable,
        val progress: Float = 0f,
        val bytesDownloaded: Long = 0L,
        val sizeBytes: Long = 0L,
    ) {
        val percentDownloaded: Float get() = 0f
        val startTimeMs: Long get() = 0L
    }
}
