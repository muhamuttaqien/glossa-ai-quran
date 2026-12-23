package com.muttaqien.quranreader

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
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

/** Draw the original bitmap straight to the display, without a resized intermediate bitmap. */
@Composable
internal fun MushafArtwork(
    image: ImageBitmap,
    layout: MushafPageLayout,
    night: Boolean,
    modifier: Modifier,
    highlights: List<RectF> = emptyList()
) {
    val filter = if (night) mushafNightFilter else null
    Canvas(modifier) {
        val fit = MushafPageFit(size.width.toInt(), size.height.toInt(), layout)
        // Tint the paper underneath the ink so the selected marker stays Glossa red.
        highlights.forEach { area ->
            drawRoundRect(
                color = if (night) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.10f),
                topLeft = Offset(fit.screenX(area.left), fit.screenY(area.top)),
                size = Size(area.width() * fit.scale, area.height() * fit.scale),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
        }
        for (band in layout.bands) {
            val zoom = if (band.isFrame) fit.pageScale else fit.scale
            val x = if (band.isFrame) fit.centerX - image.width / 2f * zoom else fit.left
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
    // The build leaves one transparent pixel on each side of every horizontal seam.
    val pixels = IntSize(image.width, band.height + 2)
    drawImage(
        image, srcOffset = IntOffset(0, band.top - 1), srcSize = pixels,
        dstOffset = IntOffset(0, -1), dstSize = pixels,
        colorFilter = filter, filterQuality = FilterQuality.High
    )
}

private fun DrawScope.drawFrame(image: ImageBitmap, band: MushafBand, filter: ColorFilter?) {
    // The generator verifies that this window contains the complete title and no red ornament.
    val inset = 6
    val left = 400
    val right = image.width - left
    val bottom = band.height - inset
    clipRect(left.toFloat(), inset.toFloat(), right.toFloat(), bottom.toFloat(), ClipOp.Difference) {
        drawBand(image, band, filter)
    }
    val region = IntSize(right - left, bottom - inset)
    val titleZoom = 100f / checkNotNull(band.titleHeight)
    scale(titleZoom, titleZoom, Offset(image.width / 2f, band.height / 2f)) {
        drawImage(
            image, srcOffset = IntOffset(left, band.top + inset), srcSize = region,
            dstOffset = IntOffset(left, inset), dstSize = region,
            colorFilter = filter, filterQuality = FilterQuality.High
        )
    }
}
