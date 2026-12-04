package com.hrvballoon

import com.hrvballoon.core.TrendPeriod

/** Key-value store behind [Settings]; [AndroidPrefs] on the phone, a map in tests. */
interface Prefs {
    fun getInt(key: String, def: Int): Int
    fun getBoolean(key: String, def: Boolean): Boolean
    fun getString(key: String, def: String?): String?
    fun put(key: String, value: Any?)
}

class Settings(private val p: Prefs) {

    var rateTenths: Int
        get() = p.getInt("rateTenths", 55)
        set(v) = p.put("rateTenths", v)

    var inhale5050: Boolean
        get() = p.getBoolean("inhale5050", true)
        set(v) = p.put("inhale5050", v)

    var vibrate: Boolean
        get() = p.getBoolean("vibrate", true)
        set(v) = p.put("vibrate", v)

    /** Peak-to-trough HR (bpm) below which the balloon stays on the ground. */
    var floorBpm: Int
        get() = p.getInt("floorBpm", 1)
        set(v) = p.put("floorBpm", v)

    var ceilingBpm: Int
        get() = p.getInt("ceilingBpm", 6)
        set(v) = p.put("ceilingBpm", v)

    /** Step the lift threshold, keeping it 0 or more and at least [MIN_GAP] below the sky ceiling. */
    fun stepFloor(delta: Int) { floorBpm = (floorBpm + delta).coerceIn(0, ceilingBpm - MIN_GAP) }

    /** Step the sky ceiling, keeping it at most 40 and at least [MIN_GAP] above the lift threshold. */
    fun stepCeiling(delta: Int) { ceilingBpm = (ceilingBpm + delta).coerceIn(floorBpm + MIN_GAP, 40) }

    /** Seed of the main [com.hrvballoon.ui.PixelScene]; 7 is the scene of all earlier versions. */
    var sceneSeed: Int
        get() = p.getInt("sceneSeed", 7)
        set(v) = p.put("sceneSeed", v)

    /** Step the scene seed, keeping it within [SCENE_SEEDS]. */
    fun stepScene(delta: Int) { sceneSeed = (sceneSeed + delta).coerceIn(SCENE_SEEDS) }

    /** Balloon smoothing time constant, tenths of a second. */
    var responseTenths: Int
        get() = p.getInt("responseTenths", 10)
        set(v) = p.put("responseTenths", v)

    val responseMs get() = responseTenths * 100.0

    /** Multiply lift by the rhythm (sinusoidality) credit. */
    var shapeGate: Boolean
        get() = p.getBoolean("shapeGate", true)
        set(v) = p.put("shapeGate", v)

    /** Last converged resonance-search result, tenths of a breath/min; 0 = none. Kept so "Not now" isn't final. */
    var lastRfTenths: Int
        get() = p.getInt("lastRfTenths", 0)
        set(v) = p.put("lastRfTenths", v)

    /** [lastRfTenths] is the answer of a search that found no clear peak, near its start (height estimate or own rate), not a measured resonance. */
    var lastRfNoPeak: Boolean
        get() = p.getBoolean("lastRfNoPeak", false)
        set(v) = p.put("lastRfNoPeak", v)

    /** One-shot: the next session searches for the resonance rate instead of training at a fixed one. */
    var rfSearch: Boolean
        get() = p.getBoolean("rfSearch", false)
        set(v) = p.put("rfSearch", v)

    /** Write the per-beat CSV to Download/HRV. Off by default; the session history is kept regardless. */
    var saveCsv: Boolean
        get() = p.getBoolean("saveCsv", false)
        set(v) = p.put("saveCsv", v)

    /** The TREND page's last period; an unknown or missing value reads as 30 days. */
    var trendPeriod: TrendPeriod
        get() = TrendPeriod.values().firstOrNull { it.name == p.getString("trendPeriod", null) } ?: TrendPeriod.D30
        set(v) = p.put("trendPeriod", v.name)

    var lifetimeStars: Int
        get() = p.getInt("lifetimeStars", 0)
        set(v) = p.put("lifetimeStars", v)

    var deviceAddress: String?
        get() = p.getString("deviceAddress", null)
        set(v) = p.put("deviceAddress", v)

    var deviceName: String?
        get() = p.getString("deviceName", null)
        set(v) = p.put("deviceName", v)

    val rateBpm get() = rateTenths / 10.0
    val inhaleFraction get() = if (inhale5050) 0.5 else 0.4

    /** Training sessions are a fixed 15 minutes, short enough to do daily. */
    val durationMs = 15 * 60_000L
    val durationLabel = "15"

    /** A resonance search gets 18: room to finish its pairs of probes near 4.5 /min, where nine breaths take two minutes. */
    val searchDurationMs = 18 * 60_000L
    val searchDurationLabel = "18"

    fun lengthMs(search: Boolean) = if (search) searchDurationMs else durationMs
    fun lengthLabel(search: Boolean) = if (search) searchDurationLabel else durationLabel

    companion object {
        val SCENE_SEEDS = 1..99
        private const val MIN_GAP = 5
    }
}
