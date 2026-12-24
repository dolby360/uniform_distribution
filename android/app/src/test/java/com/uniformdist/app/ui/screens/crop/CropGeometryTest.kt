package com.uniformdist.app.ui.screens.crop

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class CropGeometryTest {

    @Test
    fun `fitted rect centers a photo narrower than the box`() {
        assertEquals(Rect(250f, 0f, 750f, 1000f), fittedImageRect(1000f, 1000f, 2000, 4000))
    }

    @Test
    fun `fitted rect centers a photo wider than the box`() {
        assertEquals(Rect(0f, 250f, 1000f, 750f), fittedImageRect(1000f, 1000f, 4000, 2000))
    }

    @Test
    fun `cropping the whole photo ignores the letterbox bars`() {
        val image = fittedImageRect(1000f, 1000f, 2000, 4000)
        assertEquals(PixelCrop(0, 0, 2000, 4000), toPixelCrop(image, image, 2000, 4000))
    }

    @Test
    fun `crop maps screen position to photo pixels`() {
        val image = fittedImageRect(1000f, 1000f, 2000, 4000)
        // Screen scale is 1/4, photo starts at x=250.
        assertEquals(
            PixelCrop(400, 800, 1000, 2000),
            toPixelCrop(Rect(350f, 200f, 600f, 700f), image, 2000, 4000)
        )
    }

    @Test
    fun `crop dragged past the photo is clamped to it`() {
        val image = fittedImageRect(1000f, 1000f, 2000, 4000)
        assertEquals(
            PixelCrop(0, 0, 2000, 4000),
            toPixelCrop(Rect(0f, 0f, 1000f, 1000f), image, 2000, 4000)
        )
        // Entirely inside a letterbox bar: still a valid, non-empty crop.
        assertEquals(1, toPixelCrop(Rect(0f, 0f, 100f, 100f), image, 2000, 4000).width)
        assertEquals(1, toPixelCrop(Rect(900f, 0f, 1000f, 100f), image, 2000, 4000).width)
    }
}
