package com.muttaqien.glossaquran

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private fun Float.rateLabel() = toString().removeSuffix(".0") + "×"

@Composable
internal fun ListenControlsSlot(player: VersePlayer, visible: Boolean, onStop: () -> Unit) {
    // Reserve the exact transport height, including the progress track, even before listening.
    val rateStyle = MaterialTheme.typography.labelLarge.copy(
        fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold
    )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val slot = (maxWidth - 8.dp) / 6
        val singleRow = slot >= 48.dp && labelsFit(ListenOptions.speeds.map { it.rateLabel() }, rateStyle, slot - 6.dp)
        if (visible) {
            Column { ListenControls(player, singleRow, rateStyle, onStop) }
        } else {
            Spacer(Modifier.height(if (singleRow) 65.dp else 106.dp))
        }
    }
}

@Composable
private fun ListenControls(player: VersePlayer, singleRow: Boolean, rateStyle: TextStyle, onStop: () -> Unit) {
    val options = player.listenOptions ?: return
    val ui = LocalUi.current
    val ready = !player.loading && player.error == null
    val transport: @Composable RowScope.() -> Unit = {
        IconButton(onClick = onStop, modifier = Modifier.weight(1f).semantics { contentDescription = ui(R.string.stop) }) {
            Box(Modifier.size(15.dp).background(LocalContentColor.current, MaterialTheme.shapes.extraSmall))
        }
        SeekButton(false, ready, player::seekListen)
        val label = when {
            player.loading -> R.string.loading
            player.error != null -> R.string.retry
            player.playing -> R.string.pause
            else -> R.string.play
        }
        IconButton(onClick = player::toggle, enabled = !player.loading,
            modifier = Modifier.weight(1f).semantics { contentDescription = ui(label) }) {
            val colors = MaterialTheme.colorScheme
            Box(Modifier.size(38.dp).background(colors.actionFill, CircleShape), contentAlignment = Alignment.Center) {
                when {
                    player.loading -> CircularProgressIndicator(Modifier.size(19.dp), colors.onPrimary, 2.dp)
                    player.playing -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) { Box(Modifier.size(3.5.dp, 15.dp).background(colors.onPrimary)) }
                    }
                    else -> Icon(Icons.Default.PlayArrow, null, Modifier.size(22.dp), tint = colors.onPrimary)
                }
            }
        }
        SeekButton(true, ready, player::seekListen)
    }
    val settings: @Composable RowScope.() -> Unit = {
        val repeatLabel = when (val count = options.totalPlays) {
            null -> ui(R.string.until_stopped)
            1 -> ui(R.string.play_once)
            else -> ui(R.string.play_count, count)
        }
        RepeatButton(player, options.totalPlays, "${ui(R.string.listen_repeat)}, $repeatLabel")
        val rate = options.speed.rateLabel()
        IconButton(
            onClick = player::cycleListenSpeed,
            modifier = Modifier.weight(1f).semantics {
                contentDescription = "${ui(R.string.listen_speed)}, $rate"
            }
        ) {
            Text(rate, style = rateStyle, maxLines = 1)
        }
    }
    ListenProgress(player)
    Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        val row = Modifier.fillMaxWidth().heightIn(min = 63.dp)
        if (singleRow) {
            Row(row, verticalAlignment = Alignment.CenterVertically) {
                transport()
                settings()
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, content = transport)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, content = settings)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.RepeatButton(player: VersePlayer, count: Int?, description: String) {
    val context = LocalContext.current
    OneSecondHold {
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = LocalUi.current(R.string.repeat_forever),
                    onLongClick = {
                        if (player.listenOptions != null) {
                            player.repeatListenForever()
                            showHoldNotice(context)
                        }
                    },
                    onClick = player::cycleListenRepeat
                )
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) { RepeatIcon(count) }
    }
}

@Composable
internal fun OneSecondHold(content: @Composable () -> Unit) {
    val system = LocalViewConfiguration.current
    val timing = remember(system) {
        object : ViewConfiguration by system {
            override val longPressTimeoutMillis = 1000L
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides timing, content = content)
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
private fun RowScope.SeekButton(forward: Boolean, enabled: Boolean, seek: (Boolean) -> Unit) {
    val ui = LocalUi.current
    val seconds = ListenOptions.seekSeconds
    val label = ui(if (forward) R.string.listen_forward else R.string.listen_back, seconds)
    // Keep the sheet's foreground color while seeking is unavailable during preparation.
    val ink = LocalContentColor.current
    IconButton(
        onClick = { seek(forward) },
        enabled = enabled,
        modifier = Modifier.weight(1f).semantics { contentDescription = label },
        colors = IconButtonDefaults.iconButtonColors(contentColor = ink, disabledContentColor = ink)
    ) {
        Canvas(Modifier.size(18.dp).scale(if (forward) -1f else 1f, 1f)) {
            val stroke = 1.75.dp.toPx()
            drawArc(ink, -90f, 300f, false, style = Stroke(stroke, cap = StrokeCap.Round))
            val tip = Offset(center.x, 0f)
            val head = 3.25.dp.toPx()
            drawLine(ink, tip, tip + Offset(head, -head), stroke, StrokeCap.Round)
            drawLine(ink, tip, tip + Offset(head, head), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun RepeatIcon(count: Int?) {
    val ink = if (count == null) MaterialTheme.colorScheme.primary else LocalContentColor.current
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(21.dp, 16.dp)) {
            val radius = 5.dp.toPx()
            val head = 2.75.dp.toPx()
            val tip = size.width - 1.dp.toPx()
            val arrow = Path().apply {
                moveTo(0f, size.height * 0.58f)
                lineTo(0f, radius)
                quadraticTo(0f, 0f, radius, 0f)
                lineTo(tip, 0f)
                moveTo(tip - head, -head)
                lineTo(tip, 0f)
                lineTo(tip - head, head)
            }
            val stroke = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawPath(arrow, ink, style = stroke)
            rotate(180f) { drawPath(arrow, ink, style = stroke) }
        }
        if (count != null) {
            Text(
                count.toString(),
                fontSize = 10.dp.toSpFixed(),
                lineHeight = 12.dp.toSpFixed(),
                fontWeight = FontWeight.SemiBold,
                color = ink
            )
        }
    }
}

// The repeat count scales with its fixed-size icon. Speed text uses normal font scaling.
@Composable
private fun Dp.toSpFixed() = with(LocalDensity.current) { toSp() }
