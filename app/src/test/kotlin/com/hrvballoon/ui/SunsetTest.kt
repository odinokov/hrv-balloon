package com.hrvballoon.ui

import org.junit.Assert.assertTrue
import org.junit.Test

/** The sunset is slow and smooth: the sun's position never jumps or goes back, and its pixels change a few at a time. */
class SunsetTest {
    private val sunColours = setOf(Palette.SUN, Palette.SUN_RIM, Palette.SUN_LOW, Palette.SUN_LOW_RIM, Palette.SUN_GLOW)
    private fun state(p: Double) = SceneState(0.0, false, 0.5, true, false, false, 1_000, progress = p, reducedMotion = true)

    @Test fun theSunNeverMovesMoreThanOnePixelPerFrameNorBackwards() {
        for (seed in listOf(7L, 42L)) {
            val scene = PixelScene(160, 284, seed)
            var prev = scene.sunY(0.0)
            for (f in 1..15 * 60 * 60) {   // a 15 minute session at 60 fps
                val y = scene.sunY(f / (15 * 60 * 60.0))
                assertTrue("seed $seed frame $f: $prev -> $y", y - prev in 0.0..1.0)
                prev = y
            }
        }
    }

    /** At whole-pixel steps today ~150-300 sun pixels flip in one frame; the dissolve spreads them over 16 sub-steps. */
    @Test fun sunPixelsChangeAFewAtATimeAcrossTheSunset() {
        for (seed in listOf(7L, 42L)) {
            val scene = PixelScene(160, 284, seed)
            var prev = scene.render(state(0.0)).copyOf()
            var worst = 0
            for (f in 30..15 * 60 * 60 step 30) {   // every half second of a 15 minute session
                val now = scene.render(state(f / (15 * 60 * 60.0)))
                worst = maxOf(worst, now.indices.count { now[it] != prev[it] && (now[it] in sunColours || prev[it] in sunColours) })
                prev = now.copyOf()
            }
            assertTrue("seed $seed: $worst sun pixels changed within half a second", worst <= 30)
        }
    }
}
