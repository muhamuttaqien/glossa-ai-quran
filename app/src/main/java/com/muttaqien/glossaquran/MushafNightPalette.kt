package com.muttaqien.glossaquran

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix

/**
 * The transparent PNGs have two ink colors. Map black to white and keep
 * #EF4D4D unchanged without allocating a second bitmap for each page.
 */
internal val mushafNightFilter = ColorFilter.colorMatrix(
    ColorMatrix(floatArrayOf(
        -16f / 239f, 0f, 0f, 0f, 255f,
        -178f / 239f, 0f, 0f, 0f, 255f,
        -178f / 239f, 0f, 0f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f
    ))
)
