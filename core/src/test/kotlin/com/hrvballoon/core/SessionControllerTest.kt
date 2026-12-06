package com.hrvballoon.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.OffsetDateTime
import java.time.ZoneOffset

class SessionControllerTest {
    private var elapsed = 10_000L
    private val saved = ArrayList<SessionRecord>()
    private var saveOk = true
    private val out = ByteArrayOutputStream()
    private val c = SessionController({ elapsed }, { 1_700_000_000_000L + elapsed }) { saved += it; saveOk }
    private val at = OffsetDateTime.of(2026, 12, 6, 7, 8, 9, 0, ZoneOffset.ofHours(8))

    private fun setup(estimate: Double? = null, search: Boolean = false) = SessionSetup(
        userRateBpm = 5.5, estimateBpm = estimate, inhaleFraction = 0.4, lengthMs = 300_000, lengthLabel = "5",
        floorBpm = 0.0, ceilingBpm = 15.0, shapeGate = true, search = search,
        appVersion = "9.9", deviceAddress = "AA:BB", deviceName = "strap",
    )

    private fun start(s: SessionSetup = setup(), stream: OutputStream = out) = c.start(s, stream, "x.csv", at)

    private fun packet() = HrsPacket(60, Contact.DETECTED, intArrayOf(1024))

    private fun beatRows() = out.toString("UTF-8").lines().filter { it.startsWith("beat,") }

    @Test fun csvNameIsTheStartTimestamp() {
        assertEquals("hrv_20261206_070809.csv", SessionController.csvName(at))
    }

    @Test fun configStartsAtTheEstimateWithTheTighterSd() {
        val cfg = setup(estimate = 6.1, search = true).config()
        assertEquals(6.1, cfg.rateBpm, 0.0)
        assertEquals(RfSearch.START_SD_ESTIMATE, cfg.rfStartSd, 0.0)
        assertTrue(cfg.rfSearch)
        assertEquals(300_000L, cfg.durationMs)
        assertEquals(0.4, cfg.inhaleFraction, 0.0)
        assertEquals(0.0, cfg.floorBpm, 0.0)
        assertEquals(15.0, cfg.ceilingBpm, 0.0)
        assertTrue(cfg.shapeGate)
    }

    @Test fun configWithoutAnEstimateUsesTheUserRate() {
        val cfg = setup().config()
        assertEquals(5.5, cfg.rateBpm, 0.0)
        assertEquals(RfSearch.START_SD_NONE, cfg.rfStartSd, 0.0)
        assertFalse(cfg.rfSearch)
    }

    @Test fun startOpensTheSessionAndWritesTheHeader() {
        assertFalse(c.running)
        assertTrue(start(setup(estimate = 6.1, search = true)))
        assertTrue(c.running)
        assertNotNull(c.pacer)
        assertEquals(300_000L, c.lengthMs)
        elapsed += 2_500
        assertEquals(2_500L, c.now())
        assertEquals(1_000L, c.at(elapsed - 1_500))
        val header = out.toString("UTF-8")
        assertTrue(header.contains("# app_version=9.9"))
        assertTrue(header.contains("# duration=5"))
        assertTrue(header.contains("# start=2026-12-06T07:08:09+08:00"))
        assertTrue(header.contains("# rf_estimate_bpm=6.1"))
        assertTrue(header.contains("# rate_bpm=6.1\n"))   // the search's start, not the user's 5.5
        assertTrue(header.contains("# device_address=AA:BB\n"))
        assertTrue(header.contains("# device_name=strap\n"))
        assertTrue(header.contains("# inhale_fraction=0.40\n"))
        assertTrue(header.contains("# floor_bpm=0.0\n"))
        assertTrue(header.contains("# ceiling_bpm=15.0\n"))
    }

    @Test fun theHeaderRateIsTheUserRateWithoutAnEstimate() {
        start()
        val header = out.toString("UTF-8")
        assertTrue(header.contains("# rate_bpm=5.5\n"))
        assertFalse(header.contains("rf_estimate_bpm"))
    }

    @Test fun aSecondStartChangesNothing() {
        start()
        val first = c.startWall
        elapsed += 1_000
        val other = ByteArrayOutputStream()
        assertFalse(start(setup(search = true), other))
        assertEquals(0, other.size())
        assertEquals(first, c.startWall)
        assertEquals(1_000L, c.now())
    }

    @Test fun aRejectedSecondStartLeavesATrainingRecord() {
        start()
        assertFalse(start(setup(estimate = 6.1, search = true), ByteArrayOutputStream()))
        c.stop(5.5)
        assertEquals(SessionRecord.KIND_TRAINING, saved.last().kind)
        assertNull(saved.last().rfEstimateBpm)
    }

    @Test fun startWallIsTheWallClockAtStartAndEveryRowCarriesIt() {
        start()
        assertEquals(1_700_000_000_000L + 10_000L, c.startWall)
        elapsed += 20_000
        c.leave(5.5)
        c.stop(5.5)
        assertEquals(listOf(c.startWall, c.startWall), saved.map { it.startMs })
    }

    @Test fun theSavedOutcomeIsThePacersRateNotTheRateAtStop() {
        start()
        c.stop(7.0)
        assertEquals(5.5, saved.last().rateBpm, 0.0)
        assertEquals(SessionRecord.KIND_TRAINING, saved.last().kind)
    }

    @Test fun anUnfinishedSearchSavesAsIncompleteAtItsStartRate() {
        start(setup(estimate = 6.1, search = true))
        c.stop(7.0)
        assertEquals(SessionRecord.KIND_RF_INCOMPLETE, saved.last().kind)
        assertEquals(6.1, saved.last().rateBpm, 0.0)   // the estimate it started at, not the user rate 5.5 or the stop rate
    }

    @Test fun packetTimeIsSessionTime() {
        start()
        c.onPacket(elapsed, packet())
        c.onPacket(elapsed + 500, packet())
        c.stop(5.5)
        assertEquals(listOf(0.0, 500.0), beatRows().map { it.split(",")[2].toDouble() })
    }

    @Test fun aPacketBeforeTimeZeroNeverReachesTheEngine() {
        start()
        c.onPacket(elapsed - 1, packet())
        c.onPacket(elapsed + 500, packet())
        c.stop(5.5)
        val rows = beatRows()
        assertTrue(rows.isNotEmpty())
        assertTrue(rows.none { it.split(",")[2].toLong() < 0 })
    }

    @Test fun leaveWritesAProvisionalRecordAndRemembersWhen() {
        start()
        elapsed += 20_000
        assertTrue(c.leave(5.5))
        assertEquals(20_000L, c.leftAtMs)
        assertEquals(1, saved.size)
        assertEquals(c.startWall, saved[0].startMs)
        assertEquals(20_000L, saved[0].durationMs)
        assertTrue(c.running)
    }

    @Test fun leaveWhenIdleDoesNothing() {
        assertFalse(c.leave(5.5))
        assertTrue(saved.isEmpty())
    }

    @Test fun stopWritesTheFinalRecordAndKeepsStartWall() {
        start()
        elapsed += 30_000
        val wall = c.startWall
        val r = c.stop(5.5)!!
        assertTrue(r.saved)
        assertFalse(r.csvFailed)
        assertEquals("x.csv", r.csvName)
        assertFalse(c.running)
        assertEquals(wall, c.startWall)
        assertEquals(1, saved.size)
        assertEquals(30_000L, saved[0].durationMs)
        assertNull(c.stop(5.5))
        assertEquals(1, saved.size)
    }

    @Test fun savedMirrorsTheCheckpoint() {
        start()
        saveOk = false
        assertFalse(c.stop(5.5)!!.saved)
    }

    @Test fun aSessionLeftForAMinuteIsOverdue() {
        start()
        elapsed += 5_000
        c.leave(5.5)
        elapsed += SessionController.GRACE_MS - 1
        assertFalse(c.overdue())
        elapsed += 1
        assertTrue(c.overdue())
    }

    @Test fun backAndStopClearOverdue() {
        start()
        c.leave(5.5)
        elapsed += SessionController.GRACE_MS
        c.back()
        assertFalse(c.overdue())
        c.leave(5.5)
        elapsed += SessionController.GRACE_MS
        assertTrue(c.overdue())
        c.stop(5.5)
        assertFalse(c.overdue())
    }

    @Test fun theGraceIsOneMinute() {
        assertEquals(60_000L, SessionController.GRACE_MS)   // README: "After a minute away the session ends."
    }

    @Test fun notOverdueWhenIdleOrNeverLeft() {
        assertFalse(c.overdue())
        start()
        elapsed += SessionController.GRACE_MS * 2
        assertFalse(c.overdue())
    }

    @Test fun theStoredDurationNeverExceedsTheSessionLength() {
        start()
        elapsed += 300_250   // the timer fires a frame or so late
        c.stop(5.5)
        assertEquals(300_000L, saved.last().durationMs)
    }

    @Test fun theGraceStopEndsAtTheMomentOfLeaving() {
        start()
        elapsed += 20_000
        c.leave(5.5)
        elapsed += 60_000
        c.stop(5.5, c.leftAtMs)
        assertEquals(20_000L, saved.last().durationMs)
    }

    @Test fun aSearchRecordCarriesTheEstimateAndTrainingDoesNot() {
        start(setup(estimate = 6.1, search = true))
        c.stop(5.5)
        assertEquals(6.1, saved.last().rfEstimateBpm!!, 0.0)
        start(setup(estimate = 6.1, search = false))
        c.stop(5.5)
        assertNull(saved.last().rfEstimateBpm)
    }

    @Test fun aFailingStreamIsReportedAtStop() {
        val broken = object : OutputStream() { override fun write(b: Int) { throw IOException("full") } }
        assertTrue(start(stream = broken))
        assertTrue(c.running)
        assertTrue(c.stop(5.5)!!.csvFailed)
    }

    /** One beat a second for [n] seconds; returns nothing, moves the clock. */
    private fun beats(n: Int) = repeat(n) { elapsed += 1_000; c.onPacket(elapsed, packet()) }

    private fun finalBeats(returns: Boolean): Int {
        start()
        beats(10)
        c.leave(5.5)
        beats(10)   // away: paused beats never enter the summary
        if (returns) c.back()
        beats(10)
        c.stop(5.5)
        return saved.last().beats
    }

    @Test fun backMakesTheSessionCountAgain() {
        val awayForGood = finalBeats(returns = false)
        val returned = finalBeats(returns = true)
        assertEquals(10, awayForGood)
        assertEquals(20, returned)
        assertTrue(out.toString("UTF-8").lines().contains("event,20000.0,,,,,,,,,resume"))   // at session time
    }

    @Test fun aStarReachesTheEngineAtSessionTime() {
        start()
        elapsed += 5_000
        c.onStar()
        c.onStar()
        c.stop(5.5)
        assertEquals(2, saved.last().stars)
        assertEquals(2, out.toString("UTF-8").lines().count { it == "event,5000.0,,,,,,,,,star" })
    }

    @Test fun tickIsNullWhenIdleAndCarriesSessionTimeWhileRunning() {
        assertNull(c.tick())
        start()
        elapsed += 2_500
        assertEquals(2_500L, c.tick()!!.tMs)
        c.stop(5.5)
        assertNull(c.tick())
    }

    @Test fun aLinkLossReachesTheSignal() {
        start()
        elapsed += 1_000
        assertEquals(Signal.OK, c.tick()!!.signal)
        c.onLink(false)
        assertTrue(out.toString("UTF-8").lines().contains("event,1000.0,,,,,,,,,disconnect"))
        val ui = c.tick()!!
        assertEquals(Signal.LOST, ui.signal)
        assertEquals(LostReason.LINK, ui.lostReason)
    }
}
