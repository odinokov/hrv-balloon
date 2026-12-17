package com.hrvballoon.ui

import com.hrvballoon.core.ComfortStreak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    /** The basket sways 2 px and a sitting rabbit's body centre is 1 px beyond its seat, so SEAT_PX - 3 is the worst-case distance. */
    @Test fun seatsLieOutsideTheFleeZoneEvenWithTheSway() {
        assertTrue(Tuning.Comfort.SEAT_PX - 3 > Tuning.Flee.GUARD_PX)
    }

    @Test fun theGroundHasHysteresisAndNeighboursNeverTouch() {
        assertTrue(Tuning.Comfort.GROUND_ENTER < Tuning.Comfort.GROUND_EXIT && Tuning.Comfort.GROUND_EXIT < 1.0)
        assertTrue(Tuning.Comfort.ROW_GAP_PX.first >= 3 && !Tuning.Comfort.ROW_GAP_PX.isEmpty())
    }

    @Test fun theVisitNumbersAreUsable() {
        for (r in listOf(Tuning.Comfort.TURN_EVERY_MS, Tuning.Comfort.TURN_MS)) assertTrue("$r", r.first >= 0 && r.first < r.last)   // drawn half-open
        assertTrue(Tuning.Comfort.TRIGGER_CYCLES > 0.0 && Tuning.Comfort.SEAT_PX > 0)
    }

    /** The promised numbers, pinned by value: a changed constant fails here. */
    @Test fun theComfortNumbersAreTheOnesPromised() {
        assertEquals(1.0, Tuning.Comfort.TRIGGER_CYCLES, 0.0)
        assertEquals(0.05, Tuning.Comfort.GROUND_ENTER, 0.0)
        assertEquals(0.15, Tuning.Comfort.GROUND_EXIT, 0.0)
        assertEquals(0.15, Tuning.Flee.BELOW, 0.0)
    }

    /** Seated rabbits never flee during a bob: the exit line may not lie below the flee window's top. */
    @Test fun theExitLineIsNotBelowTheFleeWindow() {
        assertTrue(Tuning.Comfort.GROUND_EXIT >= Tuning.Flee.BELOW)
    }

    /** [n] frames of [cycles] each at height [h], live and with a signal. */
    private fun ComfortStreak.hold(h: Double, cycles: Double, n: Int = 1) = repeat(n) { update(h, cycles, live = true, frozen = false) }

    @Test fun aBasketHoveringTwoToFourPercentUpCountsAsOnTheGround() {
        for (h in listOf(0.03, 0.04, 0.049)) {   // between the old (0.02) and the new enter line, with cycles to pass any trigger
            val c = newComfortStreak()
            c.hold(h, 6.0)
            assertTrue("$h", c.active)
        }
    }

    @Test fun aBasketAtTheEnterLineOrAboveIsNotOnTheGround() {
        val c = newComfortStreak()
        c.hold(Tuning.Comfort.GROUND_ENTER, 6.0)
        assertFalse(c.active)
    }

    @Test fun aVisitSurvivesTheBasketBobbingUpToTwelvePercentAndEndsAboveTheExitLine() {
        val c = newComfortStreak()
        c.hold(0.0, 6.0)
        assertTrue(c.active)
        for (h in listOf(0.06, 0.12, 0.09, 0.0, 0.12)) { c.hold(h, 0.0); assertTrue("$h", c.active) }
        c.hold(0.16, 0.0)
        assertFalse(c.active)
    }

    @Test fun oneLiveCycleOnTheGroundSeatsTheRabbits() {
        val c = newComfortStreak()
        c.hold(0.0, 0.99)
        assertFalse(c.active)
        c.hold(0.0, 0.01)
        assertTrue(c.active)
    }
}
