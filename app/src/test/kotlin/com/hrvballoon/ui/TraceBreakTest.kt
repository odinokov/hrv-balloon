package com.hrvballoon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The trace panel leaves a gap where a beat did not enter the trace; contiguous beats draw as before. */
class TraceBreakTest {
    private val w = 160
    private val h = 284
    private val x1 = w - 5
    private val dt = 30_000.0 / (x1 - 4 - 1)   // ms per column
    private val now = 450_000L

    private fun beats(skip: Set<Int> = emptySet()) = (0..33).filter { it !in skip }.map { 420_000.0 + 900 * it }

    private fun render(t: List<Double>, brk: BooleanArray, hr: DoubleArray = DoubleArray(t.size) { 66.0 + (it % 5) }, at: Long = now, lead: Pair<Double, Double>? = null, pacerMs: Double = 0.0): IntArray {
        val s = SceneState(0.6, true, 0.5, true, true, false, 1_000, traceT = t.toDoubleArray(), traceHr = hr, traceNowMs = at, traceBreak = brk,
            traceLeadT = lead?.first ?: Double.NaN, traceLeadHr = lead?.second ?: Double.NaN, pacerPeriodMs = pacerMs)
        return PixelScene(w, h).render(s)
    }

    /** Pixels of the trace colour in the panel column showing session time [ms]. */
    private fun inkAt(px: IntArray, ms: Double): Int {
        val x = x1 - ((now - ms) / dt).toInt()
        return (233..274).count { px[it * w + x] == Palette.TRACE }
    }

    private fun gapFlags(t: List<Double>, after: Double) = BooleanArray(t.size) { t[it] == after }

    /** Panel rows holding the trace colour in each column whose session time is in [fromMs, toMs): column -> rows. */
    private fun inkIn(px: IntArray, fromMs: Double, toMs: Double, at: Long = now): Map<Int, List<Int>> =
        (4 + 1 until x1).filter { at - (x1 - it) * dt >= fromMs && at - (x1 - it) * dt < toMs }
            .associateWith { x -> (230..278).filter { px[it * w + x] == Palette.TRACE } }.filterValues { it.isNotEmpty() }

    @Test fun aSkippedBeatLeavesADottedBridgeOverTheMissingInterval() {
        val t = beats(skip = setOf(20))   // 437.1 s and 438.9 s are neighbours; the beat at 438.0 s is missing
        val px = render(t, gapFlags(t, 438_900.0))
        // the runs end at the grid samples 437.0 s and begin at 439.0 s; the dots sit on every 3rd grid sample between
        val dots = inkIn(px, 437_000.0, 439_000.0)
        assertEquals(listOf(91, 94, 97), dots.keys.toList())
        assertTrue("one dot per column", dots.values.all { it.size == 1 })
        assertTrue("the runs are drawn on both sides", inkAt(px, 439_200.0) > 0 && inkAt(px, 435_000.0) > 0)
        val ya = inkIn(px, 436_600.0, 437_000.0).values.last().last()      // last drawn pixel of the left run
        val yb = inkIn(px, 439_000.0, 439_400.0).values.first().first()   // first drawn pixel of the right run
        val ys = dots.values.map { it[0] }
        assertTrue("dots on the line from $ya to $yb: $ys", ys.all { it in minOf(ya, yb) - 1..maxOf(ya, yb) + 1 })
        assertEquals("dots follow the line", ys.sorted().let { if (yb >= ya) it else it.reversed() }, ys)
    }

    @Test fun noRunOnOneSideMeansNoBridge() {
        val t = beats()
        val beforeNewest = render(t, BooleanArray(t.size) { it == t.size - 1 })
        assertTrue(beforeNewest.contentEquals(render(t, BooleanArray(0))))
    }

    @Test fun aFirstBeatLeftBeforeABreakStillAnchorsTheBridge() {
        // the beat before the first one has left the window: the lone first beat is the bridge's left end (was: no bridge)
        val t = beats()
        val dots = inkIn(render(t, BooleanArray(t.size) { it == 1 }), 420_100.0, 421_000.0)
        assertEquals(1, dots.size)
    }

    @Test fun theDotsTravelWithTheLineWhileTheTraceScrolls() {
        val t = (0..60).map { 400_000.0 + 1_000 * it }.filter { it != 435_000.0 }   // gap from 434 s to 436 s
        val hr = DoubleArray(t.size) { 66.0 + 4 * kotlin.math.sin(it * 0.7) }
        val brk = BooleanArray(t.size) { t[it] == 436_000.0 }
        var prev: List<Int>? = null
        var frames = 0
        for (f in 0 until 40) {
            val at = 445_040L + 250 * f
            val cols = inkIn(render(t, brk, hr, at), 434_000.0, 436_000.0, at).keys.toList()
            assertEquals("frame $f: dots", 3, cols.size)
            assertEquals("frame $f: every 3rd column", listOf(3, 3), cols.zipWithNext { a, b -> b - a })
            // each dot sits on its own grid sample: its session time is a fixed one, not one relative to the line's end
            val phase = cols.map { Math.floorMod(Math.round(it - x1 + at / dt).toInt(), 3) }.distinct()
            assertEquals("frame $f: phase", listOf(2), phase)
            prev?.let { p -> assertTrue("frame $f: moved by ${p[0] - cols[0]} columns", p.zip(cols).all { (a, b) -> a - b in 1..2 && a - b == p[0] - cols[0] }) }
            prev = cols
            frames++
        }
        assertEquals(40, frames)
    }

    /** What the engine hands over at [at]: the beats of the last 30 s of [all] (and, once the beat before a flagged first one is evicted, that beat as the bridge's left anchor). */
    private fun renderWindow(all: List<Double>, hr: DoubleArray, flags: Set<Double>, at: Long, pacerMs: Double = 0.0): IntArray {
        val keep = all.indices.filter { all[it] >= at - 30_000 }
        val t = keep.map { all[it] }
        val p = keep.first() - 1
        val lead = if (t.first() in flags && p >= 0) all[p] to hr[p] else null
        return render(t, BooleanArray(t.size) { t[it] in flags }, DoubleArray(t.size) { hr[keep[it]] }, at, lead, pacerMs)
    }

    /** Scrolls [all] by [frames] 250 ms steps from [from]; the bridge dots in [fromMs, toMs) must leave one at a time, moving with the line, never reappear. Returns the dot counts. */
    private fun dotsLeaveOneAtATime(all: List<Double>, hr: DoubleArray, flags: Set<Double>, from: Long, frames: Int, fromMs: Double, toMs: Double, pacerMs: Double = 0.0): List<Int> {
        var prev: List<Int>? = null
        val counts = mutableListOf<Int>()
        for (f in 0 until frames) {
            val at = from + 250 * f
            val ink = inkIn(renderWindow(all, hr, flags, at, pacerMs), fromMs, toMs, edge(at, pacerMs).toLong())
            val cols = ink.keys.toList()
            counts += cols.size
            val ys = ink.values.map { it[0] }
            assertTrue("frame $f: the dots stay on one straight line: $ys", ys.zipWithNext { a, b -> b - a }.let { d -> d.all { it >= 0 } || d.all { it <= 0 } })
            prev?.let { p ->
                assertTrue("frame $f: ${p.size} -> ${cols.size} dots", p.size - cols.size in 0..1)
                if (cols.isEmpty()) assertTrue("frame $f: the last dot left early", p.isEmpty() || p.last() - 2 <= 4)
                else {
                    val shift = p[p.size - cols.size] - cols[0]   // the dots that are left moved together
                    val move = (edge(at, pacerMs) - edge(at - 250, pacerMs)) / dt   // the dots ride the time axis: a shift is its move rounded down or up
                    assertTrue("frame $f: shift $shift, axis $move", shift in kotlin.math.floor(move).toInt()..kotlin.math.ceil(move).toInt())
                    // a dot is gone only once it has crossed the panel's left edge, and none comes back
                    assertEquals("frame $f: dots", p.map { it - shift }.filter { it > 4 }, cols)
                }
            }
            prev = cols
        }
        return counts
    }

    @Test fun aBridgeScrollsOffTheLeftEdgeADotAtATime() {
        val all = (0..85).map { 400_000.0 + 1_000 * it }.filter { it != 435_000.0 }   // gap from 434 s to 436 s
        val hr = DoubleArray(all.size) { 66.0 + 4 * kotlin.math.sin(it * 0.7) }
        // the left run's beat leaves the 30 s window at 463 s and 464 s, the right end of the gap at 466 s
        assertEquals(listOf(3, 2, 1, 0), dotsLeaveOneAtATime(all, hr, setOf(436_000.0), 460_040, 40, 434_000.0, 436_000.0).distinct())
    }

    @Test fun aBridgeOverTwoBreaksAroundOneBeatScrollsOffADotAtATime() {
        // good (440 s), gap, a lone beat off the grid (442.3 s), gap, then a run from 444.6 s: both breaks are flagged
        val all = listOf(430_000.0, 431_000.0, 432_000.0, 433_000.0, 434_000.0, 435_000.0, 436_000.0, 437_000.0, 438_000.0, 439_000.0, 440_000.0, 442_300.0) + (0..40).map { 444_600.0 + 1_000 * it }
        val hr = DoubleArray(all.size) { 66.0 + 4 * kotlin.math.sin(it * 0.7) }
        val counts = dotsLeaveOneAtATime(all, hr, setOf(442_300.0, 444_600.0), 469_040, 30, 440_100.5, 444_600.0)
        assertTrue("$counts", counts.first() > 4 && counts.last() == 0 && counts.zipWithNext().all { (a, b) -> b <= a })
    }

    @Test fun aBridgeScrollsOffADotAtATimeWhileThePacerRuns() {
        val all = (0..85).map { 400_000.0 + 1_000 * it }.filter { it != 435_000.0 }
        val hr = DoubleArray(all.size) { 66.0 + 4 * kotlin.math.sin(it * 0.7) }
        val counts = dotsLeaveOneAtATime(all, hr, setOf(436_000.0), 460_040, 40, 434_000.0, 436_000.0, pacerMs = 10_000.0)
        assertEquals(listOf(3, 2, 1, 0), counts.distinct())
    }

    /** The panel's right-edge time: [at], or ahead of it by the ease-out lead while a pacer runs (as PixelScene computes it, inhale fraction 0.4, no offset). */
    private fun edge(at: Long, pacerMs: Double): Double {
        if (pacerMs <= 0) return at.toDouble()
        val ph = (at / pacerMs).let { it - kotlin.math.floor(it) }
        val from = if (ph < 0.4) 0.0 else 0.4
        val span = (if (ph < 0.4) 0.4 else 1.0) - from
        val u = (ph - from) / span
        return at + ((1 - (1 - u) * (1 - u)) - u) * span * pacerMs
    }

    /** A gap from 434.0 s to [rightMs], scrolled: the dots keep their grid samples and move with the panel's time axis. */
    private fun scrollsWithTheLine(rightMs: Double, dotCount: Int, pacerMs: Double) {
        val t = (0..34).map { 400_000.0 + 1_000 * it } + (0..24).map { rightMs + 1_000 * it }
        val hr = DoubleArray(t.size) { 66.0 + 4 * kotlin.math.sin(it * 0.7) }
        val brk = BooleanArray(t.size) { t[it] == rightMs }
        var prev: List<Int>? = null
        for (f in 0 until 40) {
            val at = 445_040L + 250 * f
            val te = edge(at, pacerMs)
            val cols = inkIn(render(t, brk, hr, at, pacerMs = pacerMs), 434_000.0, kotlin.math.ceil(rightMs / dt) * dt, te.toLong()).keys.toList()
            assertEquals("frame $f: dots", dotCount, cols.size)
            assertTrue("frame $f: every 3rd column", cols.zipWithNext { a, b -> b - a }.all { it == 3 })
            assertEquals("frame $f: phase", listOf(2), cols.map { Math.floorMod(Math.round(it - x1 + te / dt).toInt(), 3) }.distinct())
            prev?.let { p ->
                val move = (te - edge(at - 250, pacerMs)) / dt
                assertTrue("frame $f: moved by ${p[0] - cols[0]} columns, the axis by $move", p.zip(cols).all { (a, b) -> kotlin.math.abs(a - b - move) < 1 && a - b == p[0] - cols[0] })
            }
            prev = cols
        }
    }

    @Test fun theDotsTravelWithTheLineOverAGapOfTenSamples() = scrollsWithTheLine(436_100.0, 4, 0.0)   // 10 interior grid samples: not a multiple of 3

    @Test fun theDotsTravelWithTheLineWhileThePacerRuns() = scrollsWithTheLine(436_000.0, 3, 10_000.0)   // the panel edge runs ahead of the clock

    @Test fun withoutTheFlagTheLineBridgesTheMissingBeat() {
        val t = beats(skip = setOf(20))
        assertTrue(inkAt(render(t, BooleanArray(0)), 438_000.0) > 0)
    }

    @Test fun contiguousBeatsDrawTheSameWithAndWithoutFlags() {
        val t = beats()
        assertTrue(render(t, BooleanArray(0)).contentEquals(render(t, BooleanArray(t.size))))
    }

    @Test fun breaksAtTheWindowEdgesAndEverywhereDoNotCrash() {
        val t = beats()
        render(t, BooleanArray(t.size) { it == 0 })
        render(t, BooleanArray(t.size) { it == t.size - 1 })
        render(t, BooleanArray(t.size) { true })
        render(t, BooleanArray(3))   // shorter than the points: the missing flags read as no break
    }

    @Test fun smoothingDoesNotCrossABreakAtEitherRunEdge() {
        // Left run at 70 bpm, right run at 62 bpm, 1.2 s apart (inside the 1.8 s smoothing kernel). The right run is the longer one and lies below the left,
        // so the centring median is a right-run value whatever the left run is. Each run is constant, so inside its
        // own kernel it must draw on one row up to its very edge; any blending across the break bends the edge columns.
        val left = (0..8).map { 420_000.0 + 1_000 * it }
        val right = (0..15).map { 429_200.0 + 1_000 * it }
        val t = left + right
        val px = render(t, BooleanArray(t.size) { it == left.size }, DoubleArray(t.size) { if (it < left.size) 70.0 else 62.0 })
        fun rows(fromMs: Double, toMs: Double) = generateSequence(fromMs) { it + dt }.takeWhile { it <= toMs }.map { ms ->
            val x = x1 - ((now - ms) / dt).toInt()
            (230..278).filter { px[it * w + x] == Palette.TRACE }
        }.toList()
        val l = rows(420_000.0 + dt, 427_800.0)
        val r = rows(429_200.0 + dt, 442_000.0)
        assertTrue("left run is drawn", l.all { it.isNotEmpty() })
        assertTrue("right run is drawn up to its first column", r.all { it.isNotEmpty() })
        assertEquals("left run on one row", 1, l.flatten().distinct().size)
        assertEquals("right run on one row", 1, r.flatten().distinct().size)
    }
}
