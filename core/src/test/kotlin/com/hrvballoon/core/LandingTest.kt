package com.hrvballoon.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LandingTest {
    @Test fun durationGrowsWithHeightAndClamps() {
        assertEquals(1500L, Landing.durationMs(0.0))
        assertEquals(2750L, Landing.durationMs(0.5))
        assertEquals(4000L, Landing.durationMs(1.0))
        assertEquals(1500L, Landing.durationMs(-3.0))
        assertEquals(4000L, Landing.durationMs(9.0))
        assertEquals(2258L, Landing.durationMs(0.3033))   // 1500 + 758.25 rounds to the millisecond
    }

    @Test fun reducedMotionKeepsTheOldFixedDelay() {
        assertEquals(1500L, Landing.durationMs(1.0, reducedMotion = true))
        assertEquals(1500L, Landing.durationMs(0.5, true))
    }

    @Test fun startsAtHeightAndEndsExactlyOnTheGround() {
        val d = Landing.durationMs(0.8)
        assertEquals(0.8, Landing.height(0.8, 0), 0.0)
        assertEquals(0.0, Landing.height(0.8, d), 0.0)
        assertEquals(0.0, Landing.height(0.8, d + 5_000), 0.0)
        assertEquals(0.8, Landing.height(0.8, -50), 0.0)
        assertEquals(0.4, Landing.height(0.8, d / 2), 1e-3)   // smoothstep midpoint
    }

    @Test fun neverRisesAndStaysInRange() {
        for (h0 in listOf(0.0, 0.05, 0.5, 1.0)) {
            var prev = h0
            var t = 0L
            while (t <= Landing.durationMs(h0) + 100) {
                val h = Landing.height(h0, t)
                assertTrue("h0=$h0 t=$t h=$h", h <= prev && h >= 0.0 && h <= h0)
                prev = h
                t += 7
            }
        }
    }
}
