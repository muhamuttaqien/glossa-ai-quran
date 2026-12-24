package com.muttaqien.quranreader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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

private fun Float.rateLabel() = toString().removeSuffix(".0") + "×"

@Composable
internal fun ListenControls(player: VersePlayer, onStop: () -> Unit) {
    val options = player.listenOptions ?: return
    val ui = LocalUi.current
    val ready = !player.loading
    val speedWidth = with(LocalDensity.current) { maxOf(56.dp, 44.sp.toDp() + 6.dp) }
    val transport = @Composable {
        IconButton(onClick = onStop, modifier = Modifier.semantics { contentDescription = ui(R.string.stop) }) {
            Box(Modifier.size(16.dp).background(LocalContentColor.current, MaterialTheme.shapes.extraSmall))
        }
        SeekButton(false, ready, player::seekListen)
        val label = when {
            !ready -> R.string.loading
            player.playing -> R.string.pause
            else -> R.string.play
        }
        IconButton(onClick = player::toggle, enabled = ready,
            modifier = Modifier.semantics { contentDescription = ui(label) }) {
            val colors = MaterialTheme.colorScheme
            Box(Modifier.size(40.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                when {
                    !ready -> CircularProgressIndicator(Modifier.size(20.dp), colors.onPrimary, 2.dp)
                    player.playing -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) { Box(Modifier.size(4.dp, 16.dp).background(colors.onPrimary)) }
                    }
                    else -> Icon(Icons.Default.PlayArrow, null, tint = colors.onPrimary)
                }
            }
        }
        SeekButton(true, ready, player::seekListen)
    }
    val menus = @Composable {
        ListenMenu(player, ui(R.string.listen_repeat), ListenOptions.counts, options.totalPlays,
            label = { count ->
                when (count) {
                    null -> "∞  " + ui(R.string.until_stopped)
                    1 -> ui(R.string.play_once)
                    else -> ui(R.string.play_count, count)
                }
            }, select = player::setListenRepeat
        ) {
            RepeatIcon(options.totalPlays)
        }
        ListenMenu(player, ui(R.string.listen_speed), ListenOptions.speeds, options.speed,
            label = { it.rateLabel() }, select = player::setListenSpeed, width = speedWidth
        ) {
            Text(options.speed.rateLabel(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        val row = Modifier.fillMaxWidth().heightIn(min = 64.dp)
        if (maxWidth >= 248.dp + speedWidth) {
            Row(row, Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                transport()
                menus()
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) { transport() }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) { menus() }
            }
        }
    }
}

@Composable
private fun <T> ListenMenu(
    player: VersePlayer, title: String, choices: List<T>, selected: T,
    label: (T) -> String, select: (T) -> Unit, width: Dp = 56.dp, icon: @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var resume by remember { mutableStateOf(false) }
    fun dismiss() {
        expanded = false
        if (resume && player.listenOptions != null && !player.playing) player.toggle()
        resume = false
    }
    Box {
        IconButton(
            onClick = {
                // Keep short ayahs from finishing while the listener chooses an option.
                resume = player.playing
                if (resume) player.toggle()
                expanded = true
            },
            enabled = !player.loading,
            modifier = Modifier.width(width).semantics {
                contentDescription = "$title, ${label(selected)}"
            },
            content = icon
        )
        DropdownMenu(expanded = expanded, onDismissRequest = ::dismiss) {
            choices.forEach { value ->
                DropdownMenuItem(
                    text = { Text(label(value)) },
                    trailingIcon = { if (value == selected) Icon(Icons.Default.Check, null) },
                    onClick = {
                        select(value)
                        dismiss()
                    }
                )
            }
        }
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
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(21.dp).scale(if (forward) -1f else 1f, 1f)) {
                val stroke = 1.8.dp.toPx()
                drawArc(ink, -90f, 300f, false, style = Stroke(stroke, cap = StrokeCap.Round))
                val tip = Offset(center.x, 0f)
                for (dy in listOf(-3f, 3f)) {
                    drawLine(ink, tip, tip + Offset(3.5.dp.toPx(), dy.dp.toPx()), stroke, StrokeCap.Round)
                }
            }
            Text(seconds.toString(), fontSize = 11.dp.toSpFixed(), lineHeight = 13.dp.toSpFixed(),
                fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RepeatIcon(count: Int?) {
    val ink = if (count == 1) LocalContentColor.current else MaterialTheme.colorScheme.primary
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

// Numerals inside the fixed-size icons scale with the glyph. Menu text uses normal font scaling.
@Composable
private fun Dp.toSpFixed() = with(LocalDensity.current) { toSp() }
