package com.hrvballoon.core

import java.io.OutputStream
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything a session needs from the settings, read once at Start. */
class SessionSetup(
    val userRateBpm: Double, val estimateBpm: Double?, val inhaleFraction: Double,
    val lengthMs: Long, val lengthLabel: String, val floorBpm: Double, val ceilingBpm: Double,
    val shapeGate: Boolean, val search: Boolean,
    val appVersion: String, val deviceAddress: String, val deviceName: String?,
) {
    /** A search starts at its height estimate, with the tighter start spread, when it has one. */
    fun config() = SessionConfig(
        estimateBpm ?: userRateBpm, inhaleFraction, lengthMs, floorBpm, ceilingBpm, shapeGate, search,
        if (estimateBpm != null) RfSearch.START_SD_ESTIMATE else RfSearch.START_SD_NONE,
    )
}

class StopResult(val outcome: SessionOutcome, val saved: Boolean, val csvFailed: Boolean, val csvName: String)

/** The session's life: start, packets, leaving and returning, stop, and the history rows written along the way. */
class SessionController(
    private val clock: () -> Long,
    private val wallClock: () -> Long,
    private val checkpoint: (SessionRecord) -> Boolean,
) {
    private var engine: SessionEngine? = null
    private var csv: SessionCsvWriter? = null
    private var csvName = ""
    private var search = false
    private var estimate: Double? = null
    private var startElapsed = 0L

    val running get() = engine != null
    val pacer get() = engine?.pacer

    /** Kept after stop: the landing opens this session's card. */
    var startWall = 0L
        private set

    /** This session's length, fixed at its start. */
    var lengthMs = 15 * 60_000L
        private set

    var leftAtMs = 0L
        private set

    /** From [leave] until [back] or [stop]. */
    private var away = false

    /** Left for [GRACE_MS] or more: a timer posted at the leaving does not run in deep sleep, so the caller checks this on return. */
    fun overdue() = away && now() - leftAtMs >= GRACE_MS

    fun now() = clock() - startElapsed

    /** A frame clock reading as session time. */
    fun at(elapsedMs: Long) = elapsedMs - startElapsed

    /** False when a session is already running; nothing changes then. */
    fun start(setup: SessionSetup, out: OutputStream, csvName: String, startedAt: OffsetDateTime): Boolean {
        if (running) return false
        search = setup.search
        lengthMs = setup.lengthMs
        this.csvName = csvName
        val config = setup.config()
        val writer = SessionCsvWriter(out)
        csv = writer
        writer.writeHeader(
            SessionMeta(
                setup.appVersion, setup.deviceAddress, setup.deviceName, startedAt.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                config.rateBpm, setup.inhaleFraction, setup.lengthLabel, setup.floorBpm, setup.ceilingBpm,
                setup.estimateBpm,
            ),
        )
        startElapsed = clock()
        startWall = wallClock()
        engine = SessionEngine(config, writer)
        estimate = setup.estimateBpm
        return true
    }

    fun onPacket(elapsedMs: Long, packet: HrsPacket) {
        if (elapsedMs >= startElapsed) engine?.onPacket(elapsedMs - startElapsed, packet)   // captured while the CSV was opening: before t = 0
    }

    fun onLink(connected: Boolean) { engine?.onLink(connected, now()) }

    fun onStar() { engine?.onStar(now()) }

    fun tick(): UiState? = engine?.tick(now())

    /** Leaving the app: pause and keep a provisional row. True when the caller should post the grace stop. */
    fun leave(rateBpm: Double): Boolean {
        val e = engine ?: return false
        leftAtMs = now()
        away = true
        e.pause(leftAtMs)
        save(e, e.snapshot(leftAtMs), leftAtMs, rateBpm)   // kept if the app is swiped away or killed before the session ends
        return true
    }

    fun back() {
        away = false
        engine?.resume(now())
    }

    /** The final row, replacing the provisional one. Null when idle. */
    fun stop(rateBpm: Double, endAtMs: Long = now()): StopResult? {
        val e = engine ?: return null
        away = false
        val end = minOf(endAtMs, lengthMs)   // the timer fires a frame late
        val (outcome, saved) = save(e, e.stop(end), end, rateBpm)
        engine = null
        return StopResult(outcome, saved, csv?.failed == true, csvName)
    }

    /**
     * Writes the session's history row as it stands at [endAtMs]: on leaving the app, so that a session survives the app
     * being swiped away or killed, and at the end, when the later row replaces the earlier one
     * (SessionHistory.parse). Returns the outcome and whether the row was written.
     */
    private fun save(e: SessionEngine, summary: Summary, endAtMs: Long, currentRate: Double): Pair<SessionOutcome, Boolean> {
        val finalRate = e.pacer.rateAt(endAtMs.toDouble())   // exclude any change still waiting for the next inhale
        val outcome = sessionOutcome(search, finalRate, currentRate, summary.rfBest, summary.rfConverged, summary.rfNoPeak, summary.rfProbes)
        val record = SessionRecord.of(startWall, summary, outcome, search, estimate)
        return outcome to checkpoint(record)
    }

    companion object {
        /** A session left this long ends. */
        const val GRACE_MS = 60_000L

        fun csvName(at: OffsetDateTime) = "hrv_" + at.format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT)) + ".csv"
    }
}
