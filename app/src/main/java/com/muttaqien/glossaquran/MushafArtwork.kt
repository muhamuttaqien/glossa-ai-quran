package com.muttaqien.glossaquran

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun pageHighlightRefs(
    verses: List<VerseReference>, bookmarks: Set<String>, selected: VerseReference?
): Set<VerseReference> = verses.filterTo(linkedSetOf()) {
    it == selected || "${it.surah}:${it.ayah}" in bookmarks
}

@Composable
internal fun rememberPageHighlights(
    hitMap: MushafHitMap, page: Int, bookmarks: Set<String>,
    selected: VerseReference? = null, fullPage: Bitmap? = null
): Map<VerseReference, List<RectF>> {
    if (bookmarks.isEmpty() && selected == null) return emptyMap()
    val verses = remember(page, hitMap) { hitMap.versesOn(page) }
    val refs = remember(verses, bookmarks, selected) { pageHighlightRefs(verses, bookmarks, selected) }
    // Show the original bounds immediately, then refine only newly visible verses.
    // Keeping a single entry per ayah avoids double tinting a selected bookmark.
    return refs.associateWith { ref ->
        key(page, ref) {
            val bounds = remember { hitMap.areasFor(page, ref, MushafWidth, MushafHeight) }
            var areas by remember { mutableStateOf(bounds) }
            LaunchedEffect(fullPage) {
                if (fullPage != null && bounds.isNotEmpty()) {
                    areas = withContext(Dispatchers.Default) { MushafHighlight.tighten(fullPage, bounds) }
                }
            }
            areas
        }
    }
}

/** Draw the original bitmap straight to the display, without a resized intermediate bitmap. */
@Composable
internal fun MushafArtwork(
    image: ImageBitmap,
    layout: MushafPageLayout,
    night: Boolean,
    modifier: Modifier,
    highlights: Map<VerseReference, List<RectF>>,
    selected: VerseReference? = null
) {
    val filter = if (night) mushafNightFilter else null
    Canvas(modifier) {
        val fit = MushafPageFit(size.width.toInt(), size.height.toInt(), layout)
        // Tint the paper underneath the ink so the selected marker stays Glossa red.
        val ink = if (night) Color.White else Color.Black
        val activeTint = ink.copy(alpha = if (night) 0.24f else 0.10f)
        val savedTint = ink.copy(alpha = if (night) 0.14f else 0.06f)
        for ((ref, areas) in highlights) {
            for (area in areas) {
                drawRoundRect(
                    color = if (ref == selected) activeTint else savedTint,
                    topLeft = Offset(fit.screenX(area.left), fit.screenY(area.top)),
                    size = Size(area.width() * fit.scale, area.height() * fit.scale),
                    cornerRadius = CornerRadius(3.dp.toPx())
                )
            }
        }
        for (band in layout.bands) {
            val zoom = if (band.isFrame) fit.pageScale else fit.scale
            val x = if (band.isFrame) fit.centerX - MushafWidth / 2f * zoom else fit.left
            withTransform({
                translate(x, fit.top(band))
                scale(zoom, zoom, Offset.Zero)
            }) {
                if (band.isFrame) drawFrame(image, band, filter)
                else drawBand(image, band, filter)
            }
        }
    }
}

private fun DrawScope.drawBand(image: ImageBitmap, band: MushafBand, filter: ColorFilter?) {
    // The sampled image may have an odd seam in full-resolution coordinates.
    // Round outwards, then clip to the source band so accents stay on their line.
    val sample = MushafWidth / image.width
    val first = (band.top - 1) / sample
    val last = (band.bottom + sample) / sample
    clipRect(0f, 0f, MushafWidth.toFloat(), band.height.toFloat()) {
        drawImage(
            image, srcOffset = IntOffset(0, first), srcSize = IntSize(image.width, last - first),
            dstOffset = IntOffset(0, first * sample - band.top),
            dstSize = IntSize(MushafWidth, (last - first) * sample),
            colorFilter = filter, filterQuality = FilterQuality.High
        )
    }
}

private fun DrawScope.drawFrame(image: ImageBitmap, band: MushafBand, filter: ColorFilter?) {
    // Scale the original title exactly once. The generator checks this window
    // is free of floral artwork, even for the longest title.
    val inset = 12f
    val left = 800f
    val right = MushafWidth - left
    val bottom = band.height - inset
    clipRect(left, inset, right, bottom, ClipOp.Difference) {
        drawBand(image, band, filter)
    }
    val titleZoom = 200f / checkNotNull(band.titleHeight)
    scale(titleZoom, titleZoom, Offset(MushafWidth / 2f, band.height / 2f)) {
        clipRect(left, inset, right, bottom) {
            drawBand(image, band, filter)
        }
    }
}
