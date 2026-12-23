package com.muttaqien.quranreader

import android.content.Context
import android.graphics.RectF
import org.json.JSONObject
import kotlin.math.abs

/**
 * Hit boxes for the bundled Madinah Mushaf images. Opening-page coordinates
 * use the original mapping adapted from GitCreativeCode/quran-ayah-coords
 * (CC BY-SA 4.0); regular-page boxes come from the PNG generator's glyph
 * positions. A long press near a verse boundary leaves the page unchanged.
 */
class MushafHitMap(private val context: Context) {
    private val visiblePageBounds: JSONObject by lazy {
        context.assets.open("mushaf/visible_bounds.json").bufferedReader().use {
            JSONObject(it.readText())
        }
    }
    private val originalPngPages: JSONObject by lazy {
        context.assets.open("mushaf/original_png_ayah_bounds.json").bufferedReader().use {
            JSONObject(it.readText())
        }
    }
    private val pages: JSONObject by lazy {
        context.assets.open("mushaf/ayah_bounds.json").bufferedReader().use {
            JSONObject(it.readText())
        }
    }
    private val versePages: Map<VerseReference, Int> by lazy {
        buildMap {
            for (page in 1..604) {
                val bounds = pages.optJSONArray(page.toString()) ?: continue
                for (index in 0 until bounds.length()) {
                    val box = bounds.getJSONArray(index)
                    val reference = VerseReference(box.getInt(1), box.getInt(2))
                    if (reference !in this) put(reference, page)
                }
            }
        }
    }

    fun pageFor(reference: VerseReference): Int? = versePages[reference]

    fun visibleBounds(page: Int): RectF? {
        val box = visiblePageBounds.optJSONArray(page.toString()) ?: return null
        return RectF(box.getInt(0).toFloat(), box.getInt(1).toFloat(),
            box.getInt(2).toFloat(), box.getInt(3).toFloat())
    }

    /** Ayahs in their printed order, including pages shared by multiple surahs. */
    fun versesOn(page: Int): List<VerseReference> {
        val bounds = pages.optJSONArray(page.toString()) ?: return emptyList()
        return buildList {
            for (index in 0 until bounds.length()) {
                val box = bounds.getJSONArray(index)
                val reference = VerseReference(box.getInt(1), box.getInt(2))
                if (reference != lastOrNull()) add(reference)
            }
        }
    }

    fun firstVerseOn(page: Int): VerseReference? {
        val bounds = pages.optJSONArray(page.toString()) ?: return null
        if (bounds.length() == 0) return null
        val first = bounds.getJSONArray(0)
        return VerseReference(first.getInt(1), first.getInt(2))
    }

    fun verseAt(page: Int, x: Float, y: Float, width: Int, height: Int): VerseReference? {
        if (page !in 1..604 || width <= 0 || height <= 0 ||
            x !in 0f..width.toFloat() || y !in 0f..height.toFloat()
        ) return null
        if (page > 2) {
            if (width != 884 || height != 1430) return null
            return originalPngVerseAt(page, x, y)
        }
        if (page <= 2 && width == 884 && height == 1290) {
            return verseAt(page, openingInverseX(x) / 2f, openingInverseY(y) / 2f, 442, 645)
        }
        // The opening pages have ornamental frames and a different text canvas.
        if (page <= 2 && (width != 442 || height != 645)) return null

        val sourceX = 54f + x * 940f / width
        val sourceY = if (page <= 2) {
            125f + (y * 645f / height - 200f) * 589f / 245f
        } else {
            24f + y * 1590f / height
        }
        val verticalInset = if (page <= 2) 3f * 589f * 645f / (245f * height)
            else 3f * 1590f / height
        val bounds = pages.optJSONArray(page.toString()) ?: return null
        var match: VerseReference? = null
        var matchLine = -1

        for (index in 0 until bounds.length()) {
            val box = bounds.getJSONArray(index)
            if (sourceX < box.getInt(3) || sourceX > box.getInt(4) ||
                sourceY < box.getInt(5) + verticalInset ||
                sourceY > box.getInt(6) - verticalInset
            ) continue
            val reference = VerseReference(box.getInt(1), box.getInt(2))
            if (match != null && match != reference) return null
            match = reference
            matchLine = box.getInt(0)
        }
        val reference = match ?: return null

        // Source and bundled images differ slightly at mid-line verse endings.
        // Treat presses close to another verse's box as ambiguous instead of
        // opening the wrong ayah.
        val boundaryMargin = 40f * 940f / width
        for (index in 0 until bounds.length()) {
            val box = bounds.getJSONArray(index)
            if (box.getInt(0) != matchLine ||
                (box.getInt(1) == reference.surah && box.getInt(2) == reference.ayah)
            ) continue
            if (abs(sourceX - box.getInt(3)) < boundaryMargin ||
                abs(sourceX - box.getInt(4)) < boundaryMargin
            ) return null
        }
        return reference
    }

    /** Image-pixel rectangles for a selected ayah; no artwork is modified. */
    fun areasFor(page: Int, reference: VerseReference, width: Int, height: Int): List<RectF> {
        if (page !in 1..604 || width <= 0 || height <= 0 ||
            (page <= 2 && !openingPageSize(width, height))
        ) return emptyList()
        if (page > 2) {
            if (width != 884 || height != 1430) return emptyList()
            val bounds = originalPngPages.optJSONArray(page.toString()) ?: return emptyList()
            return buildList {
                for (index in 0 until bounds.length()) {
                    val box = bounds.getJSONArray(index)
                    if (box.getInt(1) == reference.surah && box.getInt(2) == reference.ayah) {
                        add(RectF(box.getInt(3).toFloat(), box.getInt(5).toFloat(),
                            box.getInt(4).toFloat(), box.getInt(6).toFloat()))
                    }
                }
            }
        }
        val bounds = pages.optJSONArray(page.toString()) ?: return emptyList()
        val areas = mutableListOf<RectF>()
        for (index in 0 until bounds.length()) {
            val box = bounds.getJSONArray(index)
            if (box.getInt(1) != reference.surah || box.getInt(2) != reference.ayah) continue
            val left = ((box.getInt(3) - 54f) * width / 940f).coerceIn(0f, width.toFloat())
            val right = ((box.getInt(4) - 54f) * width / 940f).coerceIn(0f, width.toFloat())
            val top = imageY(page, box.getInt(5).toFloat(), height).coerceIn(0f, height.toFloat())
            val bottom = imageY(page, box.getInt(6).toFloat(), height).coerceIn(0f, height.toFloat())
            val area = if (page <= 2 && width == 884 && height == 1290) {
                RectF(
                    openingX(left).coerceIn(0f, width.toFloat()),
                    openingY(top).coerceIn(0f, height.toFloat()),
                    openingX(right).coerceIn(0f, width.toFloat()),
                    openingY(bottom).coerceIn(0f, height.toFloat())
                )
            } else RectF(left, top, right, bottom)
            if (area.right > area.left && area.bottom > area.top) {
                areas.add(area)
            }
        }
        return areas
    }

    private fun imageY(page: Int, sourceY: Float, height: Int): Float =
        if (page <= 2) (200f + (sourceY - 125f) * 245f / 589f) * height / 645f
        else (sourceY - 24f) * height / 1590f

    private fun originalPngVerseAt(page: Int, x: Float, y: Float): VerseReference? {
        val bounds = originalPngPages.optJSONArray(page.toString()) ?: return null
        var match: VerseReference? = null
        var line = -1
        for (index in 0 until bounds.length()) {
            val box = bounds.getJSONArray(index)
            if (x < box.getInt(3) || x > box.getInt(4) ||
                y < box.getInt(5) + 3 || y > box.getInt(6) - 3
            ) continue
            val reference = VerseReference(box.getInt(1), box.getInt(2))
            if (match != null && match != reference) return null
            match = reference
            line = box.getInt(0)
        }
        val reference = match ?: return null
        for (index in 0 until bounds.length()) {
            val box = bounds.getJSONArray(index)
            if (box.getInt(0) != line ||
                (box.getInt(1) == reference.surah && box.getInt(2) == reference.ayah)
            ) continue
            if (abs(x - box.getInt(3)) < 10f || abs(x - box.getInt(4)) < 10f) return null
        }
        return reference
    }

    private fun openingPageSize(width: Int, height: Int): Boolean =
        (width == 442 && height == 645) || (width == 884 && height == 1290)

    // Match the verse-block transform in build_original_png_opening_pilot.py.
    private fun openingX(x: Float) = 442f + (x - 442f) * 1.6f
    private fun openingY(y: Float) = 423f + (y - 423f) * 1.6f
    private fun openingInverseX(x: Float) = 442f + (x - 442f) / 1.6f
    private fun openingInverseY(y: Float) = 423f + (y - 423f) / 1.6f
}
