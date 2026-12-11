package com.hrvballoon.ui

import com.hrvballoon.ui.Palette.GROUND_DARK
import com.hrvballoon.ui.Palette.HILL
import com.hrvballoon.ui.Palette.HILL_LIGHT
import com.hrvballoon.ui.Palette.TREE
import com.hrvballoon.ui.Palette.TREE_HAZE
import com.hrvballoon.ui.Palette.TREE_LIGHT
import com.hrvballoon.ui.Palette.TREE_SHADE
import java.util.Random
import kotlin.math.sqrt

/** java.util.Random (bit-exact) with a readable 48-bit [state], so a second stream can be derived from it without advancing it. */
internal class StateRandom(seed: Long) : Random(0) {
    // set here, after Random's constructor has run its own setSeed (which this class does not override)
    var state = (seed xor MULT) and MASK

    override fun next(bits: Int): Int {
        state = (state * MULT + 0xBL) and MASK
        return (state ushr (48 - bits)).toInt()
    }

    /** A stream of its own: this one's state XOR an arbitrary fixed constant (it only has to differ from 0 and stay as it is, the forests depend on it), first draw dropped (near-constant for small seeds). The forest's layout depends on this stream's position after the flowers. */
    fun derive() = StateRandom(0).also { it.state = (state xor 0x2F6E2B1A94C7L) and MASK; it.nextDouble() }

    private companion object {
        const val MULT = 0x5DEECE66DL
        const val MASK = (1L shl 48) - 1
    }
}

/**
 * The forest band between the purple hills and the meadow: three depth rows of round crowns (hazy back, middle, dark
 * front standing on trunks over a dark floor), lit on the side that faces the sun. Painted into [bg] (the landscape
 * layer, 0 = sky) from the stream [rnd]; [top] is the ridge line (rounded) that sets the band's height.
 */
internal class Forest(private val w: Int, private val groundY: Int, private val sunX: Int, private val top: IntArray, private val bg: IntArray, private val rnd: Random) {
    /** A crown: [rows] pixel rows from row [y0], each centred in the [wide] columns from [x0]; [cx] is its centre column. */
    private class Crown(val cx: Int, val x0: Int, val y0: Int, val wide: Int, val rows: IntArray) {
        fun has(x: Int, y: Int): Boolean {
            val n = rows.getOrNull(y - y0) ?: return false
            val a = x0 + (wide - n) / 2
            return x in a until a + n
        }
    }

    /** Colours of a row: [lit] on the sun-facing edge, [shade] on the far side and underside (0: none), [core] elsewhere. */
    private class Style(val core: Int, val lit: Int, val shade: Int = 0)

    private val canvas = IntArray(bg.size)   // the forest before the final pass; 0 = not touched
    private val h = bg.size / w

    /** The forest stands on the grass line, so only [force] (the trunk contact shadows) may paint it. */
    private fun put(x: Int, y: Int, c: Int, force: Boolean = false) {
        if (x in 0 until w && y in 0 until h && (y < groundY || force)) canvas[y * w + x] = c
    }

    fun paint() {
        val gap = 3   // open rows under the front canopy: trunks over the floor
        val styles = listOf(Style(TREE_HAZE, HILL), Style(HILL, HILL_LIGHT, TREE_HAZE), Style(TREE, HILL, TREE_SHADE))
        val widths = listOf(intArrayOf(6, 7, 7, 8), intArrayOf(6, 7, 8, 8), intArrayOf(7, 8, 8, 9))
        // taller bands have more room, so bigger crowns (19 px mean band height is 1)
        val k = ((groundY - top.sum().toDouble() / w) / 19.0).coerceIn(0.85, 1.5)
        var front = emptyList<Crown>()
        for (i in 0..2) {
            // the ridge line, lowered by a share of the band height; the back row hangs 3 px above it
            val line = { x: Int -> top[x] - 3 + if (i == 0) 0 else maxOf(3 * i, ((if (i == 1) 0.30 else 0.58) * (groundY - top[x]) + 0.5).toInt()) }
            val crowns = row(line, widths[i].map { (it * k + 0.5).toInt().coerceIn(3, 12) }, if (i < 2) 2 else 1, if (i < 2) null else groundY - 1 - gap)
            if (i == 2) {
                for (x in 0 until w) for (y in groundY - gap until groundY) put(x, y, TREE_LIGHT)
                front = crowns
            }
            paintRow(crowns, styles[i], if (i < 2) groundY - 1 else groundY - 1 - gap)
        }
        for (c in front) {   // a trunk under about every second front crown, its contact shadow on the grass line
            if (rnd.nextInt(2) != 0 || c.cx !in 0 until w) continue
            for (y in groundY - gap until groundY) put(c.cx, y, TREE_SHADE)
            for (dx in -1..1) put(c.cx + dx, groundY, GROUND_DARK, true)
        }
        despeckle()
        for (i in canvas.indices) if (canvas[i] != 0) bg[i] = canvas[i]
    }

    /**
     * Round crowns side by side along a row (each shares 1-3 columns with the previous), sorted so higher ones paint first.
     * [extra] rows are added to the width for the height; [bottom] stands the crowns on that row instead of hanging them from [line].
     */
    private fun row(line: (Int) -> Int, widths: List<Int>, extra: Int, bottom: Int?): List<Crown> {
        val crowns = ArrayList<Crown>()
        var left = -4
        while (left < w + 2) {
            val wide = widths[rnd.nextInt(widths.size)]
            val cx = left + wide / 2
            val cc = cx.coerceIn(0, w - 1)
            var ty = line(cc) + intArrayOf(-1, 0, 0, 1)[rnd.nextInt(4)]
            val prof = TOP[wide - 3]
            val rows = roundRows(wide, wide + extra)
            if (bottom != null) ty = bottom - maxOf(wide + extra, prof.size + 2) + 1
            crowns += Crown(cx, left, ty, wide, rows)
            left += wide - (1 + rnd.nextInt(3))
        }
        return crowns.sortedWith(compareBy({ it.y0 }, { it.cx }))
    }

    /** Row widths of a crown [wide] across, [tall] rows: the top steps in 1 px per side per row, the bottom is a shorter mirror. */
    private fun roundRows(wide: Int, tall: Int): IntArray {
        val prof = TOP[wide - 3]
        val bot = prof.dropLast(1).reversed().takeLast(2)
        val n = maxOf(tall, prof.size + bot.size)
        return (prof + IntArray(n - prof.size - bot.size) { wide } + bot)
    }

    /** Back to front: a body under each crown's contour down to [bottom], then the crowns with their light. */
    private fun paintRow(crowns: List<Crown>, style: Style, bottom: Int) {
        val cover = IntArray(w) { Int.MAX_VALUE }
        for (c in crowns) for (x in c.x0 until c.x0 + c.wide) for (y in c.y0 until c.y0 + c.rows.size) if (c.has(x, y) && x in 0 until w) cover[x] = minOf(cover[x], y)
        for (x in 0 until w) if (cover[x] != Int.MAX_VALUE) for (y in cover[x]..bottom) put(x, y, style.core)
        for (c in crowns) {
            val side = if (c.cx <= sunX) 1 else -1   // crowns right of the sun are lit on their left
            for (y in c.y0 until c.y0 + c.rows.size) for (x in c.x0 until c.x0 + c.wide) if (c.has(x, y)) put(x, y, colour(c, x, y, side, style))
        }
    }

    /** The outward normal of an edge pixel (from its empty neighbours) against the direction to the sun (right, above): lit above 0.4, shade below -0.4. */
    private fun colour(c: Crown, x: Int, y: Int, side: Int, s: Style): Int {
        var nx = 0
        var ny = 0
        for (dy in -1..1) for (dx in -1..1) if ((dx != 0 || dy != 0) && !c.has(x + dx, y + dy)) { nx += dx; ny += dy }
        val n = sqrt((nx * nx + ny * ny).toDouble())
        if (n == 0.0) return s.core
        val d = (nx * 0.75 * side - ny * 0.66) / n
        return if (d >= 0.4) s.lit else if (d <= -0.4 && s.shade != 0) s.shade else s.core
    }

    /** No orphan pixels: a forest pixel with no 8-neighbour of its colour takes the commonest colour around it (repeated until none is left). */
    private fun despeckle() {
        fun at(x: Int, y: Int) = if (x !in 0 until w || y !in 0 until h) 0 else if (canvas[y * w + x] != 0) canvas[y * w + x] else bg[y * w + x]
        val order = intArrayOf(0, 1, -1, 0, 1, 0, 0, -1, -1, 1, 1, 1, -1, -1, 1, -1)   // dx, dy pairs: below and beside first
        repeat(5) {
            var changed = false
            for (x in 0 until w) for (y in 0 until h) {   // one at a time, so two neighbours cannot swap colours
                val c = canvas[y * w + x]
                if (c == 0) continue
                val nb = IntArray(8) { at(x + order[2 * it], y + order[2 * it + 1]) }
                if (c in nb) continue
                val best = nb.filter { it != 0 }.maxByOrNull { v -> nb.count { it == v } } ?: continue   // the first of equals wins
                canvas[y * w + x] = best
                changed = true
            }
            if (!changed) return
        }
    }

    private companion object {
        /** Top row widths of a round crown, by its width 3..12. */
        val TOP = arrayOf(
            intArrayOf(1, 3), intArrayOf(2, 4), intArrayOf(3, 5), intArrayOf(4, 6), intArrayOf(3, 5, 7), intArrayOf(4, 6, 8),
            intArrayOf(5, 7, 9), intArrayOf(6, 8, 10), intArrayOf(5, 7, 9, 11), intArrayOf(6, 8, 10, 12),
        )
    }
}
