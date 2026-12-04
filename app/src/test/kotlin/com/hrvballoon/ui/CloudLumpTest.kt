package com.hrvballoon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudLumpTest {
    @Test fun everyLumpTopIsAtLeastThreePxWide() {
        for (r in 1..6) assertTrue("r=$r", 2 * PixelScene.Cloud.lumpHalfWidth(r, -r) + 1 >= 3)
    }

    @Test fun lumpsNeverNarrowGoingDown() {
        for (r in 1..6) for (dy in -r..-2) assertTrue("r=$r dy=$dy", PixelScene.Cloud.lumpHalfWidth(r, dy) <= PixelScene.Cloud.lumpHalfWidth(r, dy + 1))
    }

    /** The underline spans c-r+1..c+r-1 per lump; the bottom body row must stick out 1 px past it on each side. */
    @Test fun bottomBodyRowIsOnePxWiderThanTheUnderlineOnEachSide() {
        for (r in 1..6) assertEquals("r=$r", (r - 1) + 1, PixelScene.Cloud.lumpHalfWidth(r, -1))
    }
}
