package com.hrvballoon.ui

import java.util.Random
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Now and then a rabbit runs along the top of the meadow; it may stop, look around, and run on the same way or
 * back. While a star is falling it sits and watches; when it lands it usually jumps for joy, then runs on. Driven
 * by the ambient clock, so it is frozen under reduced motion; all choices come from its own seeded dice at state
 * changes, so frames stay deterministic.
 */
internal class Rabbit(private val dice: Random, private val w: Int, private val shy: Boolean) {
    private var state = HIDDEN
    var x = 0.0
        private set
    private var dir = 1
    private var facing = 1
    private var until = 0L
    private var lookedAt = 0L
    private var jumpAt = 0L
    private var dashUntil = 0L
    private var last = Long.MIN_VALUE
    private var ran = 0.0

    /** A random time in [lo, hi) ms: half-open, hi is never drawn. */
    private fun ms(lo: Int, hi: Int) = (lo + dice.nextDouble() * (hi - lo)).toLong()
    private fun ms(r: IntRange) = ms(r.first, r.last)
    private fun wait() = ms(if (shy) Tuning.Rabbit.OFFSCREEN_SHY_MS else Tuning.Rabbit.OFFSCREEN_BOLD_MS)
    private fun decision() = ms(Tuning.Rabbit.RUN_DECISION_MS)
    private fun watch(starX: Int) { state = WATCH; facing = if (starX >= x) 1 else -1 }
    private fun runOn(now: Long) { state = RUN; until = now + decision() }

    /** The basket is coming down on it: it bolts out from under at three times its running pace, slows to twice, then runs on at its own (0.6 s each). */
    fun fleeFrom(bx: Int, now: Long) {
        if (state == HIDDEN || now < dashUntil || kotlin.math.abs(x + 4 - bx) > Tuning.Flee.GUARD_PX) return
        dir = if (x + 4 < bx) -1 else 1
        dashUntil = now + Tuning.Flee.FAST_MS + Tuning.Flee.EASE_MS
        runOn(now)
    }

    private var lookingAway0 = false
    val seated get() = state == COMFORT
    val running get() = state == RUN
    /** Seated and turned away from the basket for a moment. */
    val lookingAway get() = state == COMFORT && lookingAway0
    /** The column of the sprite's middle; the row of seats is laid out in these. */
    val seatCentre get() = (x + SEAT_OFFSET_PX).roundToInt()
    /** The empty pixels this rabbit leaves between itself and the next seat further out, drawn when it sat down. */
    var gapPx = 0
        private set

    /**
     * Sits down with its middle at [seat], looking [toward] (1 = right) the basket, and stays until [release]. Its own dice give, in this order,
     * the gap to the next seat and the pause before its first look away.
     */
    fun takeSeat(seat: Int, toward: Int, now: Long) {
        state = COMFORT; x = seat - SEAT_OFFSET_PX.toDouble(); facing = toward; lookingAway0 = false
        val gap = Tuning.Comfort.ROW_GAP_PX
        gapPx = gap.first + dice.nextInt(gap.last - gap.first + 1)
        until = now + ms(Tuning.Comfort.TURN_EVERY_MS)
    }

    /** The visit is over: it gets up and runs on the way it was running before it sat down, whichever way it looks. */
    fun release(now: Long) { if (state == COMFORT) { lookingAway0 = false; runOn(now) } }

    /** Reduced motion: sits at [at] facing [dir] for good (never updated, so it draws no dice). */
    fun sitStill(at: Int, dir: Int) { state = SIT; x = at.toDouble(); facing = dir }

    fun update(now: Long, starX: Int?) {
        if (last == Long.MIN_VALUE) { last = now; until = now + wait(); return }
        val dt = (now - last).coerceIn(0, 250)
        last = now
        when (state) {
            HIDDEN -> if (now >= until && starX == null) {
                dir = if (dice.nextInt(Tuning.Rabbit.SIDE_ONE_IN) == Tuning.Rabbit.SIDE_ONE_IN - 1) 1 else -1
                x = if (dir > 0) -8.0 else w + 1.0
                runOn(now)
            }
            RUN -> if (starX != null && now >= dashUntil) watch(starX) else {
                val speed = Tuning.Rabbit.SPEED_PX_S * fleePace(dashUntil - now)
                x += dir * speed * dt / 1000
                ran += speed * dt / 1000
                if (x > w + 1 || x < -9) { state = HIDDEN; until = now + wait() }
                else if (now >= until) {
                    if (dice.nextInt(Tuning.Rabbit.SIT_ONE_IN) == Tuning.Rabbit.SIT_ONE_IN - 1) { state = SIT; facing = dir; until = now + ms(Tuning.Rabbit.SIT_MS); lookedAt = now }
                    else until = now + decision()
                }
            }
            SIT -> if (starX != null) watch(starX) else if (now >= until) {
                if (dice.nextInt(Tuning.Rabbit.TURN_ONE_IN) == Tuning.Rabbit.TURN_ONE_IN - 1) dir = -dir
                runOn(now)
            } else if (now - lookedAt > Tuning.Rabbit.LOOK_EVERY_MS) { if (dice.nextInt(Tuning.Rabbit.LOOK_ONE_IN) == 0) facing = -facing; lookedAt = now }
            WATCH -> if (starX != null) facing = if (starX >= x) 1 else -1
            else if (dice.nextDouble() < Tuning.Rabbit.JUMP_CHANCE) { state = JUMP; jumpAt = now; until = now + Tuning.Rabbit.JUMP_MS } else runOn(now)
            JUMP -> if (now >= until) runOn(now)
            COMFORT -> if (now >= until) { lookingAway0 = !lookingAway0; until = now + ms(if (lookingAway0) Tuning.Comfort.TURN_MS else Tuning.Comfort.TURN_EVERY_MS) }
        }
    }

    fun draw(s: PixelScene, baseY: Int) {
        if (state == HIDDEN) return
        val hop = state == RUN && (ran / 6).toInt() % 2 == 1
        val sprite = if (state != RUN) SIT_FRAME else if (hop) RUN_B else RUN_A
        val f = if (state == RUN) dir else if (lookingAway) -facing else facing
        val lift = if (state == JUMP) (Tuning.Rabbit.JUMP_LIFT_PX * sin(PI * ((last - jumpAt).toDouble() / Tuning.Rabbit.JUMP_MS).coerceIn(0.0, 1.0))).roundToInt() else if (hop) 1 else 0
        val x0 = x.roundToInt() + if (lookingAway) facing else 0   // mirrored, the 5 px body (tail apart) moves 1 px: slide it back onto its seat
        val top = baseY - sprite.size + 1 - lift
        for ((r, row) in sprite.withIndex()) for ((c, ch) in row.withIndex()) {
            val col = if (f > 0) c else row.length - 1 - c
            when (ch) {
                '#' -> s.put(x0 + col, top + r, Palette.RABBIT)
                '+' -> s.put(x0 + col, top + r, Palette.RABBIT_DARK)
                'o' -> s.put(x0 + col, top + r, Palette.DARK)
            }
        }
    }

    internal companion object {
        const val HIDDEN = 0
        const val RUN = 1
        const val SIT = 2
        const val WATCH = 3
        const val JUMP = 4
        const val COMFORT = 5
        /** A seated rabbit's centre column is this far from the sprite's left edge. */
        const val SEAT_OFFSET_PX = 3
        /** A fleeing rabbit's pace multiple; msLeft is the time before the whole dash ends. */
        fun fleePace(msLeft: Long): Int = when { msLeft > Tuning.Flee.EASE_MS -> Tuning.Flee.FAST_PACE; msLeft > 0 -> Tuning.Flee.EASE_PACE; else -> 1 }
        // Facing right: '#' fur, '+' tail, 'o' eye. Ears back while running, up while sitting.
        val RUN_A = arrayOf("...##...", "....####", "+#####o#", ".######.", ".#....#.")
        val RUN_B = arrayOf("...##...", "....####", "+#####o#", "..#####.", "...##...")
        val SIT_FRAME = arrayOf("..#.#.", "..#.#.", ".###o#", "+#####", ".#..#.")
    }
}
