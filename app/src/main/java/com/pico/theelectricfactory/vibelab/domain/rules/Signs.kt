package com.pico.theelectricfactory.vibelab.domain.rules

import com.pico.theelectricfactory.vibelab.domain.model.TreatKind

/** Signs: each kind has its own colour treatment and icon. */
enum class SignStyle { SWEET, STREAK, COIN, GOLDEN, SUGAR_RUSH, SPROUT, SPIDER, WHOOPEE, GOAL, HURRY }

/**
 * A sign to pop near the action. [priority] decides who wins when only two fit on screen.
 *
 * It carries no text: the UI words it in the player's language from [style] and [amount] — the
 * points won ([SignStyle.SWEET], [SignStyle.COIN], [SignStyle.GOLDEN]), the penalty shown for a yuck
 * (positive), the streak length ([SignStyle.STREAK], whose bonus is [ScoreBoard.STREAK_BONUS]) or the
 * seconds left ([SignStyle.HURRY]).
 */
data class Sign(val style: SignStyle, val amount: Int = 0) {
    /** Yuck signs win (at most 2 signs at once; yuck signs take priority). */
    val priority: Int
        get() =
            when (style) {
                SignStyle.SPROUT, SignStyle.SPIDER, SignStyle.WHOOPEE -> 3
                SignStyle.GOAL, SignStyle.HURRY -> 2
                SignStyle.STREAK, SignStyle.SUGAR_RUSH, SignStyle.GOLDEN -> 1
                else -> 0
            }

    /** Signs that belong to a catch appear at the catch point; the rest near the piñata. */
    val atCatchPoint: Boolean
        get() = style != SignStyle.GOAL && style != SignStyle.HURRY
}

/** Turns game events into signs. */
object Signs {
    fun forCatch(result: CatchResult): List<Sign> {
        val signs = mutableListOf<Sign>()
        val base = result.delta - (if (result.streak != null) ScoreBoard.STREAK_BONUS else 0)
        when (result.kind) {
            TreatKind.SPROUT -> signs += Sign(SignStyle.SPROUT, penalty(result.kind))
            TreatKind.RUBBER_SPIDER -> signs += Sign(SignStyle.SPIDER, penalty(result.kind))
            TreatKind.WHOOPEE_CUSHION -> signs += Sign(SignStyle.WHOOPEE, penalty(result.kind))
            TreatKind.RAINBOW_STAR -> signs += Sign(SignStyle.SUGAR_RUSH)
            TreatKind.GOLDEN_CANDY -> signs += Sign(SignStyle.GOLDEN, base)
            TreatKind.GOLD_COIN -> signs += Sign(SignStyle.COIN, base)
            else -> signs += Sign(SignStyle.SWEET, base)
        }
        result.streak?.let { signs += Sign(SignStyle.STREAK, it) }
        return signs
    }

    val goalReached = Sign(SignStyle.GOAL)
    val tenSecondsLeft = Sign(SignStyle.HURRY, 10)

    // Shows the catalogue penalty ("Eek! −15"), even when the floor at zero eats part of it.
    private fun penalty(kind: TreatKind) = -kind.points
}
