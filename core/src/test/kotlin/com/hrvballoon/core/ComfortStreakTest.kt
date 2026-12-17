package com.hrvballoon.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComfortStreakTest {
    private fun streak() = ComfortStreak(triggerCycles = 5.0, groundEnter = 0.02, groundExit = 0.08)

    /** [n] frames of [cycles] each at [h]. */
    private fun ComfortStreak.run(n: Int, h: Double = 0.0, cycles: Double = 1.0, live: Boolean = true, frozen: Boolean = false) =
        repeat(n) { update(h, cycles, live, frozen) }

    @Test fun itSwitchesOnAfterFiveLiveCyclesOnTheGround() {
        val c = streak()
        c.run(4)
        assertFalse(c.active)
        c.run(1)
        assertTrue(c.active)
    }

    @Test fun partialCyclesAddUp() {
        val c = streak()
        c.run(19, cycles = 0.25)
        assertFalse(c.active)
        c.run(1, cycles = 0.25)
        assertTrue(c.active)
    }

    @Test fun settlingAndALostSignalHoldTheCountWithoutResettingIt() {
        val c = streak()
        c.run(3)
        c.run(100, live = false)
        c.run(100, frozen = true)
        assertFalse(c.active)
        c.run(1)
        assertFalse(c.active)
        c.run(1)
        assertTrue(c.active)
    }

    @Test fun theBasketMustHaveSettledBeforeAnythingCounts() {
        val c = streak()
        c.run(50, h = 0.05)   // hovering low but never below the enter line
        assertFalse(c.active)
        c.run(5, h = 0.019)
        assertTrue(c.active)
    }

    @Test fun aTwitchBelowTheExitLineDoesNotBreakTheStreak() {
        val c = streak()
        c.run(1)
        c.run(1, h = 0.08)   // exactly at the exit line: still down, and the cycle counts
        c.run(1, h = 0.05)
        c.run(1, h = 0.0)
        assertFalse(c.active)
        c.run(1)
        assertTrue(c.active)
    }

    @Test fun liftingOffEndsTheVisitAndTheCountStartsOver() {
        val c = streak()
        c.run(5)
        assertTrue(c.active)
        c.run(1, h = 0.081)
        assertFalse(c.active)
        c.run(5, h = 0.05)   // back down, but not below the enter line: nothing counts yet
        assertFalse(c.active)
        c.run(1, h = 0.01)
        c.run(3)
        assertFalse(c.active)
        c.run(1)
        assertTrue(c.active)
    }

    @Test fun liftingOffThrowsAwayACountThatWasNotYetEnough() {
        val c = streak()
        c.run(4)
        c.run(1, h = 0.5)
        c.run(1, h = 0.0)
        c.run(3)
        assertFalse(c.active)
        c.run(1)
        assertTrue(c.active)
    }

    @Test fun onceOnItStaysOnWhileTheBasketStaysDown() {
        val c = streak()
        c.run(5)
        c.run(100, live = false)
        c.run(100, frozen = true)
        assertEquals(true, c.active)
    }
}
