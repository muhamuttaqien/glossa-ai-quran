package com.muttaqien.quranreader

import android.graphics.RectF

/** Enlarge a fixed page until its outermost ink reaches the reading margin. */
internal fun mushafPageZoom(
    visible: RectF?, imageWidth: Int, imageHeight: Int,
    viewportWidth: Int, viewportHeight: Int, margin: Float
): Float {
    if (visible == null || imageWidth <= 0 || imageHeight <= 0 ||
        viewportWidth <= 0 || viewportHeight <= 0
    ) return 1f

    val halfWidth = viewportWidth / 2f
    val halfHeight = viewportHeight / 2f
    val usableWidth = (halfWidth - margin).coerceAtLeast(1f)
    val usableHeight = (halfHeight - margin).coerceAtLeast(1f)
    val sourceCenterX = imageWidth / 2f
    val sourceCenterY = imageHeight / 2f
    val sourceScale = minOf(viewportWidth.toFloat() / imageWidth,
        viewportHeight.toFloat() / imageHeight)
    val safeScale = minOf(
        usableWidth / (sourceCenterX - visible.left),
        usableWidth / (visible.right - sourceCenterX),
        usableHeight / (sourceCenterY - visible.top),
        usableHeight / (visible.bottom - sourceCenterY)
    )
    return (safeScale / sourceScale).coerceAtMost(1.25f)
}
