package com.hrvballoon.core

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Beats that arrive while the signal is LOST are never usable, whatever the state when the filter classifies them. */
class SessionEngineLossTest {
    private class Out(val summary: Summary, val states: Map<Long, UiState>) {
        val usable get() = summary.beats - Math.round(summary.rejectedPct!! * summary.beats / 100).toInt()
        fun traceBetween(fromMs: Double, toMs: Double) = states.values.flatMap { it.traceT.toList() }.filter { it > fromMs && it < toMs }
    }

    /** One packet per entry: arrival ms, RR ms (one or several beats), contact. Ticks at every arrival and 500 ms later; [link] events by time. */
    private fun run(packets: List<Triple<Long, List<Double>, Contact>>, endMs: Long, link: Map<Long, Boolean> = emptyMap()): Out {
        val engine = SessionEngine(SessionConfig(5.5, 0.4, null, 0.0, 15.0, true, false), SessionCsvWriter(ByteArrayOutputStream()))
        val states = LinkedHashMap<Long, UiState>()
        var t = 0L
        var i = 0
        while (t <= endMs) {
            link[t]?.let { engine.onLink(it, t) }
            while (i < packets.size && packets[i].first <= t) {
                val (at, rrs, contact) = packets[i++]
                engine.onPacket(at, HrsPacket(60, contact, IntArray(rrs.size) { Math.round(rrs[it] * 1.024).toInt() }))
            }
            states[t] = engine.tick(t)
            t += 500
        }
        return Out(engine.stop(t), states)
    }

    private fun steady(fromS: Int, toS: Int, contact: (Int) -> Contact = { Contact.DETECTED }) =
        (fromS..toS).map { Triple(it * 1000L, listOf(1000.0), contact(it)) }

    @Test fun beatsThatArriveWithoutContactAreNeverUsable() {
        val r = run(steady(1, 40) { if (it in 10..19) Contact.NOT_DETECTED else Contact.DETECTED }, 41_000)
        assertEquals(40, r.summary.beats)
        // beats 10..19 arrived without contact; 20..22 arrived before the loss ended (beat 20, accepted at beat 22's arrival, ends it)
        assertEquals(27, r.usable)
        assertTrue(r.traceBetween(8_000.0, 20_400.0).isEmpty())
    }

    @Test fun contactBackDoesNotEndTheLossUntilABeatThatArrivedWithContactIsAccepted() {
        val r = run(steady(1, 40) { if (it in 10..19) Contact.NOT_DETECTED else Contact.DETECTED }, 41_000)
        assertEquals(Signal.LOST, r.states.getValue(21_000).signal)
        assertEquals(Signal.OK, r.states.getValue(23_000).signal)
    }

    @Test fun recoveryEvidenceMustHaveArrivedWithLinkAndContact() {
        val m = SignalMonitor(0)
        assertEquals(Signal.LOST, m.onNotification(100, Contact.NOT_DETECTED, true))
        assertEquals(null, m.onNotification(200, Contact.DETECTED, true))
        assertEquals(null, m.onClassified(true, 300, arrivedOk = false))
        assertEquals(Signal.OK, m.onClassified(true, 400, arrivedOk = true))
    }

    @Test fun aStrapWithoutAContactFlagCountsEveryCleanBeat() {
        val r = run(steady(1, 40) { Contact.NOT_SUPPORTED }, 41_000)
        assertEquals(40, r.summary.beats)
        assertEquals(0.0, r.summary.rejectedPct!!, 0.0)
        assertTrue(r.states.values.all { it.signal == Signal.OK })
    }

    @Test fun beatsThatArriveAfterARejectRunLossAreNotUsable() {
        val junk = (1..8).map { Triple(10_000L + it * 250, listOf(250.0), Contact.DETECTED) }
        val r = run(steady(1, 10) + junk + steady(13, 30), 31_000)
        assertTrue(r.states.values.any { it.signal == Signal.LOST && it.lostReason == LostReason.REJECTS })
        assertTrue(r.traceBetween(12_000.0, 15_000.0).isEmpty())
        assertFalse(r.traceBetween(15_000.0, 16_000.0).isEmpty())
    }

    @Test fun beatsThatArriveWhileTheLinkIsDownAreNotUsable() {
        val r = run(steady(1, 40), 41_000, link = mapOf(10_500L to false, 15_000L to true))
        assertEquals(Signal.LOST, r.states.getValue(15_500).signal)
        assertTrue(r.traceBetween(8_000.0, 17_400.0).isEmpty())
    }

    @Test fun beatsFlushedAtASecondLossThatArrivedDuringTheFirstAreNotUsable() {
        val r = run(steady(1, 30) { if (it in 10..13 || it >= 17) Contact.NOT_DETECTED else Contact.DETECTED }, 31_000)
        assertEquals(9, r.usable) // beats 1..9 only
    }

    @Test fun beatsOfOnePacketPushedAfterItsOwnRejectRunLossAreNotUsable() {
        // one packet: 5 beats under 300 ms (rejected), then 4 of 800 ms. The 5th reject is classified while beat 7 is
        // pushed and ends in LOST; beats 8 and 9 of the same packet are pushed after it and must never be usable.
        val packet = Triple(13_700L, List(5) { 100.0 } + List(4) { 800.0 }, Contact.DETECTED)
        val r = run(steady(1, 10) + packet + steady(14, 40).map { Triple(it.first + 700, it.second, it.third) }, 42_000)
        assertTrue(r.states.values.any { it.signal == Signal.LOST && it.lostReason == LostReason.REJECTS })
        assertTrue("beats 8 and 9 were pushed after the loss", r.traceBetween(12_000.0, 14_000.0).isEmpty())
        assertTrue("the signal came back", r.traceBetween(14_000.0, 20_000.0).isNotEmpty())
        assertEquals(r.summary.beats - 8, r.usable) // beats 1..5 junk, 8 and 9 stamped LOST, 10 arrived while LOST
    }
}
