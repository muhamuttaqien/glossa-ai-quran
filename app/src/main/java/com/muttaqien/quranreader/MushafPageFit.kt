package com.muttaqien.quranreader

import kotlin.math.roundToInt

/** Mirror Image's ContentScale.Fit and Alignment.Center for presses and highlights. */
internal class MushafPageFit(width: Int, height: Int, imageWidth: Int, imageHeight: Int) {
    val scale = minOf(width.toFloat() / imageWidth, height.toFloat() / imageHeight)
    val left = ((width - (imageWidth * scale).roundToInt()) / 2f).roundToInt()
    val top = ((height - (imageHeight * scale).roundToInt()) / 2f).roundToInt()
}
