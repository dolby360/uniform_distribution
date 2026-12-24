package com.uniformdist.app.ui.screens.crop

import androidx.compose.ui.geometry.Rect
import kotlin.math.min

/** Where a ContentScale.Fit image actually lands inside its (letterboxed) box. */
internal fun fittedImageRect(
    boxWidth: Float, boxHeight: Float,
    imageWidth: Int, imageHeight: Int
): Rect {
    val scale = min(boxWidth / imageWidth, boxHeight / imageHeight)
    val width = imageWidth * scale
    val height = imageHeight * scale
    val left = (boxWidth - width) / 2
    val top = (boxHeight - height) / 2
    return Rect(left, top, left + width, top + height)
}

/** Crop area in image pixels, always inside the image and at least 1x1. */
internal data class PixelCrop(val x: Int, val y: Int, val width: Int, val height: Int)

/** Map a crop rect drawn on screen to pixels of the image shown in [imageRect]. */
internal fun toPixelCrop(
    crop: Rect, imageRect: Rect,
    imageWidth: Int, imageHeight: Int
): PixelCrop {
    val scale = imageWidth / imageRect.width
    val left = ((crop.left - imageRect.left) * scale).toInt().coerceIn(0, imageWidth - 1)
    val top = ((crop.top - imageRect.top) * scale).toInt().coerceIn(0, imageHeight - 1)
    val right = ((crop.right - imageRect.left) * scale).toInt().coerceIn(left + 1, imageWidth)
    val bottom = ((crop.bottom - imageRect.top) * scale).toInt().coerceIn(top + 1, imageHeight)
    return PixelCrop(left, top, right - left, bottom - top)
}
