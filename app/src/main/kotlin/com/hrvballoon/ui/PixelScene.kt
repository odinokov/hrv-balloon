package com.hrvballoon.ui

import com.hrvballoon.core.TRACE_MS
import com.hrvballoon.ui.Palette.CLOUD_FAR
import com.hrvballoon.ui.Palette.CLOUD_FAR_SHADE
import com.hrvballoon.ui.Palette.CLOUD_NEAR
import com.hrvballoon.ui.Palette.CLOUD_SHADE
import com.hrvballoon.ui.Palette.CLOUD_SUNLIT
import com.hrvballoon.ui.Palette.CLOUD_WHITE
import com.hrvballoon.ui.Palette.CORAL
import com.hrvballoon.ui.Palette.CORAL_DARK
import com.hrvballoon.ui.Palette.CORAL_LIGHT
import com.hrvballoon.ui.Palette.CREAM
import com.hrvballoon.ui.Palette.CREAM_DARK
import com.hrvballoon.ui.Palette.CREAM_LIGHT
import com.hrvballoon.ui.Palette.DARK
import com.hrvballoon.ui.Palette.FLAME_A
import com.hrvballoon.ui.Palette.FLAME_B
import com.hrvballoon.ui.Palette.FLOWERS
import com.hrvballoon.ui.Palette.FLOWER_HEART
import com.hrvballoon.ui.Palette.GRASS_LIGHT
import com.hrvballoon.ui.Palette.GROUND
import com.hrvballoon.ui.Palette.GROUND_DARK
import com.hrvballoon.ui.Palette.GROUND_DOT
import com.hrvballoon.ui.Palette.HILL_FAR
import com.hrvballoon.ui.Palette.HILL_FAR_CREST
import com.hrvballoon.ui.Palette.HILL_MID
import com.hrvballoon.ui.Palette.HILL_MID_CREST
import com.hrvballoon.ui.Palette.HUD_TEXT
import com.hrvballoon.ui.Palette.LOST_TEXT
import com.hrvballoon.ui.Palette.PACER_BG
import com.hrvballoon.ui.Palette.PACER_FRAME
import com.hrvballoon.ui.Palette.PACER_IN
import com.hrvballoon.ui.Palette.PACER_OUT
import com.hrvballoon.ui.Palette.PANEL
import com.hrvballoon.ui.Palette.PANEL_EDGE
import com.hrvballoon.ui.Palette.PANEL_INHALE
import com.hrvballoon.ui.Palette.PHASES
import com.hrvballoon.ui.Palette.PLATE
import com.hrvballoon.ui.Palette.SHADOW
import com.hrvballoon.ui.Palette.SKY_RAMP
import com.hrvballoon.ui.Palette.STAR
import com.hrvballoon.ui.Palette.STAR_DARK
import com.hrvballoon.ui.Palette.STAR_SKY
import com.hrvballoon.ui.Palette.STAR_SKY_DIM
import com.hrvballoon.ui.Palette.SUN
import com.hrvballoon.ui.Palette.SUN_GLOW
import com.hrvballoon.ui.Palette.SUN_LOW
import com.hrvballoon.ui.Palette.SUN_LOW_RIM
import com.hrvballoon.ui.Palette.SUN_RIM
import com.hrvballoon.ui.Palette.TRACE
import com.hrvballoon.ui.Palette.TRACE_DIM
import com.hrvballoon.ui.Palette.WHITE
import com.hrvballoon.ui.Palette.WICKER_A
import com.hrvballoon.ui.Palette.WICKER_B
import com.hrvballoon.ui.Palette.dusk
import com.hrvballoon.ui.Palette.grey
import java.util.Locale
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * [falling] holds the spawn times (scene clock) of stars still tumbling down; [stars] is the collected count.
 * The HR trace is in session time: [traceT]/[traceHr] beats, [traceBreak] flags a point that has a beat missing before it (the
 * line leaves a gap there; a missing or short array reads as no break), [traceNowMs] the right edge, pacer params for the inhale bands.
 */
data class SceneState(
    val height01: Double, val rising: Boolean, val pacerLevel: Double, val inhale: Boolean,
    val running: Boolean, val frozen: Boolean, val timeMs: Long,
    val stars: Int = 0, val falling: List<Long> = emptyList(),
    val traceT: DoubleArray = DoubleArray(0), val traceHr: DoubleArray = DoubleArray(0), val traceNowMs: Long = 0,
    val traceBreak: BooleanArray = BooleanArray(0),
    /** The point before the first trace point, once it has left the window (NaN: none): the left end of a bridge that is still scrolling off. */
    val traceLeadT: Double = Double.NaN, val traceLeadHr: Double = Double.NaN,
    val pacerPeriodMs: Double = 0.0, val inhaleFraction: Double = 0.4, val pacerCycleOffset: Double = 0.0,
    /** Exact pacer phase at a session time, when the rate may have changed within the trace window. */
    val pacerPhaseAt: ((Double) -> Double)? = null,
    /** Text drawn into the scene in the pixel font; null = no HUD (tests, previews). */
    val hud: Hud? = null,
    /** Honour the system's reduced-motion setting: ambient animation stops; only the breath-locked pacer and sway move. */
    val reducedMotion: Boolean = false,
    /** Session progress 0..1: the sun sets and the sky darkens to night over the session; 0 while idle. */
    val progress: Double = 0.0,
    /** Scene-clock timestamp of the last ceiling contact; drives a short envelope squash and recoil. */
    val ceilingHitAtMs: Long? = null,
    /** Projected HR at a session time (display only); bridges the trace line's end to the right edge in dim dashes. */
    val forecast: ((Double) -> Double)? = null,
    /** The basket has stood on the ground long enough: rabbits sit down by it instead of running from it. Never set on the idle screen. */
    val comfort: Boolean = false,
)

/**
 * One status line; session headers include live HR and pacer rate, with loss guidance on its own plate. [timer] is
 * drawn right-aligned on the same line (the countdown in a session, the session length when ready).
 */
class Hud(val dot: Int, val status: String, val timer: String = "", val lost: List<String> = emptyList()) {
    companion object {
        /** One line: "<label> HR <n> [Pace] <rate>/min". The plain running state has no label; with a label the word Pace goes, so the line still fits beside the timer. */
        fun session(text: SceneText, dot: Int, status: String, hrBpm: Int?, rateBpm: Double, timer: String = "", lost: List<String> = emptyList()): Hud {
            val hr = hrBpm?.takeIf { it in 1..999 }?.toString() ?: "--"
            val line = if (status.isEmpty()) String.format(Locale.ROOT, text.hudLine, hr, rateBpm)
            else String.format(Locale.ROOT, text.hudLineStatus, status, hr, rateBpm)
            return Hud(dot, line, timer, lost)
        }
    }
}

/**
 * Software framebuffer scene (~160 px wide), palette-only, no Android types: the View blits it with
 * nearest-neighbour scaling. Static layers (two rolling hill layers, forest, tufted ground) are painted once and
 * kept in [PHASES] dusk tints; the sky, sun, lone stars, clouds, balloon, shadow, rabbits and pacer bar are
 * composited per frame. A session is one sunset: golden hour at 0, night at 1.
 */
class PixelScene(val w: Int, val h: Int, seed: Long = 7) {
    val groundY = (h * 0.80).toInt()

    /** Sky rows reserved above the ceiling; the status band has a fixed height. */
    var topMargin = 6
    /** The landscape layer before the dusk tint: 0 is sky, otherwise ARGB. */
    internal val background = IntArray(w * h)
    private val backgrounds: Array<IntArray>
    private val skyline: IntArray
    private val frame = IntArray(w * h)
    private val balloon = balloonSprite()
    internal val clouds: List<Cloud>
    private val rabbitSeed = seed
    private val rabbits = mutableListOf(Rabbit(Random(seed xor Tuning.Herd.BOLD_SALT), w, shy = false), Rabbit(Random(seed xor Tuning.Herd.SHY_SALT), w, shy = true))
    internal val rabbitCount get() = rabbits.size
    internal var seatedRabbits = 0
        private set
    /** Centres of the seated rabbits, in herd order. */
    internal val seats: List<Int> get() = rabbits.filter { it.seated }.map { it.seatCentre }
    private val stillRabbit = seatStillRabbit(seed)
    internal val skyStars: List<IntArray>
    private val waveOffset = IntArray(w)
    private var phaseK = 0
    private var phaseFrac = 0.0
    private var lastHeight = 1.0
    private var traceCentre = Double.NaN   // bpm at the middle of the trace panel, slowly following the drawn median
    private var traceCentreMs = 0L

    init {
        val rnd = sceneRandom(seed)
        // Sky pixels stay 0 in the background and are painted live (the gradient melts slowly and follows the sunset).
        paintHillLayer(rnd, lift = 0.24, amp = 0.045, body = HILL_FAR, crest = HILL_FAR_CREST)
        paintHillLayer(rnd, lift = 0.14, amp = 0.04, body = HILL_MID, crest = HILL_MID_CREST)
        val ridge = ridge(rnd, h * 0.07, groundY - h * 0.08)
        skipTreeDraws(rnd)
        paintGround(rnd)
        paintFlowers(rnd)
        Forest(w, groundY, sunX, IntArray(w) { ridge[it].roundToInt() }, background, rnd.derive()).paint()   // the forest has its own stream, so clouds and stars stay put
        backgrounds = Array(PHASES) { k -> IntArray(w * h) { i -> if (background[i] == 0 || k == 0) background[i] else dusk(background[i], k) } }
        skyline = IntArray(w) { x -> (0 until h).firstOrNull { background[it * w + x] != 0 } ?: h }
        clouds = List(8) { Cloud.random(rnd, w, groundY, it % 4) }
        skyStars = loneStars(rnd)
    }

    /** The still rabbit: a splitmix64 hash of the seed (not a Random draw: the first draws are near-constant across seeds) picks its x, clear of the balloon column and the pacer bar, and its facing. */
    private fun seatStillRabbit(seed: Long): Rabbit {
        var z = seed - 7046029254386353131L
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        z = z xor (z ushr 31)
        val bx = (w * 0.42).roundToInt()
        val free = (2..w - 17).filter { it + 5 < bx - Tuning.Herd.STILL_GAP_PX || it > bx + Tuning.Herd.STILL_GAP_PX }
        return Rabbit(Random(0), w, shy = false).also { it.sitStill(free[Math.floorMod(z, free.size.toLong()).toInt()], if (z ushr 40 and 1L == 0L) 1 else -1) }
    }

    fun basketBottomY(height01: Double) = groundY - 1 - (height01 * (groundY - 1 - topMargin - balloon.h)).roundToInt()

    /** Returns the scene's reused framebuffer — valid until the next call; copy it if you need to keep it. */
    fun render(s: SceneState): IntArray {
        val ambient = if (s.reducedMotion) 0L else s.timeMs   // clock for everything that isn't the breath
        paintSky(ambient, s.progress)
        if (s.hud != null) topMargin = HUD_MARGIN
        drawSun(s.progress)
        drawSkyStars(ambient, s.progress)
        for (c in clouds) c.draw(this, ambient)
        drawBalloon(s)
        val starX = s.falling.firstOrNull { (s.timeMs - it) in 0 until FALL_MS }?.let { balloonX(it) }
        val descending = s.height01 < lastHeight && s.height01 < Tuning.Flee.BELOW && s.height01 >= Tuning.Comfort.GROUND_ENTER   // the basket is coming down on the meadow, not already sitting on it
        lastHeight = s.height01
        updateRabbitCount(s.stars)
        val restX = (w * 0.42).roundToInt()
        for (r in rabbits) {
            val wasRunning = r.running
            val before = r.x + 4   // the body centre of a running sprite
            r.update(ambient, starX)
            if (s.comfort) { if (wasRunning && r.running) seatIfCrossed(r, before, restX, ambient) }
            else {
                r.release(ambient)
                if (descending) r.fleeFrom(balloonXNow(s), ambient)
            }
            r.draw(this, groundY + 4)
        }
        seatedRabbits = rabbits.count { it.seated }
        if (s.reducedMotion) stillRabbit.draw(this, groundY + 4)   // the clock is 0, so the others stay hidden; one sits instead
        if (s.running) drawTrace(s)
        drawStars(s)
        if (s.frozen) for (i in frame.indices) frame[i] = grey(frame[i])
        if (s.running) drawPacer(s)   // stays in colour through a loss: keep breathing to it
        s.hud?.let { drawHud(it) }
        return frame
    }

    /** A single status line leaves the scene clear; the ceiling never moves with its wording. */
    private fun drawHud(hud: Hud) {
        val bandH = topMargin - 2
        for (y in 0 until bandH) for (x in 0 until w) put(x, y, PLATE)
        for (x in 4 until w - 4) put(x, bandH - 1, PANEL_EDGE)
        for (dy in -1..1) for (dx in -1..1) put(6 + dx, 7 + dy, hud.dot)
        var right = w - 4
        if (hud.timer.isNotEmpty()) {   // countdown on the right; the status is cut to what fits before it
            right = w - PixelFont.width(hud.timer) - 4
            text(right, 4, hud.timer, HUD_TEXT)
            right -= 6
        }
        text(12, 4, fit(hud.status.uppercase(Locale.ROOT), right - 12), HUD_TEXT)
        if (hud.lost.isNotEmpty()) {
            val plateH = 8 * hud.lost.size + 10
            // in the trace panel below the ground, where the balloon never goes; centred in the panel, never above the ground
            val top = ((groundY + 5 + h - 9 + 1 - plateH) / 2).coerceAtLeast(groundY + 1)
            for (y in top until top + plateH) for (x in 8 until w - 8) put(x, y, PLATE)
            for ((i, l) in hud.lost.withIndex()) text((w - PixelFont.width(l)) / 2, top + 5 + i * 8, l, LOST_TEXT)
        }
    }

    private fun text(x: Int, y: Int, s: String, color: Int) = PixelFont.draw(x, y, s, color) { px, py, c -> put(px, py, c) }

    /** Keep long statuses inside the scene's horizontal padding. */
    internal fun fit(s: String, px: Int) = if (PixelFont.width(s) <= px) s else s.take((px + 1) / PixelFont.ADVANCE).trimEnd()

    // ---- static layers ----

    private fun bg(x: Int, y: Int, c: Int) {
        if (x in 0 until w && y in 0 until h) background[y * w + x] = c
    }

    /** Dusk phase for a pixel: the two keyframes around [phaseFrac] are mixed by ordered dither, so a change is a dissolve. */
    private fun phaseAt(x: Int, y: Int) = if (phaseFrac * 16 > BAYER[((y + 2) and 3) * 4 + ((x + 1) and 3)]) phaseK + 1 else phaseK

    /**
     * Live sky: eight stops of the current sunset keyframe, from deep blue at the top to the warm end at the horizon,
     * pushed up to three stops warmer within half a screen of the sun (reddish around it, dark blue far away);
     * dithered by height and between keyframes by time; the bands undulate slowly across the screen (the horizon
     * melts, a little). Static layers come from their tinted copy.
     */
    private fun paintSky(timeMs: Long, progress: Double) {
        val p = progress.coerceIn(0.0, 1.0) * (PHASES - 1)
        phaseK = minOf(p.toInt(), PHASES - 2)
        phaseFrac = p - phaseK
        for (x in 0 until w) waveOffset[x] = (4 * sin(timeMs / 5000.0 + x / 22.0) + 3 * sin(timeMs / 7300.0 - x / 37.0)).roundToInt()
        val sx = sunX
        val sy = sunY(progress)
        val glowR2 = (w * 0.55) * (w * 0.55)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val k = phaseAt(x, y)
            if (background[i] != 0) { frame[i] = backgrounds[k][i]; continue }
            val yy = (y + waveOffset[x]).coerceIn(0, groundY - 1)
            val dx = (x - sx).toDouble()
            val dy = (y - sy).toDouble()
            val warm = (3 * (1 - (dx * dx + dy * dy) / glowR2)).coerceAtLeast(0.0)
            val f = (yy.toDouble() / groundY * 7 + warm).coerceAtMost(7.0)
            val s0 = f.toInt().coerceAtMost(6)
            val blend = ((f - s0 - 0.4) * 80).coerceIn(0.0, 16.0)
            frame[i] = SKY_RAMP[k][if (blend > BAYER[(y and 3) * 4 + (x and 3)]) s0 + 1 else s0]
        }
    }

    /** A few pale blooms in the grass, seeded. */
    private fun paintFlowers(rnd: Random) {
        repeat(w / 14) {
            val x = rnd.nextInt(w)
            val y = groundY + 4 + rnd.nextInt(maxOf(1, h - groundY - 18))
            val c = FLOWERS[rnd.nextInt(FLOWERS.size)]
            bg(x, y - 1, c); bg(x - 1, y, c); bg(x + 1, y, c); bg(x, y + 1, c); bg(x, y, FLOWER_HEART)
        }
    }

    internal val sunX get() = (w * 0.78).toInt()
    private val sunR get() = maxOf(5, h / 40)

    /** The sun's centre row, not rounded: a sun's width above the highest crest under it at the start of the session, fully behind the skyline at [SUNSET_END] of it. */
    internal fun sunY(progress: Double): Double {
        val r = sunR
        val crests = (sunX - r..sunX + r).map { skyline[it.coerceIn(0, w - 1)] }
        val y0 = maxOf(crests.min() - r - 10, HUD_MARGIN + r + 1)
        return (y0 + (crests.max() + r + 1 - y0) * (progress / SUNSET_END).coerceIn(0.0, 1.0))
    }

    /**
     * The disc with a thin rim and a dithered glow, on sky pixels only, so the ridges hide it as it sets; it reddens as it drops.
     * Between two whole rows each pixel is drawn as if the sun stood on the upper or the lower one, by ordered dither of the
     * fraction (as the dusk phases dissolve), so the sun slides down a few pixels at a time instead of jumping a row.
     */
    private fun drawSun(progress: Double) {
        if (progress > SUNSET_END + 0.1) return
        val r = sunR
        val cx = sunX
        val pos = sunY(progress)
        val row = pos.toInt()
        val level = ((pos - row) * 16).roundToInt()   // 0..16: how many dither steps of the way to the next row
        for (y in row - r - 5..row + r + 6) for (dx in -r - 5..r + 5) {
            val x = cx + dx
            if (x !in 0 until w || y !in 0 until h || background[y * w + x] != 0) continue
            val dy = y - if (level > BAYER[(y and 3) * 4 + (x and 3)]) row + 1 else row
            val d2 = dx * dx + dy * dy
            val low = phaseAt(x, y) >= PHASES / 2
            val b = BAYER[(kotlin.math.abs(dy) and 3) * 4 + (kotlin.math.abs(dx) and 3)]   // by mirrored offset: symmetric, and fixed as the sun sinks
            val c = when {
                d2 <= (r - 1) * (r - 1) -> if (low) SUN_LOW else SUN
                d2 <= r * r -> if (low) SUN_LOW_RIM else SUN_RIM
                d2 <= (r + 2) * (r + 2) -> if (b >= 5) SUN_GLOW else continue
                d2 <= (r + 4) * (r + 4) -> if (b >= 10) SUN_GLOW else continue
                d2 <= (r + 5) * (r + 5) -> if (b >= 14) SUN_GLOW else continue
                else -> continue
            }
            put(x, y, c)
        }
    }

    /** A dozen-odd single stars scattered over the upper sky, well apart, each with its own slow twinkle: x, y, period, phase. */
    private fun loneStars(rnd: Random): List<IntArray> {
        val out = ArrayList<IntArray>()
        var tries = 0
        val room = (groundY * 0.45).toInt() - HUD_MARGIN
        if (room < 1) return out   // too short for any sky between the HUD and the hills
        while (out.size < 14 && tries++ < 400) {
            val x = 6 + rnd.nextInt(w - 24)
            val y = HUD_MARGIN + 4 + rnd.nextInt(room)
            if (out.any { kotlin.math.abs(it[0] - x) <= 9 && kotlin.math.abs(it[1] - y) <= 9 }) continue
            out += intArrayOf(x, y, 1500 + rnd.nextInt(2000), rnd.nextInt(3500))
        }
        return out
    }

    private fun sky(x: Int, y: Int) = x in 0 until w && y in 0 until h && background[y * w + x] == 0

    /** Stars come out one by one between [STARS_FROM] and [STARS_FROM] + [STARS_SPAN] of the session (ordered dither by position). */
    private fun drawSkyStars(ambient: Long, progress: Double) {
        val vis = (progress - STARS_FROM) / STARS_SPAN * 16
        if (vis <= 0) return
        for (st in skyStars) {
            val x = st[0]
            val y = st[1]
            if (vis <= BAYER[(y and 3) * 4 + (x and 3)] || !sky(x, y) || y < topMargin) continue
            put(x, y, if ((ambient + st[3]) % st[2] < st[2] * 0.6) STAR_SKY else STAR_SKY_DIM)
        }
    }

    /** Midpoint displacement heightmap, smoothed: the ridge line (unrounded) per column. */
    private fun ridge(rnd: Random, amp: Double, base: Double): DoubleArray {
        var n = 1
        while (n < w) n *= 2
        val hm = DoubleArray(n + 1)
        hm[0] = base + (rnd.nextDouble() - 0.5) * amp
        hm[n] = base + (rnd.nextDouble() - 0.5) * amp
        var step = n
        var a = amp
        while (step > 1) {
            var i = step / 2
            while (i < n) {
                hm[i] = (hm[i - step / 2] + hm[i + step / 2]) / 2 + (rnd.nextDouble() - 0.5) * a
                i += step
            }
            step /= 2
            a *= 0.55
        }
        return DoubleArray(w) { x ->
            ((x - 1..x + 1).sumOf { hm[it.coerceIn(0, n)] } / 3).coerceIn(2.0, groundY - 1.0)
        }
    }

    /**
     * Rolling hills: three slow waves summed per layer (slope under a pixel per column, so the crest never steps),
     * filled to the ground under a one-pixel lighter crest. Farther layers sit higher and hazier.
     */
    private fun paintHillLayer(rnd: Random, lift: Double, amp: Double, body: Int, crest: Int) {
        val k = 0.8 + rnd.nextDouble() * 0.4
        val a = DoubleArray(3) { rnd.nextDouble() * 2 * PI }
        for (x in 0 until w) {
            val u = x.toDouble() / w * 2 * PI
            val wave = 0.6 * sin(u * k + a[0]) + 0.3 * sin(u * 2 * k + a[1]) + 0.1 * sin(u * 3.5 * k + a[2])
            val top = (groundY - h * (lift + amp * wave)).roundToInt().coerceIn(HUD_MARGIN + 2, groundY - 1)
            bg(x, top, crest)
            for (y in top + 1 until groundY) bg(x, y, body)
        }
    }

    /** The 2.14 treeline is replaced by [Forest], but its draws stay, so ground dots, flowers, clouds and stars keep their places. */
    private fun skipTreeDraws(rnd: Random) {
        var x = rnd.nextInt(4)
        while (x < w) {
            rnd.nextInt(2); rnd.nextInt(2)
            x += 5 + rnd.nextInt(6)
        }
        x = rnd.nextInt(3)
        while (x < w) {
            rnd.nextInt(4)
            x += 3 + rnd.nextInt(4)
        }
    }

    private fun paintGround(rnd: Random) {
        for (y in groundY until h) for (x in 0 until w) bg(x, y, if (y == groundY) GRASS_LIGHT else if (y > h - (h - groundY) / 4) GROUND_DARK else GROUND)
        repeat(w * (h - groundY) / 28) {
            val x = rnd.nextInt(w)
            val y = groundY + 2 + rnd.nextInt(h - groundY - 3)
            bg(x, y, GROUND_DOT)
            bg(x + 1, y - 1, GROUND_DOT)
        }
    }

    // ---- dynamic layers ----

    internal fun put(x: Int, y: Int, c: Int) {
        if (x in 0 until w && y in 0 until h) frame[y * w + x] = c
    }

    /** Like [put], but under the pixel's dusk tint (clouds share the sunset with the land). */
    private fun putTinted(x: Int, y: Int, c: Int) = put(x, y, dusk(c, phaseAt(x, y)))

    private fun balloonX(timeMs: Long) = (w * 0.42 + sin(timeMs / 1700.0) * 2).roundToInt()

    /** In a session the sway follows the breath (one swing per breath); idle it drifts on its own slow clock. */
    private fun balloonXNow(s: SceneState): Int {
        val phase = s.pacerPhaseAt?.takeIf { s.running }?.invoke(s.traceNowMs.toDouble())
        return if (phase != null) (w * 0.42 + sin(2 * PI * phase) * 2).roundToInt() else if (s.reducedMotion) (w * 0.42).roundToInt() else balloonX(s.timeMs)
    }

    /** Collected stars pile up bottom-left once they land; a newly earned one tumbles from the balloon to the ground, twinkling. */
    private fun drawStars(s: SceneState) {
        val landed = s.stars - s.falling.count { (s.timeMs - it) in 0 until FALL_MS }
        var shown = minOf(landed, 20)
        while (shown > 0 && landed > shown && 3 + shown * 7 + PixelFont.width("+${landed - shown}") > w - 3) shown--
        for (i in 0 until shown) star(3 + i * 7, h - 4, plus = false)
        if (landed > shown) text(3 + shown * 7, h - 7, "+${landed - shown}", STAR)
        for (spawn in s.falling) {
            val t = s.timeMs - spawn
            if (t < 0 || t >= FALL_MS) continue
            val u = t.toDouble() / FALL_MS
            val y0 = topMargin + 12
            val y = (y0 + (groundY - 3 - y0) * u * u).roundToInt()
            val x = balloonX(spawn) + (sin(t / 150.0) * 3).roundToInt()
            for (i in 1..3) {   // short fading trail
                val ut = (u - 0.04 * i).coerceAtLeast(0.0)
                put(balloonX(spawn) + (sin((t - 60 * i) / 150.0) * 3).roundToInt(), (y0 + (groundY - 3 - y0) * ut * ut).roundToInt(), if (i == 1) STAR else STAR_DARK)
            }
            star(x, y, plus = !s.reducedMotion && (t / 120) % 2 == 1L)
        }
    }

    private fun star(cx: Int, cy: Int, plus: Boolean) {
        for (d in 1..2) { put(cx, cy - d, STAR); put(cx, cy + d, STAR); put(cx - d, cy, STAR); put(cx + d, cy, STAR) }
        if (!plus) for (dx in -1..1) for (dy in -1..1) if (dx != 0 || dy != 0) put(cx + dx, cy + dy, STAR)
        put(cx, cy, STAR_DARK)
    }

    /** A running rabbit whose body centre crossed (or reached) the nearest free seat on its side sits down there, looking at the basket. */
    private fun seatIfCrossed(r: Rabbit, before: Double, restX: Int, now: Long) {
        val after = r.x + 4
        val side = if (after < restX) -1 else 1
        val seat = nextSeat(side, restX) ?: return   // that side has no room: it runs on, and may sit on the other
        if ((before - seat) * (after - seat) <= 0) r.takeSeat(seat, -side, now)
    }

    /** The nearest free seat's centre on [side] (-1 left, 1 right); see [freeSeatOffset]. Null when it would leave the scene or touch the pacer bar. */
    private fun nextSeat(side: Int, restX: Int): Int? {
        val here = rabbits.filter { it.seated && (it.seatCentre - restX) * side > 0 }.map { (it.seatCentre - restX) * side to it.gapPx }
        val seat = restX + side * freeSeatOffset(here)
        return seat.takeIf { seatFits(it) }
    }

    /** A rabbit seated at [seat] has its whole sprite inside the scene and left of the pacer bar. */
    internal fun seatFits(seat: Int) = seat - Rabbit.SEAT_OFFSET_PX >= 0 && seat - Rabbit.SEAT_OFFSET_PX + Rabbit.SIT_FRAME[0].length - 1 < pacerBarX

    /** Session stars bring more visitors; existing rabbits keep their state and independent seeded dice. */
    private fun updateRabbitCount(stars: Int) {
        val wanted = Tuning.Herd.START_COUNT + stars.coerceAtLeast(0) / Tuning.Herd.STARS_PER_RABBIT
        while (rabbits.size > wanted) rabbits.removeAt(rabbits.lastIndex)
        while (rabbits.size < wanted) {
            val i = rabbits.size
            rabbits += Rabbit(Random(rabbitSeed xor (Tuning.Herd.ADDED_SALT + i * Tuning.Herd.ADDED_STEP)), w, shy = i % 2 != 0)
        }
    }

    private fun drawBalloon(s: SceneState) {
        val bx = balloonXNow(s)
        val bottom = basketBottomY(s.height01)
        val top = bottom - balloon.h + 1
        val left = bx - balloon.w / 2

        val hw = (10 * (1 - 0.65 * s.height01)).roundToInt()
        // Full to 0.10 of the height, dithered out by 0.30 (indexed by the offset from the balloon, so it never crawls with the sway), tinted like the ground.
        val kept = ((SHADOW_GONE - s.height01) / (SHADOW_GONE - SHADOW_FULL) * 16).coerceAtMost(16.0)
        for (row in 0..1) for (x in bx - hw + 3 * row..bx + hw - 3 * row) {
            if (kept > BAYER[(row and 3) * 4 + (kotlin.math.abs(x - bx) and 3)]) putTinted(x, groundY + 1 + row, SHADOW)
        }

        // Squash at contact, then briefly stretch with the recoil. Only the envelope is resampled;
        // its mouth, ropes and basket remain on their original pixel grid.
        val afterHit = s.ceilingHitAtMs?.let { s.timeMs - it } ?: -1
        val scaleY = if (s.reducedMotion || afterHit !in 0 until 400) 1.0 else if (afterHit < 100) {
            0.9 + 0.1 * afterHit / 100.0
        } else 1.0 + 0.08 * sin(PI * (afterHit - 100) / 300.0)
        val envH = (ENVELOPE_H * scaleY).roundToInt()
        val envW = (balloon.w * (1 + (1 - scaleY) * 0.7)).roundToInt() or 1
        val envTop = top + ENVELOPE_H - envH
        val envLeft = bx - envW / 2
        for (y in 0 until envH) for (x in 0 until envW) {
            val c = balloon.px[(y * ENVELOPE_H / envH) * balloon.w + x * balloon.w / envW]
            if (c != 0) put(envLeft + x, envTop + y, c)
        }
        for (y in ENVELOPE_H until balloon.h) for (x in 0 until balloon.w) {
            val c = balloon.px[y * balloon.w + x]
            if (c != 0) put(left + x, top + y, c)
        }
        if (s.rising) {
            val base = bottom - BASKET_H - 1
            val f = ((s.timeMs / 90) % 3).toInt()
            for (dx in -2..2) put(bx + dx, base, if (dx in -1..1) FLAME_B else FLAME_A)
            for (dx in -1..1) put(bx + dx, base - 1, if (dx == 0) FLAME_B else FLAME_A)
            put(bx + f - 1, base - 2, FLAME_B)
            if (f == 2) put(bx, base - 3, FLAME_A)
        }
    }

    /**
     * Last 30 s of beat-to-beat HR on a fixed 30-bpm span centred on the visible median, so amplitude reads
     * honestly (auto-ranging would make a 2-bpm wobble look like a 20-bpm swing); inhale phases shaded behind.
     * The right edge runs a little ahead of "now" inside the current breath phase (see the lead below), so the band
     * touching the edge is always the breath you are in and becomes visible within a second of each flip; the HR
     * line grows toward the edge as the phase runs out and reaches it exactly at the flip. (With "now" at the edge
     * the new band was a one-pixel sliver that only grew over the breath, so the edge always read as the previous
     * phase; jumping the edge to the phase end fixed that but lurched by a band at every flip.)
     */
    private fun drawTrace(s: SceneState) {
        val x0 = 4
        val x1 = w - 5
        val yTop = groundY + 5
        val yBot = h - 9
        if (yBot - yTop < TRACE_MIN_H) return   // no room for the panel: skipped
        for (y in yTop..yBot) for (x in x0..x1) {
            put(x, y, if (y == yTop || y == yBot || x == x0 || x == x1) PANEL_EDGE else PANEL)
        }
        val dt = TRACE_MS.toDouble() / (x1 - x0 - 1)   // ms per column; column x covers [tEdge - (x1 - x)·dt, +dt)
        fun phaseAt(t: Double) = s.pacerPhaseAt?.invoke(t) ?: (t / s.pacerPeriodMs + s.pacerCycleOffset).let { it - kotlin.math.floor(it) }
        val now = s.traceNowMs.toDouble()
        val tEdge = if (s.pacerPeriodMs <= 0) now else {
            val ph = phaseAt(now)
            val from = if (ph < s.inhaleFraction) 0.0 else s.inhaleFraction          // where the current breath phase began
            val span = (if (ph < s.inhaleFraction) s.inhaleFraction else 1.0) - from   // and how long it is, in cycles
            val u = (ph - from) / span
            // Ease-out lead: right after a flip the edge runs ahead at twice real time, so the new band shows within a
            // second; it then glides to rest exactly at the phase end. Lead is 0 at both ends, so nothing ever jumps.
            now + ((1 - (1 - u) * (1 - u)) - u) * span * s.pacerPeriodMs
        }
        val tStart = tEdge - TRACE_MS
        if (s.pacerPeriodMs > 0) for (x in x0 + 1 until x1) {
            if (phaseAt(tEdge - (x1 - x) * dt) < s.inhaleFraction) for (y in yTop + 1 until yBot) put(x, y, PANEL_INHALE)
        }
        // Beats in time order (a re-anchored clock can stamp one earlier than its predecessor).
        val beats = s.traceT.indices.filter { s.traceT[it] <= now }.sortedBy { s.traceT[it] }
        if (beats.size < 2) { traceCentre = Double.NaN; return }
        val first = s.traceT[beats.first()]
        val last = s.traceT[beats.last()]
        // Steady curve: the beat series is resampled on a FIXED grid of the session clock (k·dt) and smoothed with a
        // Gaussian of σ = SMOOTH_MS there, so a sample's value never depends on where the panel has scrolled to; only
        // samples whose kernel is complete are drawn (the line ends 3σ behind the newest beat), so a new beat extends
        // the curve and changes nothing already on screen. Beat jitter (~1 Hz) goes, the breathing wave stays (94 %).
        val k0 = kotlin.math.ceil(first / dt).toLong()
        val kN = kotlin.math.floor(last / dt).toLong()
        val radius = (3 * SMOOTH_MS / dt).toInt()
        if (kN - k0 < 2 * radius) return
        var j = 0
        val raw = DoubleArray((kN - k0 + 1).toInt()) { i ->
            val t = (k0 + i) * dt
            while (j + 1 < beats.size - 1 && s.traceT[beats[j + 1]] <= t) j++
            val ta = s.traceT[beats[j]]
            val tb = s.traceT[beats[j + 1]]
            val wgt = if (tb > ta) ((t - ta) / (tb - ta)).coerceIn(0.0, 1.0) else 0.0
            if (s.traceBreak.getOrElse(beats[j + 1]) { false } && t > ta && t < tb) Double.NaN   // a beat is missing in between: no data
            else s.traceHr[beats[j]] + wgt * (s.traceHr[beats[j + 1]] - s.traceHr[beats[j]])
        }
        // Runs of data between gaps: the kernel stays inside its run, so smoothing never blends across a break.
        var run = 0
        val runOf = IntArray(raw.size) { i -> if (raw[i].isNaN()) -1 else { if (i > 0 && raw[i - 1].isNaN()) run++; run } }
        val drawn = raw.size - radius   // samples 0 until drawn have a complete kernel
        val smooth = DoubleArray(drawn) { i ->
            var sum = 0.0
            var wsum = 0.0
            if (raw[i].isNaN()) return@DoubleArray Double.NaN
            for (k in maxOf(0, i - radius)..i + radius) {
                if (runOf[k] != runOf[i]) continue
                val d = (k - i) * dt / SMOOTH_MS
                val wgt = exp(-0.5 * d * d)
                sum += wgt * raw[k]
                wsum += wgt
            }
            sum / wsum
        }
        // The vertical centre follows the median of what is drawn through a slow average, so the curve drifts rather
        // than hops when a beat enters or leaves the window. It restarts with the session clock.
        val data = smooth.filter { !it.isNaN() }
        if (data.isEmpty()) { traceCentre = Double.NaN; return }
        val med = data.sorted()[data.size / 2]
        traceCentre = if (traceCentre.isNaN() || now < traceCentreMs) med
        else traceCentre + (med - traceCentre) * (1 - exp(-(now - traceCentreMs) / CENTRE_TAU_MS))
        traceCentreMs = s.traceNowMs
        fun row(v: Double) = (yBot - 1 - (v - (traceCentre - HR_SPAN / 2)) / HR_SPAN * (yBot - yTop - 2)).roundToInt().coerceIn(yTop + 1, yBot - 1)
        var py = -1
        for (x in x0 + 1 until x1) {
            val g = (tEdge - (x1 - x) * dt) / dt - k0   // position in the grid, fractional
            if (g < 0 || g > drawn - 1) { py = -1; continue }
            val i = g.toInt().coerceAtMost(drawn - 2)
            val v = smooth[i] + (g - i) * (smooth[i + 1] - smooth[i])
            if (v.isNaN()) { py = -1; continue }   // in a gap, or between a run's end and the next gap
            val y = row(v)
            if (py >= 0) line(x - 1, py, x, y, TRACE) else put(x, y, TRACE)
            py = y
        }
        // Dotted bridge over each break between two drawn runs: a dot on every 3rd grid sample, on the straight line from
        // the end sample of the left run to the first of the right. The phase is the absolute grid index, so a dot keeps its
        // session time and travels with the trace; counting from the run end would crawl as the end pixel quantizes.
        fun bridge(gi: Int, vi: Double, gj: Int) {
            if (gj + 1 < drawn && !smooth[gj + 1].isNaN()) for (m in k0 + gi + 1 until k0 + gj) {   // both sides need a drawn run
                if (Math.floorMod(m, 3L) != 2L) continue
                val x = kotlin.math.floor(x1 - tEdge / dt + m + 0.5).toInt()
                val g = x - x1 + tEdge / dt - k0
                if (x in x0 + 1 until x1 && g >= gi && g < gj) put(x, row(vi + (m - k0 - gi).toDouble() / (gj - gi) * (smooth[gj] - vi)), TRACE)
            }
        }
        var gi = 1
        while (gi < drawn - 1) {
            if (smooth[gi].isNaN() || !smooth[gi + 1].isNaN() || smooth[gi - 1].isNaN()) { gi++; continue }
            var gj = gi + 1
            while (gj < drawn && smooth[gj].isNaN()) gj++
            bridge(gi, smooth[gi], gj)
            gi = gj
        }
        // A bridge whose left run has scrolled out (its last beat is the first one left, or already evicted) is anchored at
        // that beat's own HR and keeps leaving column by column; a flagged first point with a lead is enough, also when the
        // second point is flagged too (the lone beat is skipped as mid-panel); the lone beat feeds nothing else.
        val flagged = { b: Int -> s.traceBreak.getOrElse(beats[b]) { false } }
        val lead = if (flagged(1) && !flagged(0)) s.traceT[beats[0]] to s.traceHr[beats[0]]
            else if (flagged(0) && !s.traceLeadT.isNaN()) s.traceLeadT to s.traceLeadHr else null
        if (lead != null) {
            val gi = kotlin.math.floor(lead.first / dt).toLong() - k0
            val gj = (maxOf(gi + 1, 0).toInt() until drawn).firstOrNull { !smooth[it].isNaN() }
            if (gj != null) bridge(gi.toInt(), lead.second, gj)
        }
        // Forecast: dim dashes from the line's end to the edge, joined by an offset that fades over JOIN_MS, so the
        // projection starts where the data stops and never passes for data. Only columns past the line are touched.
        val fc = s.forecast ?: return
        if (smooth[drawn - 1].isNaN()) return   // the newest beat follows a gap: nothing to continue
        val tEnd = (k0 + drawn - 1) * dt
        val offset = smooth[drawn - 1] - fc(tEnd)
        var xStart = -1
        var fy = -1
        for (x in x0 + 1 until x1) {
            val t = tEdge - (x1 - x) * dt
            if (t <= tEnd) continue
            if (xStart < 0) xStart = x
            val y = row(fc(t) + offset * exp(-(t - tEnd) / JOIN_MS))
            if ((x - xStart) % 4 < 2) { if ((x - xStart) % 4 == 1) line(x, fy, x, y, TRACE_DIM) else put(x, y, TRACE_DIM) }
            fy = y
        }
    }

    private fun line(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) {
        val steps = maxOf(kotlin.math.abs(x1 - x0), kotlin.math.abs(y1 - y0), 1)
        for (i in 0..steps) put(x0 + ((x1 - x0) * i.toDouble() / steps).roundToInt(), y0 + ((y1 - y0) * i.toDouble() / steps).roundToInt(), c)
    }

    /** The pacer bar's left edge: 6 px wide, 5 px from the right. */
    private val pacerBarX get() = w - 11

    private fun drawPacer(s: SceneState) {
        val bw = 6
        val x0 = pacerBarX
        val top = topMargin + 8   // below the HUD band, leaving room for the direction arrow
        val bottom = groundY - 10
        for (y in top..bottom) for (x in x0 until x0 + bw) {
            put(x, y, if (y == top || y == bottom || x == x0 || x == x0 + bw - 1) PACER_FRAME else PACER_BG)
        }
        val color = if (s.inhale) PACER_IN else PACER_OUT
        val fill = ((bottom - top - 1) * s.pacerLevel).roundToInt()
        for (y in bottom - fill until bottom) for (x in x0 + 1 until x0 + bw - 1) put(x, y, color)
        val rows = if (s.inhale) intArrayOf(1, 3, 5) else intArrayOf(5, 3, 1)
        for (r in 0..2) {
            val sx = x0 + 3 - rows[r] / 2
            for (x in sx until sx + rows[r]) put(x, top - 6 + r, color)
        }
    }

    /**
     * Flat-bottomed lumpy cloud: upper half-discs on a softly shaded baseline. Four
     * parallax layers: the higher the layer, the smaller, hazier and slower. Undersides catch the sunset mid-session.
     */
    internal class Cloud(val x0: Double, val y0: Int, val speed: Double, val lumps: List<IntArray>, val span: Int, val layer: Int) {
        fun draw(s: PixelScene, t: Long) {
            val period = s.w + span
            val x = (((x0 + t * speed) % period + period) % period - span).toInt()
            val body = when (layer) { 0, 1 -> CLOUD_FAR; 2 -> CLOUD_WHITE; else -> CLOUD_NEAR }
            val shade = if (layer <= 1) CLOUD_FAR_SHADE else CLOUD_SHADE
            for (l in lumps) {
                val r = l[1]
                for (dy in -r until 0) for (dx in -lumpHalfWidth(r, dy)..lumpHalfWidth(r, dy)) {
                    val px = x + l[0] + dx
                    val py = y0 + dy
                    s.putTinted(px, py, body)
                }
            }
            val left = lumps.minOf { it[0] - it[1] + 1 }
            val right = lumps.maxOf { it[0] + it[1] - 1 }
            for (dx in left..right) s.putTinted(x + dx, y0, if (s.phaseAt(x + dx, y0) in SUNLIT_PHASES) CLOUD_SUNLIT else shade)
        }

        companion object {
            /** Half width of a lump's row [dy] (-r..-1): the disc dx^2 + dy^2 <= r^2 + r, so the top row is never a single pixel. */
            internal fun lumpHalfWidth(r: Int, dy: Int): Int {
                var d = 0
                while ((d + 1) * (d + 1) + dy * dy <= r * r + r) d++
                return d
            }

            /** px per ms by layer: the top layer barely moves, the bottom one drifts eight times faster. */
            val SPEEDS = doubleArrayOf(0.0005, 0.0012, 0.0024, 0.004)

            /** Layer 0 = far (small, high, slow) … 3 = near (big, low, fast); all behind the balloon so the burner stays visible. */
            fun random(rnd: Random, w: Int, groundY: Int, layer: Int): Cloud {
                val n = 2 + layer / 2 + rnd.nextInt(3)
                val lumps = ArrayList<IntArray>()
                var dx = 0
                repeat(n) {
                    val r = 1 + layer + rnd.nextInt(2 + layer)
                    lumps += intArrayOf(dx, r)
                    dx += r + 1 + rnd.nextInt(2)
                }
                val span = dx + 8
                val y0 = (groundY * (0.15 + 0.13 * layer + rnd.nextDouble() * 0.07)).toInt()
                return Cloud(rnd.nextDouble() * (w + span), y0, SPEEDS[layer], lumps, span, layer)
            }
        }
    }

    private class Sprite(val w: Int, val h: Int, val px: IntArray)

    /**
     * Checkered envelope: squares are indexed by angular position across the envelope's width, so they narrow toward
     * the edges and read as curvature; shaded from the top-left with a specular highlight. Mouth band, ropes, basket.
     */
    private fun balloonSprite(): Sprite {
        val w = 29
        val cx = 14
        val envH = ENVELOPE_H
        val h = envH + MOUTH_H + ROPE_H + BASKET_H
        val px = IntArray(w * h)
        for (y in 0 until envH) {
            val half = if (y <= 22) (14 * sqrt((1 - ((y - 11) / 12.5).let { it * it }).coerceAtLeast(0.0))).roundToInt() else 7 - (y - 22)
            for (x in cx - half..cx + half) {
                val u = if (half == 0) 0.0 else (x - cx).toDouble() / half
                val col = ((u + 1) * 2.5).toInt().coerceIn(0, 4)
                val coral = (col + y / 5) % 2 == 0
                px[y * w + x] = when {
                    u < -0.45 -> if (coral) CORAL_LIGHT else CREAM_LIGHT
                    u > 0.45 -> if (coral) CORAL_DARK else CREAM_DARK
                    else -> if (coral) CORAL else CREAM
                }
            }
        }
        for ((x, y) in listOf(cx - 7 to 3, cx - 8 to 4, cx - 6 to 2)) px[y * w + x] = WHITE
        for (y in envH until envH + MOUTH_H) for (x in cx - 2..cx + 2) px[y * w + x] = DARK
        for (i in 0 until ROPE_H) {
            val y = envH + MOUTH_H + i
            px[y * w + cx - 3 - i / 2] = DARK
            px[y * w + cx + 3 + i / 2] = DARK
        }
        for (y in h - BASKET_H until h) for (x in cx - 5..cx + 5) {
            px[y * w + x] = if (y == h - BASKET_H || x == cx - 5 || x == cx + 5) DARK else if ((x + y) % 2 == 0) WICKER_A else WICKER_B
        }
        return Sprite(w, h, px)
    }

    companion object {
        /**
         * The nearest free seat's distance from the basket's rest centre on one side, given the rabbits seated there as (distance, the gap it drew), any order:
         * walking out from [Tuning.Comfort.SEAT_PX], the first spot that is clear of every seated rabbit by a sprite width plus the smallest gap.
         * A seat freed in the middle of a row is therefore used again; a spot beyond a rabbit starts after its own drawn gap.
         */
        internal fun freeSeatOffset(seated: List<Pair<Int, Int>>): Int {
            val width = Rabbit.SIT_FRAME[0].length
            var offset = Tuning.Comfort.SEAT_PX
            for ((at, gap) in seated.sortedBy { it.first }) {
                if (at - offset >= width + Tuning.Comfort.ROW_GAP_PX.first) break
                offset = maxOf(offset, at + width + gap)
            }
            return offset
        }

        /** The scene's dice: the first draw is discarded because it is near-constant across seeds (0.72-0.73 for 1-99), which gave every far hill the same rhythm. */
        internal fun sceneRandom(seed: Long) = StateRandom(seed).also { it.nextDouble() }

        /** One status row with fixed padding, so wording changes never move the ceiling. */
        const val HUD_MARGIN = 16
        /** Panel rows (yBot - yTop) below which the trace is skipped: 2.15 threw there (logical heights <= 75); from 76 it draws as 2.15. */
        const val TRACE_MIN_H = 2
        private const val ENVELOPE_H = 28
        private const val MOUTH_H = 2
        private const val ROPE_H = 5
        private const val BASKET_H = 6
        private const val FALL_MS = 1800
        /** Gaussian σ for the trace line, ms: well above a beat (~1 s), well below a breath (~11 s). */
        private const val SMOOTH_MS = 600.0
        private const val JOIN_MS = 1000.0
        /** Time constant of the trace panel's vertical centre, ms. */
        private const val CENTRE_TAU_MS = 8_000.0
        private const val HR_SPAN = 30.0
        /** The sun is fully behind the skyline at this share of the session (about 13 of 15 minutes). */
        private const val SUNSET_END = 0.87
        private const val SHADOW_FULL = 0.10
        private const val SHADOW_GONE = 0.30
        private const val STARS_FROM = 0.55
        private const val STARS_SPAN = 0.25
        private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

        /** Phases in which cloud undersides catch the low sun (amber to rose-violet). */
        val SUNLIT_PHASES = 3..9
    }
}
