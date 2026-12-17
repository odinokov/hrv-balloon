package com.hrvballoon.ui

import com.hrvballoon.core.ComfortStreak

/**
 * The numbers that give the live scene its character, in one place. Moving a value here never changes behaviour; changing one does.
 * Ranges named `_MS` that [Rabbit] reads are drawn half-open: the last value is never reached.
 */
internal object Tuning {
    /** The wandering rabbits. Each `_ONE_IN` coin and `LOOK_ONE_IN` is one dice draw: changing one shifts every rabbit scenario and means re-pinning the tests. */
    object Rabbit {
        /** How fast a rabbit runs. */
        const val SPEED_PX_S = 22.0
        /** How long a bold rabbit stays off screen between visits (drawn half-open: last is never reached). */
        val OFFSCREEN_BOLD_MS = 15_000..50_000
        /** How long a shy rabbit stays off screen between visits (drawn half-open: last is never reached). */
        val OFFSCREEN_SHY_MS = 40_000..120_000
        /** How long a rabbit runs before it decides whether to sit (drawn half-open: last is never reached). */
        val RUN_DECISION_MS = 1_500..4_000
        /** How long a rabbit sits in the ordinary way (drawn half-open: last is never reached). */
        val SIT_MS = 800..2_200
        /** How often a sitting rabbit may glance the other way. */
        const val LOOK_EVERY_MS = 500L
        /** A glance happens one time in this many. */
        const val LOOK_ONE_IN = 3
        /** Chance that a rabbit jumps for joy when a star lands. */
        const val JUMP_CHANCE = 0.75
        /** How long the jump for joy lasts. */
        const val JUMP_MS = 400L
        /** How high the jump for joy lifts the rabbit. */
        const val JUMP_LIFT_PX = 4
        /** Coin: a rabbit enters from the left one time in this many, otherwise from the right. */
        const val SIDE_ONE_IN = 2
        /** Coin: whether a running rabbit sits down at a decision. */
        const val SIT_ONE_IN = 2
        /** Coin: whether a rabbit turns round before it runs on. */
        const val TURN_ONE_IN = 2
    }

    /** A rabbit bolting from a basket that comes down on it. */
    object Flee {
        /** A basket only scares rabbits while it sinks and is lower than this. */
        const val BELOW = 0.15
        /** A rabbit whose body centre is this close to the basket column bolts. */
        const val GUARD_PX = 9
        /** The first, fastest part of the dash. */
        const val FAST_MS = 600L
        /** The second part of the dash, at the middle pace. */
        const val EASE_MS = 600L
        /** Running pace multiple in the first part. */
        const val FAST_PACE = 3
        /** Running pace multiple in the second part. */
        const val EASE_PACE = 2
    }

    /** How many rabbits there are and how their dice are seeded. Changing a salt re-rolls every rabbit scenario and means re-pinning the tests. */
    object Herd {
        /** Rabbits in a fresh scene. */
        const val START_COUNT = 2
        /** One more rabbit comes for this many stars. */
        const val STARS_PER_RABBIT = 12
        /** Clearance between the reduced-motion rabbit and the basket column. */
        const val STILL_GAP_PX = 20
        /** Seed salt of the first (bold) rabbit. */
        const val BOLD_SALT = 0x5A5AL
        /** Seed salt of the second (shy) rabbit. */
        const val SHY_SALT = 0xA5A5L
        /** Seed salt of the rabbits that come with stars (plus [ADDED_STEP] times the rabbit's index). */
        const val ADDED_SALT = 0xC6BC2796L
        /** Index multiplier for [ADDED_SALT]. */
        const val ADDED_STEP = 0x9E3779B9L
    }

    /** The rabbits' visit to a landed basket. Rows are drawn from each rabbit's own dice, in the order: gap, then first look-away pause. */
    object Comfort {
        /** Live breathing cycles the basket must have stood on the ground before the rabbits sit down by it. */
        const val TRIGGER_CYCLES = 1.0
        /** Below this drawn height the basket counts as down (8 px on a 160 x 284 frame with the HUD): it no longer scares rabbits. The flee window is [GROUND_ENTER, Flee.BELOW). */
        const val GROUND_ENTER = 0.05
        /** Above this drawn height (25 px on a 160 x 284 frame with the HUD) the visit ends: the rabbits get up and run on. Higher than [GROUND_ENTER] because the basket twitches at lift-off. */
        const val GROUND_EXIT = 0.15
        /** Distance from the basket's resting centre to the centre of the nearest seated rabbit. */
        const val SEAT_PX = 14
        /** Empty pixels the seated rabbit leaves between itself and the next one further out: drawn inclusive, so 3 and 7 both occur. */
        val ROW_GAP_PX = 3..7
        /** How long a seated rabbit faces the basket before it looks away (drawn half-open: last is never reached). */
        val TURN_EVERY_MS = 4_000..12_000
        /** How long a rabbit looks away before it faces the basket again (drawn half-open: last is never reached). */
        val TURN_MS = 800..2_000
    }
}

/** The comfort streak with the [Tuning.Comfort] numbers: the one place they reach [ComfortStreak], for the app and for the tests. */
internal fun newComfortStreak() = ComfortStreak(Tuning.Comfort.TRIGGER_CYCLES, Tuning.Comfort.GROUND_ENTER, Tuning.Comfort.GROUND_EXIT)
