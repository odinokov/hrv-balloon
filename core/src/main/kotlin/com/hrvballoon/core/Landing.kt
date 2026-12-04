package com.hrvballoon.core

import kotlin.math.roundToLong

/** The balloon's descent after Stop: a smoothstep from the height it had to the ground, longer the higher it was. */
object Landing {
    /** Reduced motion keeps the plain 1.5 s wait (the balloon just eases down, no timed landing). */
    fun durationMs(h0: Double, reducedMotion: Boolean = false): Long = 1500L + if (reducedMotion) 0L else (2500.0 * h0.coerceIn(0.0, 1.0)).roundToLong()

    /** Exactly [h0] at 0, exactly 0.0 from the end on; never rises. */
    fun height(h0: Double, elapsedMs: Long): Double {
        val h = h0.coerceIn(0.0, 1.0)
        val u = (elapsedMs.toDouble() / durationMs(h)).coerceIn(0.0, 1.0)
        return if (u >= 1.0) 0.0 else h * (1 - u * u * (3 - 2 * u))
    }
}
