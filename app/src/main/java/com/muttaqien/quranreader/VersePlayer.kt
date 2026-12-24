package com.muttaqien.quranreader

import android.media.AudioAttributes
import android.media.MediaPlayer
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

    private class Track(val url: String, val onAdvance: () -> Unit = {}) {
        var media: MediaPlayer? = null
        var ready = false
        var linked = false
        var local = false
        var triedLocal = false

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
        finished = onFinished
        active = true
        loading = true
        val first = Track(url)
        current = first
        prepare(first)
    }

    /** Only continuous playback queues a successor. Listen always plays one track. */
    fun enqueue(url: String, onAdvance: () -> Unit) {
        if (current == null) return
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
            if (!track.linked) checkNotNull(track.media).start()
            loading = false
            playing = true
            linkIfReady()
        } catch (_: IllegalStateException) {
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

    fun toggle() {
        val track = current ?: return
        val media = track.media ?: return
        if (loading) return
        try {
            if (playing) media.pause() else media.start()
            playing = !playing
            linkIfReady()
        } catch (_: IllegalStateException) {
            handleFailure(track)
        }
    }

    fun stop() {
        current?.release()
        queued?.release()
        current = null
        queued = null
        finished = null
        playing = false
        loading = false
        active = false
        error = null
    }
}
