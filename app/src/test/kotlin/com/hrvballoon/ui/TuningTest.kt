package com.hrvballoon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sanity of the scene numbers: a typo in [Tuning] fails here, not as a strange picture. */
class TuningTest {
    @Test fun everyRangeThePlainRabbitDrawsFromIsNotEmpty() {
        for (r in listOf(Tuning.Rabbit.OFFSCREEN_BOLD_MS, Tuning.Rabbit.OFFSCREEN_SHY_MS, Tuning.Rabbit.RUN_DECISION_MS, Tuning.Rabbit.SIT_MS))
            assertTrue("$r", r.first >= 0 && r.first < r.last)   // drawn half-open
    }

    @Test fun chancesAreProbabilitiesAndCoinsHaveTwoSides() {
        assertTrue(Tuning.Rabbit.JUMP_CHANCE in 0.0..1.0)
        for (n in listOf(Tuning.Rabbit.SIDE_ONE_IN, Tuning.Rabbit.SIT_ONE_IN, Tuning.Rabbit.TURN_ONE_IN, Tuning.Rabbit.LOOK_ONE_IN)) assertTrue("1 in $n", n >= 2)
    }

    @Test fun theFleePaceStepsDownAndTheHerdIsNotEmpty() {
        assertTrue(Tuning.Flee.FAST_PACE > Tuning.Flee.EASE_PACE && Tuning.Flee.EASE_PACE > 1)
        assertTrue(Tuning.Flee.BELOW in 0.0..1.0 && Tuning.Flee.GUARD_PX > 0 && Tuning.Flee.FAST_MS > 0 && Tuning.Flee.EASE_MS > 0)
        assertTrue(Tuning.Herd.START_COUNT >= 1 && Tuning.Herd.STARS_PER_RABBIT >= 1 && Tuning.Herd.STILL_GAP_PX > 0)
    }

    @Test fun theFleeWindowIsNotEmpty() {
        assertTrue(Tuning.Comfort.GROUND_ENTER > 0.0 && Tuning.Comfort.GROUND_ENTER < Tuning.Flee.BELOW)
    }

    /** The promised numbers, pinned by value: a changed constant fails here. */
    @Test fun theComfortNumbersAreTheOnesPromised() {
        assertEquals(0.05, Tuning.Comfort.GROUND_ENTER, 0.0)
        assertEquals(0.15, Tuning.Flee.BELOW, 0.0)
    }
}
