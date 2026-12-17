package com.hrvballoon.ui

import java.util.Random
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dash pins. update() samples the pace at the end of each 50 ms tick, so the distances are tick-derived:
 * pace 3 for ticks 1..11 (1.1 px per pace unit per tick), pace 2 for ticks 12..23, pace 1 from tick 24.
 */
class RabbitTest {
    private val t0 = 120_000L

    /** A rabbit that has just appeared at the edge and runs inward; [dir] is its running direction. */
    private fun running(seed: Long = 7): Pair<Rabbit, Int> {
        val r = Rabbit(Random(seed), 400, shy = false)
        r.update(0, null)
        r.update(t0, null)
        return r to if (r.x < 0) 1 else -1
    }

    /** The basket [offset] px behind the rabbit's body centre, so it flees along its running direction. */
    private fun basket(r: Rabbit, dir: Int, offset: Int) = (r.x + 4).toInt() - dir * offset

    private fun Rabbit.tick(k: Int, starX: Int? = null) = update(t0 + 50L * k, starX)

    @Test fun aFleeingRabbitRunsThreeThenTwoThenOneTimesItsPaceInEitherDirection() {
        val dirs = mutableSetOf<Int>()
        for (seed in 1L..8L) {
            val (r, dir) = running(seed)
            dirs += dir
            val x0 = r.x
            r.fleeFrom(basket(r, dir, 5), t0)
            val d = DoubleArray(30)
            for (k in 1..29) { r.tick(k); d[k] = (r.x - x0) * dir }
            assertEquals(36.3, d[11], 1e-6)
            assertEquals(38.5, d[12], 1e-6)
            assertEquals(62.7, d[23], 1e-6)
            assertEquals(63.8, d[24], 1e-6)
            assertEquals(69.3, d[29], 1e-6)
        }
        assertEquals(setOf(1, -1), dirs)
    }

    @Test fun aRabbitAtTheGuardEdgeFleesAndOneBeyondItStaysPut() {
        for ((offset, fled) in listOf(9 to true, 10 to false)) {
            val (r, dir) = running()
            val x0 = r.x
            r.fleeFrom((r.x + 4).toInt() - dir * offset, t0)
            for (k in 1..11) r.tick(k)
            assertEquals("offset $offset", if (fled) 36.3 else 12.1, (r.x - x0) * dir, 1e-6)
        }
    }

    @Test fun aSecondBasketDuringTheDashDoesNotRestartIt() {
        val (r, dir) = running()
        val x0 = r.x
        r.fleeFrom(basket(r, dir, 5), t0)
        for (k in 1..6) r.tick(k)
        r.fleeFrom(basket(r, dir, 5), t0 + 300)
        for (k in 7..24) r.tick(k)
        assertEquals(63.8, (r.x - x0) * dir, 1e-6)
    }

    @Test fun aHiddenRabbitDoesNotFlee() {
        val r = Rabbit(Random(7), 400, shy = false)
        r.update(0, null)
        r.fleeFrom(4, 0)
        for (k in 1..11) r.update(50L * k, null)
        assertEquals(0.0, abs(r.x), 0.0)
    }

    @Test fun aRabbitTakingASeatDrawsTheGapFirstThenItsLookAwayPausesFromItsOwnDice() {
        val r = Rabbit(Random(11), 400, shy = false)
        r.update(0, null)   // the first visit's wait
        val ref = Random(11).also { it.nextDouble() }
        val gap = Tuning.Comfort.ROW_GAP_PX.first + ref.nextInt(Tuning.Comfort.ROW_GAP_PX.last - Tuning.Comfort.ROW_GAP_PX.first + 1)
        fun ms(range: IntRange) = (range.first + ref.nextDouble() * (range.last - range.first)).toLong()
        val sitFor = ms(Tuning.Comfort.TURN_EVERY_MS)
        val lookFor = ms(Tuning.Comfort.TURN_MS)
        val sitAgain = ms(Tuning.Comfort.TURN_EVERY_MS)
        r.takeSeat(200, 1, 1_000)
        assertEquals(gap, r.gapPx)
        assertEquals(197.0, r.x, 0.0)
        assertEquals(200, r.seatCentre)
        r.update(1_000 + sitFor - 1, null)
        assertFalse(r.lookingAway)
        r.update(1_000 + sitFor, null)
        assertTrue(r.lookingAway)
        r.update(1_000 + sitFor + lookFor - 1, null)
        assertTrue(r.lookingAway)
        r.update(1_000 + sitFor + lookFor, null)
        assertFalse(r.lookingAway)
        r.update(1_000 + sitFor + lookFor + sitAgain - 1, null)
        assertFalse(r.lookingAway)
        r.update(1_000 + sitFor + lookFor + sitAgain, null)
        assertTrue(r.lookingAway)
    }

    @Test fun theGapTakesEveryValueOfTheRangeIncludingBothEnds() {
        val gaps = (1L..400L).map { seed -> Rabbit(Random(seed), 400, shy = false).also { it.update(0, null); it.takeSeat(100, 1, 0) }.gapPx }.toSet()
        assertEquals(Tuning.Comfort.ROW_GAP_PX.toSet(), gaps)
    }

    @Test fun aRabbitLeavingItsSeatRunsOnTheWayItWasRunningBefore() {
        val dirs = mutableSetOf<Int>()
        for (seed in 1L..8L) {
            val (r, dir) = running(seed)
            dirs += dir
            r.takeSeat(100, if (dir > 0) 1 else -1, t0)
            assertTrue(r.seated)
            r.update(t0 + 5_000, null)   // seated: does not move
            assertEquals(97.0, r.x, 0.0)
            r.release(t0 + 5_000)
            assertFalse(r.seated)
            r.update(t0 + 5_200, null)
            assertTrue("seed $seed", (r.x - 97.0) * dir > 0)
        }
        assertEquals(setOf(1, -1), dirs)
    }

    @Test fun aRabbitLeavingItsSeatDuringALookAwaySpellRunsOnTheWayItWasRunningNotTheWayItLooked() {
        for (seed in 1L..8L) {
            val (r, dir) = running(seed)
            r.takeSeat(100, if (dir > 0) 1 else -1, t0)
            var t = t0
            while (!r.lookingAway) { t += 100; r.update(t, null) }
            r.release(t)
            assertFalse(r.seated)
            assertFalse(r.lookingAway)
            r.update(t + 200, null)
            assertTrue("seed $seed", (r.x - 97.0) * dir > 0)
        }
    }
}
