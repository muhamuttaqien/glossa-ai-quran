package com.muttaqien.glossaquran

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.VolumeShaper
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal const val OPENING_DURATION_MS = 6_500L
private const val REVEAL_END_MS = 2_350L
private const val EXIT_START_MS = OPENING_DURATION_MS - 1_100L

internal data class OpeningFrame(
    val lift: Float, val title: Float, val tagline: Float, val release: Float,
    val artwork: Float, val backdrop: Float
)

// Each phase eases to rest at both ends. All values come from the same display frame.
internal fun openingFrame(elapsedMs: Long): OpeningFrame {
    fun phase(start: Long, end: Long): Float {
        val t = ((elapsedMs - start).toFloat() / (end - start)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
    return OpeningFrame(
        lift = phase(180, 1_380),
        title = phase(840, 1_640),
        tagline = phase(1_150, 2_000),
        release = phase(1_550, REVEAL_END_MS),
        artwork = 1f - phase(EXIT_START_MS, OPENING_DURATION_MS - 350),
        backdrop = 1f - phase(EXIT_START_MS + 280, OPENING_DURATION_MS)
    )
}

internal fun shouldShowOpening(restored: Boolean, action: String?, flags: Int): Boolean =
    !restored && action == Intent.ACTION_MAIN && flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0

// Separate from the reciter and Listen players. All callbacks run on the main thread.
internal class OpeningAudio(private val context: Context) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { if (it < 0) release() }
        .build()
    private val ready = CompletableDeferred<Boolean>()
    private var player: MediaPlayer? = null
    // Retain the envelope until playback ends so GC cannot remove the fade early.
    private var envelope: VolumeShaper? = null
    private var ownsFocus = false

    suspend fun start() {
        val audio = manager ?: return
        if (ready.isCompleted) return
        try {
            if (audio.isMusicActive || audio.mode != AudioManager.MODE_NORMAL ||
                audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) return
            val media = MediaPlayer()
            player = media
            media.setAudioAttributes(attributes)
            media.setOnPreparedListener { ready.complete(true) }
            media.setOnCompletionListener { release() }
            media.setOnErrorListener { _, _, _ -> release(); true }
            context.resources.openRawResourceFd(R.raw.taawudz_al_afasy).use {
                media.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            media.prepareAsync()
            if (withTimeoutOrNull(450L) { ready.await() } != true || player !== media) {
                release()
                return
            }
            ownsFocus = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            if (!ownsFocus) {
                release()
                return
            }
            // Fade only the initial silence and the tail, leaving the recitation at its original speed.
            val curve = VolumeShaper.Configuration.Builder()
                .setDuration(OPENING_DURATION_MS)
                .setInterpolatorType(VolumeShaper.Configuration.INTERPOLATOR_TYPE_LINEAR)
                .setCurve(
                    floatArrayOf(0f, .025f, .954f, .966f, .977f, .989f, 1f),
                    floatArrayOf(0f, 1f, 1f, .85f, .5f, .15f, 0f)
                )
                .build()
            // A device without working volume shaping can still play the original clip.
            envelope = runCatching {
                media.createVolumeShaper(curve).also { it.apply(VolumeShaper.Operation.PLAY) }
            }.getOrNull()
            media.start()
        } catch (e: kotlinx.coroutines.CancellationException) {
            release()
            throw e
        } catch (e: Exception) {
            Log.w("GlossaOpening", "Opening audio unavailable", e)
            release()
        }
    }

    fun release() {
        ready.complete(false)
        val media = player
        player = null
        media?.release()
        envelope = null
        if (ownsFocus) {
            ownsFocus = false
            manager?.abandonAudioFocusRequest(focus)
        }
    }
}

@Composable
internal fun OpeningScreen(
    audio: OpeningAudio, frame: MutableState<OpeningFrame>, onFinished: () -> Unit
) {
    val finish by rememberUpdatedState(onFinished)
    DisposableEffect(audio) { onDispose { audio.release() } }
    LaunchedEffect(audio) {
        audio.start()
        if (ValueAnimator.areAnimatorsEnabled()) {
            val start = withFrameNanos { it }
            while (true) {
                val elapsed = withFrameNanos { (it - start) / 1_000_000L }
                frame.value = openingFrame(elapsed)
                if (elapsed >= OPENING_DURATION_MS) break
                // Leave the static reading interval idle instead of requesting every frame.
                if (elapsed in REVEAL_END_MS until EXIT_START_MS) delay(EXIT_START_MS - elapsed)
            }
        } else {
            frame.value = openingFrame(REVEAL_END_MS)
            delay(OPENING_DURATION_MS)
        }
        finish()
    }
    Column(
        Modifier.fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = frame.value.backdrop) }
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier.widthIn(max = 440.dp)
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .semantics(mergeDescendants = true) {}
                .graphicsLayer {
                    // Begin with the icon at the center of the system launch screen.
                    translationY = (size.height - 88.dp.toPx()) * .5f * (1f - frame.value.lift)
                    alpha = frame.value.artwork
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(painterResource(R.mipmap.ic_launcher), contentDescription = null, modifier = Modifier.size(88.dp))
            Column(
                Modifier.padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Glossa AI Qur'an", Modifier.graphicsLayer { alpha = frame.value.title },
                    color = Color.White, fontSize = 25.sp, lineHeight = 32.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = (-.35).sp, textAlign = TextAlign.Center)
                Column(
                    Modifier.graphicsLayer { alpha = frame.value.tagline },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("—", color = Color(0xFFE84D4D), fontSize = 24.sp, lineHeight = 32.sp)
                    Text("Discover, Understand,\nand Reflect on the Qur'an", color = Color(0xFFD1D1D4),
                        style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 17.sp, lineHeight = 25.sp,
                            textAlign = TextAlign.Center, textDirection = TextDirection.Ltr))
                }
                Text(
                    "Released on 1 Ramadan 1448 H",
                    modifier = Modifier.padding(top = 20.dp).graphicsLayer { alpha = frame.value.release },
                    color = Color(0xFFA6A6AC),
                    style = TextStyle(
                        fontSize = 12.sp, lineHeight = 18.sp, letterSpacing = .2.sp,
                        textAlign = TextAlign.Center, textDirection = TextDirection.Ltr
                    )
                )
            }
        }
    }
}
