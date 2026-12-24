package com.muttaqien.quranreader

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Activity-scoped playback. MediaPlayer callbacks and commands run on the main thread. */
class VersePlayer(
    private val onUnreadable: (String) -> Unit = {},
    private val localPath: (String) -> String? = { null }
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

    private class Track(val url: String, val onAdvance: () -> Unit = {}) {
        var media: MediaPlayer? = null
        var ready = false
        var linked = false
        var local = false
        var triedLocal = false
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

    fun play(url: String, singleAyah: Boolean = false, onFinished: () -> Unit) {
        stop()
        if (singleAyah) listenOptions = ListenOptions()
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
                    if (pending != null) seek(track, it, pending)
                }
            }
            media.setOnErrorListener { failed, _, _ ->
                if (track.media === failed) handleFailure(track, unreadable = true)
                true
            }
            val file = if (track.triedLocal) null else localPath(track.url)
            track.triedLocal = true
            track.local = file != null
            media.setDataSource(file ?: track.url)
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
                val speed = listenOptions?.speed
                if (speed != null && speed != track.appliedSpeed) {
                    media.playbackParams = PlaybackParams().allowDefaults().setPitch(1f).setSpeed(speed)
                    track.appliedSpeed = speed
                }
            }
            loading = false
            playing = true
            linkIfReady()
        } catch (_: RuntimeException) {
            handleFailure(track)
        }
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
        val replay = listenOptions?.nextPass()
        if (replay != null) {
            listenOptions = replay
            previous.pendingSeek = null
            previous.seekingTo = null
            // Starting a completed MediaPlayer replays the same prepared recording.
            start(previous)
            return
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
            onUnreadable(track.url)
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
            stop()
            error = R.string.playback_error
        }
    }

    internal fun setListenRepeat(count: Int?) {
        val options = listenOptions ?: return
        if (count in ListenOptions.counts && count != options.totalPlays) {
            listenOptions = options.copy(totalPlays = count, pass = 1)
        }
    }

    // The options menu pauses playback first. Nonzero PlaybackParams can start paused
    // media on Android, so apply the new speed only on the next explicit resume.
    internal fun setListenSpeed(speed: Float) {
        val options = listenOptions ?: return
        if (!playing && speed in ListenOptions.speeds) listenOptions = options.copy(speed = speed)
    }

    internal fun seekListen(forward: Boolean) {
        val track = current ?: return
        val media = track.media ?: return
        if (listenOptions == null || !track.ready) return
        try {
            // Android seeks asynchronously. Accumulate fast taps from the last requested time.
            val position = track.pendingSeek ?: track.seekingTo ?: media.currentPosition
            val target = ListenOptions.seekTarget(position, media.duration, forward) ?: return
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
        val media = track.media ?: return
        if (loading) return
        if (!playing && listenOptions != null) {
            start(track)
            return
        }
        try {
            if (playing) media.pause() else media.start()
            playing = !playing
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
        playing = false
        loading = false
        active = false
        error = null
    }
}
