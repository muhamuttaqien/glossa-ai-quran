package com.muttaqien.glossaquran

// Coordinates stay in original artwork pixels, including while a swipe preview is visible.
internal const val MushafWidth = 2600
internal const val MushafHeight = 4206
private const val ReadingHeight = 4720f

// The generator only splits at blank rows. Each band contains one or more
// intact printed lines, or a full frame with its centered title.
internal class MushafBand(
    val top: Int, val bottom: Int, val displayTop: Int, val titleHeight: Int?,
    val gapBefore: Float
) {
    val height get() = bottom - top
    val isFrame get() = titleHeight != null
}

internal class MushafPageLayout(
    val bodyCenter: Float, val bodyScale: Float, val bands: List<MushafBand>
) {
    companion object {
        // reading_layout.tsv: page, left, right, target width, then one field per band.
        fun parse(page: Int, row: String): MushafPageLayout {
            val fields = row.split('\t')
            require(fields[0].toInt() == page)
            val left = fields[1].toInt()
            val right = fields[2].toInt()
            val bodyScale = fields[3].toFloat() / (right - left)
            // Space above each band excluding the page margin and the printed
            // lines. The opening pair keeps its fixed, centered composition.
            var inkHeight = 0f
            val bands = fields.drop(4).map { field ->
                val parts = field.split(',').map(String::toInt)
                val space = if (page <= 2) 0f else parts[2] - 56f - inkHeight
                val band = MushafBand(parts[0], parts[1], parts[2], parts.getOrNull(3), space)
                inkHeight += band.height * (if (band.isFrame) 1f else bodyScale)
                band
            }
            return MushafPageLayout((left + right) / 2f, bodyScale, bands)
        }
    }
}

/** One transform for rendering, highlights and inverse touch coordinates. */
internal class MushafPageFit(width: Int, height: Int, val layout: MushafPageLayout) {
    // Logical page dimensions from tools/build_original_png_all_pages.py.
    val pageScale = minOf(width.toFloat() / MushafWidth, height.toFloat() / MushafHeight)
    val centerX = width / 2f

    // Fit shorter displays by reducing only the transparent gaps. Every page
    // uses the same outer dimensions, even when the line lengths differ.
    private val totalGap = layout.bands.last().gapBefore
    private val reduction = if (totalGap > 0f) maxOf(0f, ReadingHeight * pageScale - height) else 0f
    private val gapReduction = if (totalGap > 0f) reduction / totalGap else 0f
    private val pageTop = (height - ReadingHeight * pageScale + reduction) / 2f
    val scale = pageScale * layout.bodyScale
    val left = centerX - layout.bodyCenter * scale

    fun top(band: MushafBand) = pageTop + band.displayTop * pageScale - band.gapBefore * gapReduction
    fun screenX(x: Float) = left + x * scale
    fun sourceX(x: Float) = (x - left) / scale

    fun screenY(y: Float): Float {
        val band = layout.bands.first { y >= it.top && y <= it.bottom }
        return top(band) + (y - band.top) * scale
    }

    fun sourceY(y: Float): Float? {
        if (pageScale <= 0f) return null
        // Invert each printed band and the whitespace separately so that a
        // near miss can never jump across the gap into another printed line.
        var previous: MushafBand? = null
        var end = 0f
        for (band in layout.bands) {
            val start = top(band)
            if (y < start) {
                if (previous == null) return band.top + (y - start) / scale
                val fraction = (y - end) / (start - end)
                return previous.bottom + fraction * (band.top - previous.bottom)
            }
            end = start + band.height * (if (band.isFrame) pageScale else scale)
            if (y <= end) return if (band.isFrame) null else band.top + (y - start) / scale
            previous = band
        }
        return layout.bands.last().bottom + (y - end) / scale
    }
}
