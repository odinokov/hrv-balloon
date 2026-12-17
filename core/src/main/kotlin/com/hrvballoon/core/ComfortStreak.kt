package com.hrvballoon.core

/**
 * Has the basket stood on the ground for [triggerCycles] live breathing cycles? The ground is entered below [groundEnter] and left above
 * [groundExit] (the basket twitches at lift-off, so the two lines differ); leaving it throws the count away. No dice, no rewards: the scene reads [active].
 */
class ComfortStreak(private val triggerCycles: Double, private val groundEnter: Double, private val groundExit: Double) {
    var active = false
        private set
    private var onGround = false
    private var cycles = 0.0

    /** [dCycles] is the breathing cycles since the last frame. Settling ([live] false) and a lost signal ([frozen]) hold the count; they do not reset it. */
    fun update(height01: Double, dCycles: Double, live: Boolean, frozen: Boolean) {
        if (height01 < groundEnter) onGround = true
        else if (height01 > groundExit) { onGround = false; cycles = 0.0; active = false }
        if (onGround && live && !frozen) cycles += dCycles
        if (onGround && cycles >= triggerCycles) active = true
    }
}
