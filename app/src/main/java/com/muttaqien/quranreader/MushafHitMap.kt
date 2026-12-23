package com.muttaqien.quranreader

import android.content.Context
import android.graphics.RectF
import org.json.JSONObject
import kotlin.math.abs

/**
 * Hit boxes for the bundled Madinah Mushaf images. Opening-page coordinates
 * use the original mapping adapted from GitCreativeCode/quran-ayah-coords
 * (CC BY-SA 4.0); regular-page boxes come from the PNG generator's glyph
 * positions. A press in a genuine overlap between two ayahs is left unchanged.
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
            x !in 0f..width.toFloat() || y !in 0f..height.toFloat() ||
            (page <= 2 && !openingPageSize(width, height)) ||
            (page > 2 && (width != 884 || height != 1430))
        ) return null
        val bounds = (if (page <= 2) pages else originalPngPages)
            .optJSONArray(page.toString()) ?: return null
        val areas = buildList {
            for (index in 0 until bounds.length()) {
                val box = bounds.getJSONArray(index)
                add(VerseReference(box.getInt(1), box.getInt(2)) to imageArea(page, box, width, height))
            }
        }
        // An exact press on a printed segment should always select it. The old
        // fixed boundary exclusion rejected most of the short 2:1 segment.
        val exact = areas.filter { (_, area) -> area.contains(x, y) }.map { it.first }.distinct()
        if (exact.size > 1) return null
        if (exact.size == 1) return exact.first()

        // Allow a small miss beside a printed segment, but choose the nearest
        // ayah only when another one is clearly farther away.
        val horizontalSlop = if (width == 442) 7f else 14f
        val verticalSlop = if (width == 442) 5f else 10f
        val distances = mutableMapOf<VerseReference, Float>()
        for ((reference, area) in areas) {
            val dx = maxOf(area.left - x, 0f, x - area.right)
            val dy = maxOf(area.top - y, 0f, y - area.bottom)
            if (dx > horizontalSlop || dy > verticalSlop) continue
            val distance = (dx / horizontalSlop) * (dx / horizontalSlop) +
                (dy / verticalSlop) * (dy / verticalSlop)
            if (distance <= 1f) {
                distances[reference] = minOf(distances[reference] ?: Float.POSITIVE_INFINITY, distance)
            }
        }
        val nearest = distances.entries.sortedBy { it.value }
        if (nearest.size > 1 && abs(nearest[1].value - nearest[0].value) < 0.1f) return null
        return nearest.firstOrNull()?.key
    }

    /** Image-pixel rectangles for a selected ayah; no artwork is modified. */
    fun areasFor(page: Int, reference: VerseReference, width: Int, height: Int): List<RectF> {
        if (page !in 1..604 || width <= 0 || height <= 0 ||
            (page <= 2 && !openingPageSize(width, height))
        ) return emptyList()
        if (page > 2 && (width != 884 || height != 1430)) return emptyList()
        val bounds = (if (page <= 2) pages else originalPngPages)
            .optJSONArray(page.toString()) ?: return emptyList()
        return buildList {
            for (index in 0 until bounds.length()) {
                val box = bounds.getJSONArray(index)
                if (box.getInt(1) == reference.surah && box.getInt(2) == reference.ayah) {
                    val area = imageArea(page, box, width, height)
                    if (area.right > area.left && area.bottom > area.top) add(area)
                }
            }
        }
    }

    private fun imageArea(page: Int, box: org.json.JSONArray, width: Int, height: Int): RectF {
        if (page > 2) return RectF(box.getInt(3).toFloat(), box.getInt(5).toFloat(),
            box.getInt(4).toFloat(), box.getInt(6).toFloat())
        val left = ((box.getInt(3) - 54f) * width / 940f).coerceIn(0f, width.toFloat())
        val right = ((box.getInt(4) - 54f) * width / 940f).coerceIn(0f, width.toFloat())
        val top = ((200f + (box.getInt(5) - 125f) * 245f / 589f) * height / 645f)
            .coerceIn(0f, height.toFloat())
        val bottom = ((200f + (box.getInt(6) - 125f) * 245f / 589f) * height / 645f)
            .coerceIn(0f, height.toFloat())
        if (width == 442) return RectF(left, top, right, bottom)
        return RectF(
            openingX(left).coerceIn(0f, width.toFloat()),
            openingY(top).coerceIn(0f, height.toFloat()),
            openingX(right).coerceIn(0f, width.toFloat()),
            openingY(bottom).coerceIn(0f, height.toFloat())
        )
    }

    private fun openingPageSize(width: Int, height: Int): Boolean =
        (width == 442 && height == 645) || (width == 884 && height == 1290)

    // Match the verse-block transform in build_original_png_opening_pilot.py.
    private fun openingX(x: Float) = 442f + (x - 442f) * 1.6f
    private fun openingY(y: Float) = 423f + (y - 423f) * 1.6f
}
