package com.hrvballoon.ui

import com.hrvballoon.core.HrKalman
import com.hrvballoon.core.SessionRecord
import com.hrvballoon.core.TrendPeriod
import com.hrvballoon.core.TrendPoint
import com.hrvballoon.core.coherenceTrend
import com.hrvballoon.core.rankSessions
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.cos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every scene the app draws renders without an exception at any logical size; parts that cannot fit are skipped. */
class SmallSizesTest {
    private val widths = listOf(160, 200, 319)
    private val heights = listOf(40, 56, 72, 96, 120, 160, 284, 400)
    private val period = 60_000 / 5.5
    private val lost = listOf("LOST LINK", "RECONNECTING", "CHECK STRAP", "REJECTS")

    private fun hud(lostLines: List<String> = emptyList()) = Hud.session(TestText.scene, Palette.DOT_GREEN, "", 68, 5.5, "07:30", lostLines)

    private fun session(withTrace: Boolean, lostLines: List<String> = emptyList()): SceneState {
        val t = DoubleArray(34) { 450_000 - 32_600.0 + it * 900 }
        val hr = DoubleArray(t.size) { 66.0 + 6 * cos(2 * PI * (t[it] / period - 0.4)) }
        val k = HrKalman()
        for (i in t.indices) k.update(t[i], t[i] / period, hr[i])
        val f = k.forecast()!!
        return SceneState(
            0.82, true, 0.7, true, true, false, 12_345, stars = 24, falling = listOf(11_900),
            traceT = if (withTrace) t else DoubleArray(0), traceHr = if (withTrace) hr else DoubleArray(0), traceNowMs = 450_000,
            pacerPeriodMs = period, inhaleFraction = 0.5, progress = 0.5, forecast = { x -> f.at(x / period) }, hud = hud(lostLines),
        )
    }

    private fun idle() = SceneState(0.0, false, 0.0, true, false, false, 5_000, hud = Hud(Palette.DOT_AMBER, "READY", "15:00"))

    private fun records() = rankSessions((0 until 6).map { SessionRecord(1_761_897_000_000 - it * 86_400_000L, 900_000, 5.5, 12.0 - it, 0.8, 20 + it, 64.0, 0.6, 880_000, 46.0, 58.0, 965) })

    private fun trendOf(r: SessionRecord): com.hrvballoon.core.Trend {
        val pts = (0 until 7).map { TrendPoint(r.startMs - (6 - it) * 86_400_000L, 900_000, 2.0 + it * 0.3) }
        return coherenceTrend(pts, r.startMs, ZoneOffset.UTC, TrendPeriod.D7)
    }

    private val scenes: Map<String, (Int, Int) -> Unit> = mapOf(
        "idle" to { w, h -> PixelScene(w, h).render(idle()) },
        "session" to { w, h -> PixelScene(w, h).render(session(true)) },
        "sessionNoTrace" to { w, h -> PixelScene(w, h).render(session(false)) },
        "sessionLostPlate" to { w, h -> PixelScene(w, h).render(session(true, lost).copy(frozen = true)) },
        "landing" to { w, h ->
            val s = PixelScene(w, h)
            for (i in 0 until 12) s.render(idle().copy(height01 = 0.14 - 0.012 * i, running = true, stars = 40, timeMs = 5_000L + i * 200))
        },
        "comfort" to { w, h ->
            val s = PixelScene(w, h)
            for (i in 0 until 600) {
                s.render(idle().copy(stars = 150, comfort = true, timeMs = 5_000L + i * 2_000))
                for (seat in s.seats) assertTrue("seat $seat at ${w}x$h", seat - 3 >= 0 && seat + 2 < w - 11)
            }
        },
        "ranks" to { w, h -> RankScene(w, h, TestText.scene, zone = ZoneOffset.UTC).render(records(), 1, 5_000) },
        "ranksEmpty" to { w, h -> RankScene(w, h, TestText.scene, zone = ZoneOffset.UTC).render(emptyList(), -1, 5_000) },
        "result" to { w, h ->
            val r = records()
            RankScene(w, h, TestText.scene, zone = ZoneOffset.UTC).renderResult(r[1].let { it }, 2, r.size, r[0], 5_000, 212, week = trendOf(r[1]))
        },
        "trend" to { w, h -> RankScene(w, h, TestText.scene, zone = ZoneOffset.UTC).renderTrend(trendOf(records()[1]), TrendPeriod.D7, 5_000) },
    )

    @Test fun everySceneRendersAtEverySize() {
        val failures = ArrayList<String>()
        for ((name, draw) in scenes) for (w in widths) for (h in heights) {
            try { draw(w, h) } catch (e: Exception) { failures += "$name ${w}x$h: ${e.javaClass.simpleName} ${e.message}" }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun theTracePanelIsSkippedOnlyWhereItCannotBeDrawn() {
        fun ink(h: Int) = PixelScene(160, h).render(session(true)).count { it == Palette.TRACE }
        assertEquals("h=75 draws no panel", 0, ink(75))
        assertTrue("h=76 draws the panel as 2.15 did", ink(76) > 0)
    }
}
