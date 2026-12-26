package com.muttaqien.glossaquran

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class ApiStatus { Off, Unverified, Ready, Problem, Rejected }

// Owned by a single client session. Never keep keys, prompts or upstream errors here.
internal class ApiHealth {
    var status by mutableStateOf(ApiStatus.Unverified)
        private set

    private var persist: ((String?) -> Unit)? = null

    @Synchronized
    fun attach(saved: String?, write: (String?) -> Unit) {
        status = ApiStatus.entries.firstOrNull { it.name == saved && it != ApiStatus.Off }
            ?: ApiStatus.Unverified
        persist = write
    }

    // A late reply from a replaced key or a signed-out user must not update storage.
    @Synchronized
    fun detach() { persist = null }

    @Synchronized
    fun record(result: ApiStatus) {
        status = result
        persist?.invoke(result.takeUnless { it == ApiStatus.Unverified || it == ApiStatus.Off }?.name)
    }

    fun complete(error: Throwable?) {
        val notice = (error as? LunaFailure)?.notice?.id
        if (error is CancellationException || error is IllegalArgumentException ||
            notice == R.string.glossa_duplicate) return
        record(when {
            error == null -> ApiStatus.Ready
            notice == R.string.api_key_rejected || notice == R.string.api_key_unreadable ||
                notice == R.string.api_denied || notice == R.string.glossa_login ||
                notice == R.string.glossa_invited -> ApiStatus.Rejected
            else -> ApiStatus.Problem
        })
    }

    suspend fun <T> track(block: suspend () -> T): T {
        val result = try {
            block()
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            complete(error)
            throw error
        }
        currentCoroutineContext().ensureActive()
        record(if (result is GlossaUsage && (result.capped || result.remaining.values.any { it == 0 }))
            ApiStatus.Problem else ApiStatus.Ready)
        return result
    }
}
