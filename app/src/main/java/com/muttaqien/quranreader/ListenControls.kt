package com.muttaqien.quranreader

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private fun Float.rateLabel() = toString().removeSuffix(".0") + "×"

@Composable
internal fun ListenControls(player: VersePlayer, onStop: () -> Unit) {
    val options = player.listenOptions ?: return
    val ui = LocalUi.current
    val ready = !player.loading && player.error == null
    // Reserve space for the longest rate so cycling never moves the controls.
    val speedWidth = with(LocalDensity.current) { maxOf(56.dp, 44.sp.toDp() + 6.dp) }
    val stopAndRepeat = @Composable {
        IconButton(onClick = onStop, modifier = Modifier.semantics { contentDescription = ui(R.string.stop) }) {
            Box(Modifier.size(16.dp).background(LocalContentColor.current, MaterialTheme.shapes.extraSmall))
        }
        val repeatLabel = when (val count = options.totalPlays) {
            null -> ui(R.string.until_stopped)
            1 -> ui(R.string.play_once)
            else -> ui(R.string.play_count, count)
        }
        IconButton(
            onClick = player::cycleListenRepeat,
            modifier = Modifier.width(56.dp).semantics {
                contentDescription = "${ui(R.string.listen_repeat)}, $repeatLabel"
            }
        ) {
            RepeatIcon(options.totalPlays)
        }
    }
    val transport = @Composable {
        SeekButton(false, ready, player::seekListen)
        val label = when {
            player.loading -> R.string.loading
            player.error != null -> R.string.retry
            player.playing -> R.string.pause
            else -> R.string.play
        }
        IconButton(onClick = player::toggle, enabled = !player.loading,
            modifier = Modifier.semantics { contentDescription = ui(label) }) {
            val colors = MaterialTheme.colorScheme
            Box(Modifier.size(40.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                when {
                    player.loading -> CircularProgressIndicator(Modifier.size(20.dp), colors.onPrimary, 2.dp)
                    player.playing -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) { Box(Modifier.size(4.dp, 16.dp).background(colors.onPrimary)) }
                    }
                    else -> Icon(Icons.Default.PlayArrow, null, tint = colors.onPrimary)
                }
            }
        }
        SeekButton(true, ready, player::seekListen)
    }
    val speed = @Composable {
        val rate = options.speed.rateLabel()
        IconButton(
            onClick = player::cycleListenSpeed,
            modifier = Modifier.width(speedWidth).semantics {
                contentDescription = "${ui(R.string.listen_speed)}, $rate"
            }
        ) {
            Text(rate, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
    ListenProgress(player)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        // Match the height of the action row, including the extra dp of the progress line.
        val row = Modifier.fillMaxWidth().heightIn(min = 63.dp)
        if (maxWidth >= 248.dp + speedWidth) {
            Row(row, Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                stopAndRepeat()
                transport()
                speed()
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                // Keep both seek buttons next to Play and put the trio within thumb reach.
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    stopAndRepeat()
                    speed()
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) { transport() }
            }
        }
    }
}

@Composable
private fun ListenProgress(player: VersePlayer) {
    val playing = player.playing
    LaunchedEffect(player, playing) {
        while (player.playing) {
            player.refreshListenProgress()
            delay(80)
        }
    }
    val progress = player.listenProgress
    val fill by animateFloatAsState(
        targetValue = progress,
        animationSpec = if (playing && progress > 0f) tween(80, easing = LinearEasing) else snap(),
        label = "Ayah playback"
    )
    val ink = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(2.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
            .progressSemantics(progress)
    ) {
        drawRect(ink, size = size.copy(width = size.width * fill))
    }
}

@Composable
private fun SeekButton(forward: Boolean, enabled: Boolean, seek: (Boolean) -> Unit) {
    val ui = LocalUi.current
    val seconds = ListenOptions.seekSeconds
    val label = ui(if (forward) R.string.listen_forward else R.string.listen_back, seconds)
    IconButton(onClick = { seek(forward) }, enabled = enabled,
        modifier = Modifier.semantics { contentDescription = label }) {
        val ink = LocalContentColor.current
        Canvas(Modifier.size(19.dp).scale(if (forward) -1f else 1f, 1f)) {
            val stroke = 1.9.dp.toPx()
            drawArc(ink, -90f, 300f, false, style = Stroke(stroke, cap = StrokeCap.Round))
            val tip = Offset(center.x, 0f)
            val head = 3.5.dp.toPx()
            drawLine(ink, tip, tip + Offset(head, -head), stroke, StrokeCap.Round)
            drawLine(ink, tip, tip + Offset(head, head), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun RepeatIcon(count: Int?) {
    val ink = LocalContentColor.current
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp, 18.dp)) {
            val stroke = 1.8.dp.toPx()
            val head = 3.dp.toPx()
            for (sign in listOf(-1, 1)) {
                val tip = Offset(if (sign == 1) size.width else 0f, if (sign == 1) 0f else size.height)
                drawLine(ink, Offset(size.width - tip.x, tip.y), tip, stroke, StrokeCap.Round)
                for (dy in listOf(-head, head)) {
                    drawLine(ink, tip, tip + Offset(-head * sign, dy), stroke, StrokeCap.Round)
                }
            }
        }
        Text(count?.toString() ?: "∞", fontSize = 11.dp.toSpFixed(), lineHeight = 13.dp.toSpFixed(),
            fontWeight = FontWeight.Bold, color = ink)
    }
}

// The repeat count scales with its fixed-size icon. Speed text uses normal font scaling.
@Composable
private fun Dp.toSpFixed() = with(LocalDensity.current) { toSp() }
