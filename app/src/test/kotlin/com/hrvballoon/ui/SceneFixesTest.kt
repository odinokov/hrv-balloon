package com.hrvballoon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Visual-defect pins for the main scene (HRV-015): sun glow, balloon shadow, still rabbit, far hill. */
class SceneFixesTest {
    private fun state(height: Double = 0.0, progress: Double = 0.0, reduced: Boolean = false, timeMs: Long = 1_000) =
        SceneState(height, false, 0.5, true, false, false, timeMs, progress = progress, reducedMotion = reduced)

    private fun pixels(px: IntArray, color: Int, w: Int) = px.indices.filter { px[it] == color }.map { it % w to it / w }.toSet()

    /** Glow offsets from the disc centre (the centre of the full disc's bounding box). */
    private fun glowOffsets(progress: Double): Pair<Set<Pair<Int, Int>>, Int> {
        val scene = PixelScene(160, 284)
        val px = scene.render(state(progress = progress))
        val disc = pixels(px, Palette.SUN, 160)
        val cx = (disc.minOf { it.first } + disc.maxOf { it.first }) / 2
        val cy = (disc.minOf { it.second } + disc.maxOf { it.second }) / 2
        return pixels(px, Palette.SUN_GLOW, 160).map { (it.first - cx) to (it.second - cy) }.toSet() to cy
    }

    @Test fun sunGlowIsMirrorSymmetricAboutTheDiscAndKeepsItsPatternAsTheSunSinks() {
        val (high, rowHigh) = glowOffsets(0.0)
        val (lower, rowLower) = glowOffsets(0.1)
        assertTrue("the sun moved: $rowHigh vs $rowLower", rowLower - rowHigh >= 3)
        for (g in listOf(high, lower)) {
            assertTrue("glow=${g.size}", g.size > 20)
            for ((dx, dy) in g) {
                assertTrue("no mirror of ($dx,$dy) left-right", (-dx to dy) in g)
                assertTrue("no mirror of ($dx,$dy) up-down", (dx to -dy) in g)
            }
        }
        assertEquals(high, lower)
    }
}
