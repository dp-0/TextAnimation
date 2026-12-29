package com.example.textanimation.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class BackgroundCropTest {
    @Test fun sameShapeUsesWholePicture() {
        assertEquals(PixelRect(0, 0, 400, 400), coverCrop(400, 400, 1080, 1080))
    }

    @Test fun wideImageIsCutAtTheSides() {
        // 2000x1000 onto a square: the middle 1000 pixels across, all of the height.
        assertEquals(PixelRect(500, 0, 1500, 1000), coverCrop(2000, 1000, 500, 500))
    }

    @Test fun tallImageIsCutAtTheTopAndBottom() {
        assertEquals(PixelRect(0, 500, 1000, 1500), coverCrop(1000, 2000, 800, 800))
    }

    @Test fun shapesDifferentFromTheCanvasKeepItsRatio() {
        // A 1000x500 canvas from a square picture: full width, the middle half of the height.
        assertEquals(PixelRect(0, 250, 1000, 750), coverCrop(1000, 1000, 1000, 500))
    }

    @Test fun sampleSizeKeepsTheLongerSideWithinTheLimit() {
        assertEquals(1, sampleSizeFor(2048, 1000, 2048))
        assertEquals(2, sampleSizeFor(4000, 3000, 2048))
        assertEquals(4, sampleSizeFor(8000, 100, 2048))
    }
}
