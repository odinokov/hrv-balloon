package com.hrvballoon.core

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The trace point after a missing beat carries a break flag, so the display does not bridge the gap. */
class SessionEngineTraceBreakTest {
    /** Packets (arrival ms, RR ms), ticked every 500 ms to [endMs]; the last state. */
    private fun last(packets: List<Pair<Long, Double>>, endMs: Long, act: Map<Long, (SessionEngine) -> Unit> = emptyMap()) = lastOf(packets.map { (at, rr) -> at to listOf(rr) }, endMs, act)

    /** The same with several RR per packet. */
    private fun lastOf(packets: List<Pair<Long, List<Double>>>, endMs: Long, act: Map<Long, (SessionEngine) -> Unit> = emptyMap()): UiState {
        val engine = SessionEngine(SessionConfig(5.5, 0.4, null, 0.0, 15.0, true, false), SessionCsvWriter(ByteArrayOutputStream()))
        var i = 0
        var s: UiState? = null
        var t = 0L
        while (t <= endMs) {
            act[t]?.invoke(engine)
            while (i < packets.size && packets[i].first <= t) packets[i].let { (at, rrs) -> engine.onPacket(at, HrsPacket(60, Contact.DETECTED, IntArray(rrs.size) { Math.round(rrs[it] * 1.024).toInt() })); i++ }
            s = engine.tick(t)
            t += 500
        }
        return s!!
    }

    private fun steady(fromS: Int, toS: Int) = (fromS..toS).map { it * 1000L to 1000.0 }

    private fun breaksAt(s: UiState) = s.traceT.filterIndexed { i, _ -> s.traceBreak[i] }

    @Test fun contiguousBeatsNeverBreak() {
        val s = last(steady(1, 40), 41_000)
        assertTrue(s.traceT.size > 20)
        assertEquals(s.traceT.size, s.traceBreak.size)
        assertTrue(s.traceBreak.none { it })
    }

    @Test fun aRejectedBeatBreaksBeforeTheNextPoint() {
        // two beats merged into one 2000 ms interval: the filter rejects it, so no point is drawn for it
        val s = last(steady(1, 20) + (22_000L to 2000.0) + steady(23, 40), 41_000)
        assertEquals(listOf(22_500.0), breaksAt(s))
    }

    @Test fun aLossBreaksBeforeTheFirstPointAfterIt() {
        val s = last(steady(1, 10) + steady(16, 40), 41_000)
        val after = s.traceT.first { it > 10_000 }
        assertEquals(listOf(after), breaksAt(s))
    }

    @Test fun aPointBeforeItsPredecessorIsDroppedAndBreaksTheNextOne() {
        // 4 beats queued behind 2 s of silence: the lowest-latency envelope moves, so the packet's first two beats
        // are stamped at or before the last beat already drawn (10.0 s)
        val packets = steady(1, 10).map { it.first to listOf(it.second) } + (12_000L to List(4) { 1000.0 }) + steady(13, 28).map { it.first to listOf(it.second) }
        val s = lastOf(packets, 29_000)
        assertTrue("times increase", s.traceT.toList().zipWithNext().all { (a, b) -> b > a })
        assertEquals(listOf(10_500.0), breaksAt(s))
    }

    @Test fun aPauseBreaksBeforeTheFirstPointAfterResume() {
        val s = last(steady(1, 40), 41_000, mapOf(15_000L to { e -> e.pause(15_000) }, 25_000L to { e -> e.resume(25_000) }))
        val after = s.traceT.first { it > 15_000 }
        assertTrue("no point from the pause", after > 24_000)
        assertEquals(listOf(after), breaksAt(s))
    }

    @Test fun aTimelineGapBreaksBeforeTheFirstPointAfterIt() {
        // 3 s of silence: late by 2 s, so the clock is re-anchored without the signal being lost
        val s = last(steady(1, 10) + steady(13, 40), 41_000)
        assertTrue(s.signal == Signal.OK)
        val after = s.traceT.first { it > 10_000 }
        assertEquals(listOf(after), breaksAt(s))
    }

    @Test fun beatsThatArrivedBeforeAGapStayOutOfTheTraceAndTheNextPointBreaks() {
        // beats 9 and 10 were still in the filter when the gap came: classified afterwards, they are not fresh
        val s = last(steady(1, 10) + steady(13, 40), 41_000)
        assertTrue(s.traceT.none { it in 8_000.0..10_000.0 })
        assertEquals(1, breaksAt(s).size)
    }

    @Test fun aFlaggedPointLeavingTheWindowTakesItsFlagWithIt() {
        val packets = steady(1, 20) + (22_000L to 2000.0) + steady(23, 60)
        assertEquals(listOf(22_500.0), breaksAt(last(packets, 40_000)))
        val s = last(packets, 54_000)
        assertTrue("22.5 s is out of the window", s.traceT.none { it <= 23_000 })
        assertTrue(s.traceBreak.none { it })
    }

    @Test fun theBeatBeforeAFlaggedPointIsKeptAsABridgeAnchorUntilTheFlaggedPointLeaves() {
        val packets = steady(1, 10) + steady(16, 60)
        val early = last(packets, 36_000)
        val flagged = breaksAt(early).single()
        val before = early.traceT.last { it < flagged }
        val beforeHr = early.traceHr[early.traceT.indexOfFirst { it == before }]
        assertTrue("still in the trace: no anchor needed", early.traceLeadT.isNaN() && early.traceLeadHr.isNaN())
        val s = last(packets, 41_000)
        assertTrue("the beat has left the trace", s.traceT.none { it <= before })
        assertEquals(flagged, s.traceT.first(), 0.0)
        assertEquals(before, s.traceLeadT, 0.0)
        assertEquals(beforeHr, s.traceLeadHr, 0.0)
        val gone = last(packets, 55_000)
        assertTrue("the flagged point has left too", gone.traceT.none { it <= flagged })
        assertTrue(gone.traceLeadT.isNaN() && gone.traceLeadHr.isNaN())
    }

    @Test fun theBridgeAnchorHandsOverToTheNextBreakWhenTheFirstFlaggedPointLeaves() {
        // good, rejected, good, rejected, good: two flagged points in a row, each a break of its own
        val packets = steady(1, 10) + (12_000L to 2000.0) + (13_000L to 1000.0) + (15_000L to 2000.0) + steady(16, 70)
        val early = last(packets, 36_000)
        val (f1, f2) = breaksAt(early).also { assertEquals(2, it.size) }
        val q = early.traceT.last { it < f1 }
        val f1Hr = early.traceHr[early.traceT.indexOfFirst { it == f1 }]
        val s1 = last(packets, 41_000)
        assertEquals(f1, s1.traceT.first(), 0.0)
        assertEquals(q, s1.traceLeadT, 0.0)
        val s2 = last(packets, 45_000)
        assertEquals(f2, s2.traceT.first(), 0.0)
        assertEquals(f1, s2.traceLeadT, 0.0)
        assertEquals(f1Hr, s2.traceLeadHr, 0.0)
    }

    @Test fun contiguousBeatsLeaveNoBridgeAnchor() {
        val s = last(steady(1, 60), 55_000)
        assertTrue(s.traceLeadT.isNaN() && s.traceLeadHr.isNaN())
    }
}
