package com.hrvballoon.ui

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StateRandomTest {
    private val seeds = listOf(0L, 1L, 7L, 42L, 99L, -3L, Long.MAX_VALUE, Long.MIN_VALUE, 0x123456789ABCDEFL)

    /** Same draws as java.util.Random: power-of-two and other bounds (1_500_000_000 sends the rejection loop round more than once), doubles, bits. */
    @Test fun drawsTheSameNumbersAsJavaUtilRandom() {
        for (seed in seeds) {
            val a = StateRandom(seed)
            val b = Random(seed)
            repeat(200) {
                for (bound in intArrayOf(2, 3, 4, 6, 100, 1024, 1_500_000_000)) assertEquals("seed $seed bound $bound", b.nextInt(bound), a.nextInt(bound))
                assertEquals(b.nextDouble(), a.nextDouble(), 0.0)
                assertEquals(b.nextInt(), a.nextInt())
                assertEquals(b.nextLong(), a.nextLong())
            }
        }
    }

    @Test fun deriveLeavesTheParentWhereItWasAndGivesAStreamOfItsOwn() {
        for (seed in seeds) {
            val a = StateRandom(seed)
            repeat(5) { a.nextInt() }
            val before = a.state
            val d = a.derive()
            assertEquals(before, a.state)
            assertNotEquals(a.nextInt(), d.nextInt())   // a distinct stream, not the parent's next draw
        }
    }
}
