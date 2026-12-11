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
        val travel = PixelScene(160, 284).let { it.sunY(0.87) - it.sunY(0.0) }   // the sun slides between rows, so look at one that is on a whole row
        val (lower, rowLower) = glowOffsets(0.87 * 4 / travel)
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

    // ---- balloon shadow ----

    private val scene = PixelScene(160, 284)
    private val bx = 67   // reduced motion: the balloon rests at 0.42 w

    /** Shadow pixels as (dx from the balloon axis, row below the ground line): where the frame differs from the same frame with the balloon too high to shadow. */
    private fun shadow(height: Double, progress: Double = 0.0): Set<Pair<Int, Int>> {
        val px = scene.render(state(height, progress, reduced = true)).copyOf()
        val ref = scene.render(state(1.0, progress, reduced = true))
        return (1..2).flatMap { dy -> (0 until 160).filter { px[(scene.groundY + dy) * 160 + it] != ref[(scene.groundY + dy) * 160 + it] }.map { (it - bx) to dy } }.toSet()
    }

    @Test fun balloonShadowFadesWithHeightAndStaysAnchoredToTheBalloon() {
        assertEquals(36, shadow(0.0).size)   // full: 21 px + 15 px
        val heights = listOf(0.0, 0.05, 0.10, 0.12, 0.15, 0.2, 0.25, 0.29, 0.3, 0.5, 1.0)
        val sets = heights.map { shadow(it) }
        for (i in 1 until sets.size) assertTrue("h=${heights[i]}", sets[i - 1].containsAll(sets[i]))
        assertEquals(32, sets[2].size)                                   // full up to 0.10: the whole line at its width (hw 9)
        assertTrue(sets[5].size in 1 until 32)                           // 0.2: dithered thinner than the line it would be
        assertTrue(sets[4].size < sets[2].size)
        for (i in heights.indices) if (heights[i] >= 0.3) assertTrue("h=${heights[i]}", sets[i].isEmpty())
        for (set in sets) for ((dx, dy) in set) assertTrue("no mirror of ($dx,$dy)", (-dx to dy) in set)
    }

    @Test fun balloonShadowIsNeverLighterThanTheGroundAtAnyDuskPhase() {
        fun lum(c: Int) = (c shr 16 and 0xFF) * 299 + (c shr 8 and 0xFF) * 587 + (c and 0xFF) * 114
        for (k in 0 until Palette.PHASES) {
            val progress = k / (Palette.PHASES - 1.0)
            val px = scene.render(state(0.0, progress, reduced = true)).copyOf()
            val ref = scene.render(state(1.0, progress, reduced = true))
            for (dy in 1..2) for (dx in -(10 - 3 * (dy - 1))..(10 - 3 * (dy - 1))) {
                val i = (scene.groundY + dy) * 160 + bx + dx
                assertTrue("phase $k at ($dx,$dy)", lum(px[i]) <= lum(ref[i]))
            }
        }
    }

    // ---- one still rabbit under reduced motion ----

    private fun rabbitSpan(px: IntArray): IntRange? {
        val xs = px.indices.filter { px[it] == Palette.RABBIT && it / 160 in scene.groundY - 1..scene.groundY + 4 }.map { it % 160 }
        return if (xs.isEmpty()) null else xs.min()..xs.max()
    }

    @Test fun reducedMotionSeatsOneStillRabbitOnTheMeadow() {
        val a = scene.render(state(reduced = true, timeMs = 1_000)).copyOf()
        assertTrue("a rabbit is visible", rabbitSpan(a) != null)
        assertTrue(a.contentEquals(scene.render(state(reduced = true, timeMs = 60_000))))
        val spans = (1L..99L).map { seed ->
            rabbitSpan(PixelScene(160, 284, seed).render(state(reduced = true, timeMs = 1_000))).also { assertTrue("seed $seed", it != null) }!!
        }
        for ((i, r) in spans.withIndex()) assertTrue("seed ${i + 1} at $r", r.last < 47 || r.first > 87)   // clear of the balloon column (0.42 w +- 20)
        for ((i, r) in spans.withIndex()) assertTrue("seed ${i + 1} at $r", r.first >= 0 && r.last < 160 - 11)
        assertTrue("distinct x: ${spans.map { it.first }.toSet().size}", spans.map { it.first }.toSet().size >= 30)
    }

    @Test fun withMotionThereIsNoRabbitAtTheStart() {
        assertEquals(null, rabbitSpan(scene.render(state(reduced = false, timeMs = 1_000))))
    }

    // ---- far hill ----

    @Test fun theFarHillsFirstDrawSpreadsOverTheUnitIntervalAcrossSeeds() {
        val first = (1L..99L).map { PixelScene.sceneRandom(it).nextDouble() }   // the value that becomes the far hill's wave factor
        assertTrue("span ${first.max() - first.min()}", first.max() - first.min() > 0.9)
        for (d in 0 until 10) assertTrue("decile $d empty", first.any { (it * 10).toInt() == d })
    }

    @Test fun theSceneBuildsItsHillsFromTheSceneRandom() {
        val px = PixelScene(160, 284, 7).render(state(progress = 0.0, reduced = true))
        val crest = listOf(0, 20, 40, 60, 80, 100, 120, 140, 159).map { x -> (0 until 284).firstOrNull { px[it * 160 + x] == Palette.HILL_FAR_CREST } ?: -1 }
        assertEquals(listOf(156, 154, 164, 169, 164, 153, 154, 155, 154), crest)   // seed 7: pinned; reverting init to Random(seed) moves them
    }
}
