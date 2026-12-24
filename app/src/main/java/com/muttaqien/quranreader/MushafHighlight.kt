package com.muttaqien.quranreader

import android.graphics.Bitmap
import android.graphics.RectF
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Tighten each selected ayah's line segment to its printed ink. The result is
 * still one rounded highlight area per segment, never a recoloring of glyphs.
 */
internal object MushafHighlight {
    fun tighten(bitmap: Bitmap, areas: List<RectF>): List<RectF> {
        if (areas.isEmpty()) return emptyList()
        val width = bitmap.width
        val height = bitmap.height
        // Reuse a line-sized buffer instead of copying the entire 2600 × 4206 page.
        var pixels = IntArray(0)

        return areas.mapNotNull { area ->
            val left = ceil(area.left + 1f).toInt().coerceIn(0, width)
            val right = floor(area.right - 1f).toInt().coerceIn(0, width)
            val top = floor(area.top).toInt().coerceIn(0, height)
            val bottom = ceil(area.bottom).toInt().coerceIn(0, height)
            if (left >= right || top >= bottom) return@mapNotNull null

            val stride = right - left
            val count = stride * (bottom - top)
            if (pixels.size < count) pixels = IntArray(count)
            bitmap.getPixels(pixels, 0, stride, left, top, stride, bottom - top)
            var minX = right
            var minY = bottom
            var maxX = left - 1
            var maxY = top - 1
            for (y in top until bottom) {
                for (x in left until right) {
                    // Only ink and red ornaments have nonzero alpha in these pages.
                    if (pixels[(y - top) * stride + x - left] ushr 24 < 128) continue
                    minX = min(minX, x)
                    minY = min(minY, y)
                    maxX = max(maxX, x)
                    maxY = max(maxY, y)
                }
            }
            if (maxX < minX || maxY < minY) return@mapNotNull null
            RectF(
                max(area.left, minX - 1f),
                max(area.top, minY - 1f),
                min(area.right, maxX + 2f),
                min(area.bottom, maxY + 2f)
            )
        }
    }
}
