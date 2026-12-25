package com.muttaqien.glossaquran

import android.content.Context
import android.graphics.RectF
import org.json.JSONObject
import kotlin.math.abs

/** Selection, navigation and highlighting share the generator’s image-pixel coordinates. */
class MushafHitMap(private val context: Context) {
    private val layouts by lazy {
        context.assets.open("mushaf/reading_layout.tsv").bufferedReader().useLines { rows ->
            rows.mapIndexed { index, row -> lazy { MushafPageLayout.parse(index + 1, row) } }.toList()
        }
    }

    internal fun layoutFor(page: Int): MushafPageLayout = layouts[page - 1].value

    private val pages: JSONObject by lazy {
        context.assets.open("mushaf/original_png_ayah_bounds.json").bufferedReader().use {
            JSONObject(it.readText())
        }
    }
    // Whole-line rectangles can overlap even when individual words do not.
    private val edgeWords by lazy {
        context.assets.open("mushaf/touch_edges.json").bufferedReader().use { JSONObject(it.readText()) }
    }

    private fun resolveOverlap(page: Int, x: Float, y: Float, candidates: List<VerseReference>): VerseReference? {
        val words = edgeWords.optJSONArray(page.toString()) ?: return null
        var nearest: VerseReference? = null
        var best = Float.POSITIVE_INFINITY
        for (i in 0 until words.length()) {
            val word = words.getJSONArray(i)
            val ref = VerseReference(word.getInt(1), word.getInt(2))
            if (ref !in candidates) continue
            val area = imageArea(word)
            val dx = maxOf(area.left - x, 0f, x - area.right)
            val dy = maxOf(area.top - y, 0f, y - area.bottom)
            val distance = dx * dx + dy * dy
            if (distance < best) {
                best = distance
                nearest = ref
            }
        }
        return nearest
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
        if (width != MushafWidth || height != MushafHeight ||
            x !in 0f..width.toFloat() || y !in 0f..height.toFloat()
        ) return null
        val bounds = pages.optJSONArray(page.toString()) ?: return null
        val areas = buildList {
            for (index in 0 until bounds.length()) {
                val box = bounds.getJSONArray(index)
                add(VerseReference(box.getInt(1), box.getInt(2)) to imageArea(box))
            }
        }
        // An exact press on a printed segment should always select it. The old
        // fixed boundary exclusion rejected most of the short 2:1 segment.
        val exact = areas.filter { (_, area) -> area.contains(x, y) }.map { it.first }.distinct()
        if (exact.size > 1) return resolveOverlap(page, x, y, exact)
        if (exact.size == 1) return exact.first()

        // Allow a small miss beside a printed segment, but choose the nearest
        // ayah only when another one is clearly farther away.
        val horizontalSlop = 42f
        val verticalSlop = 30f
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
        if (width != MushafWidth || height != MushafHeight) return emptyList()
        val bounds = pages.optJSONArray(page.toString()) ?: return emptyList()
        return buildList {
            for (index in 0 until bounds.length()) {
                val box = bounds.getJSONArray(index)
                if (box.getInt(1) == reference.surah && box.getInt(2) == reference.ayah) {
                    val area = imageArea(box)
                    if (area.right > area.left && area.bottom > area.top) add(area)
                }
            }
        }
    }

    private fun imageArea(box: org.json.JSONArray) = RectF(
        box.getInt(3).toFloat(), box.getInt(5).toFloat(),
        box.getInt(4).toFloat(), box.getInt(6).toFloat()
    )
}
