package com.netflix.app.util

import kotlinx.coroutines.CancellationException

/**
 * runCatching without the cancellation trap.
 *
 * The stdlib helper catches every Throwable, including CancellationException, so
 * a coroutine that was cancelled (screen left, new query typed, tab switched)
 * still runs its onFailure branch and writes stale state. This version rethrows
 * cancellation and only converts real failures to Result.
 */
suspend fun <T> runCatchingCancellable(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
