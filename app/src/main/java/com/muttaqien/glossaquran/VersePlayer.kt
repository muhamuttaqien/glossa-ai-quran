package com.muttaqien.glossaquran

import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Activity-scoped playback. MediaPlayer callbacks and commands run on the main thread. */
class VersePlayer(
    private val onUnreadable: (String) -> Unit = {},
    private val localPath: (String) -> String? = { null },
    private val streamError: (String) -> Int = { R.string.playback_error },
    private val assets: AssetManager? = null
) {
    var playing by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var active by mutableStateOf(false)
        private set
    var error by mutableStateOf<Int?>(null)
        private set

    internal var listenOptions by mutableStateOf<ListenOptions?>(null)
        private set

    internal var listenProgress by mutableFloatStateOf(0f)
        private set
    private var keepListenControls: (() -> Boolean)? = null
    private var completed = false

    private class Track(val url: String, val onAdvance: () -> Unit = {}) {
        var media: MediaPlayer? = null
        var ready = false
        var linked = false
        var local = false
        var triedLocal = false
        var unreadableLocal = false
        var appliedSpeed = 1f
        var seekingTo: Int? = null
        var pendingSeek: Int? = null

        fun release() {
            val old = media
            media = null
            ready = false
            linked = false
            old?.release()
        }
    }

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private var current: Track? = null
    private var queued: Track? = null
    private var finished: (() -> Unit)? = null

    fun play(url: String, onFinished: () -> Unit) {
        stop()
        begin(url, onFinished)
    }

    internal fun listen(url: String, keepControls: () -> Boolean, onFinished: () -> Unit) {
        stop()
        listenOptions = ListenOptions()
        keepListenControls = keepControls
        begin(url, onFinished)
    }

    private fun begin(url: String, onFinished: () -> Unit) {
        finished = onFinished
        active = true
        loading = true
        val first = Track(url)
        current = first
        prepare(first)
    }

    /** Only continuous playback queues a successor. Listen always plays one track. */
    fun enqueue(url: String, onAdvance: () -> Unit) {
        if (current == null || listenOptions != null) return
        check(queued == null)
        val next = Track(url, onAdvance)
        queued = next
        prepare(next)
    }

    private fun prepare(track: Track) {
        try {
            val media = MediaPlayer()
            track.media = media
            media.setAudioAttributes(attributes)
            media.setOnPreparedListener {
                if (track.media === it) {
                    track.ready = true
                    if (current === track) start(track) else linkIfReady()
                }
            }
            media.setOnCompletionListener {
                if (current === track && track.media === it) advance(track)
            }
            media.setOnSeekCompleteListener {
                if (current === track && track.media === it) {
                    track.seekingTo = null
                    val pending = track.pendingSeek
                    track.pendingSeek = null
                    if (pending != null) seek(track, it, pending) else refreshListenProgress()
                }
            }
            media.setOnErrorListener { failed, _, _ ->
                if (track.media === failed) handleFailure(track, unreadable = true)
                true
            }
            val bundled = if (!track.triedLocal && assets != null) bundledFatihah(track.url) else null
            val file = if (track.triedLocal || bundled != null) null else localPath(track.url)
            track.triedLocal = true
            track.local = file != null || bundled != null
            if (bundled != null && assets != null) {
                assets.openFd(bundled).use { media.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            } else {
                media.setDataSource(file ?: track.url)
            }
            media.prepareAsync()
        } catch (_: Exception) {
            handleFailure(track)
        }
    }

    private fun start(track: Track) {
        try {
            // Android starts a linked successor automatically at the stream boundary.
            if (!track.linked) {
                val media = checkNotNull(track.media)
                media.start()
                listenOptions?.let { applySpeed(track, it.speed) }
            }
            loading = false
            playing = true
            linkIfReady()
        } catch (_: RuntimeException) {
            handleFailure(track)
        }
    }

    private fun applySpeed(track: Track, speed: Float) {
        if (track.appliedSpeed == speed) return
        val media = checkNotNull(track.media)
        media.playbackParams = PlaybackParams().allowDefaults().setPitch(1f).setSpeed(speed)
        track.appliedSpeed = speed
    }

    private fun linkIfReady() {
        val now = current ?: return
        val next = queued ?: return
        if (!now.ready || !next.ready || next.linked) return
        try {
            val media = now.media ?: return
            if (playing && !media.isPlaying) return
            media.setNextMediaPlayer(next.media)
            next.linked = true
        } catch (_: RuntimeException) {
            // Some devices reject chaining. Keep the prepared track for manual start.
        }
    }

    private fun advance(previous: Track) {
        val options = listenOptions
        if (options != null) {
            previous.pendingSeek = null
            previous.seekingTo = null
            val replay = options.nextPass()
            if (replay != null) {
                listenOptions = replay
                listenProgress = 0f
                start(previous)
                return
            }
            if (keepListenControls?.invoke() == true) {
                // Keep the prepared recording available for replay or a backward seek.
                playing = false
                completed = true
                listenProgress = 1f
                listenOptions = options.copy(pass = 1)
                return
            }
        }
        val next = queued
        queued = null
        current = next
        previous.release()
        if (next == null) {
            val done = finished
            stop()
            done?.invoke()
            return
        }
        // A slow connection may still be preparing this same track. Do not reopen it.
        playing = false
        loading = true
        next.onAdvance()
        if (next.ready) start(next) else if (next.media == null) prepare(next)
    }

    private fun handleFailure(track: Track, unreadable: Boolean = false) {
        // A removed or unreadable file may fail between lookup and preparation.
        if (track.local && (unreadable || !track.ready) && (track === current || track === queued)) {
            track.unreadableLocal = true
            if (bundledFatihah(track.url) == null) onUnreadable(track.url)
        }
        if (track.local && !track.ready && (track === current || track === queued)) {
            track.release()
            track.local = false
            prepare(track)
            return
        }
        if (track === queued) {
            // A failed prefetch must not interrupt a recitation. Retry when due.
            if (track.linked) runCatching { current?.media?.setNextMediaPlayer(null) }
            track.release()
        } else if (track === current) {
            if (keepListenControls?.invoke() == true) {
                track.release()
                playing = false
                loading = false
                completed = false
                listenProgress = 0f
            } else {
                stop()
            }
            error = when {
                track.unreadableLocal -> R.string.playback_unreadable
                track.local -> R.string.playback_error
                else -> streamError(track.url)
            }
        }
    }

    internal fun cycleListenRepeat() {
        listenOptions = listenOptions?.cycleRepeat()
    }

    internal fun repeatListenForever() {
        listenOptions = listenOptions?.repeatForever()
    }

    internal fun cycleListenSpeed() {
        val track = current ?: return
        val next = listenOptions?.cycleSpeed() ?: return
        // Nonzero playback parameters can start a paused player. Wait for resume in that case.
        try {
            if (playing) applySpeed(track, next.speed)
            listenOptions = next
        } catch (_: RuntimeException) {
            handleFailure(track)
        }
    }

    internal fun refreshListenProgress() {
        val track = current ?: return
        val media = track.media ?: return
        if (listenOptions == null || !track.ready || completed) return
        try {
            val position = track.pendingSeek ?: track.seekingTo ?: media.currentPosition
            listenProgress = ListenOptions.progress(position, media.duration)
        } catch (_: IllegalStateException) {
            // A decoder failure is handled by the player's error callback.
        }
    }

    internal fun seekListen(forward: Boolean) {
        val track = current ?: return
        val media = track.media ?: return
        if (listenOptions == null || !track.ready) return
        try {
            // Android seeks asynchronously. Accumulate fast taps from the last requested time.
            if (completed && forward) return
            val duration = media.duration
            val position = if (completed) duration else track.pendingSeek ?: track.seekingTo ?: media.currentPosition
            val target = ListenOptions.seekTarget(position, duration, forward) ?: return
            completed = false
            listenProgress = ListenOptions.progress(target, duration)
            if (track.seekingTo == null) seek(track, media, target) else track.pendingSeek = target
        } catch (_: RuntimeException) {
            handleFailure(track)
        }
    }

    private fun seek(track: Track, media: MediaPlayer, target: Int) {
        try {
            track.seekingTo = target
            media.seekTo(target.toLong(), MediaPlayer.SEEK_CLOSEST)
        } catch (_: RuntimeException) {
            handleFailure(track)
        }
    }

    fun toggle() {
        val track = current ?: return
        if (loading) return
        if (listenOptions != null && error != null) {
            error = null
            loading = true
            val retry = Track(track.url)
            current = retry
            prepare(retry)
            return
        }
        val media = track.media ?: return
        if (!playing && listenOptions != null) {
            if (completed) {
                completed = false
                listenProgress = 0f
            }
            start(track)
            return
        }
        try {
            if (playing) media.pause() else media.start()
            playing = !playing
            if (!playing) refreshListenProgress()
            linkIfReady()
        } catch (_: RuntimeException) {
            handleFailure(track)
        }
    }

    fun stop() {
        current?.release()
        queued?.release()
        current = null
        queued = null
        finished = null
        listenOptions = null
        keepListenControls = null
        completed = false
        listenProgress = 0f
        playing = false
        loading = false
        active = false
        error = null
    }
}
