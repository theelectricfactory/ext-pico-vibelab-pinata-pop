package com.pico.theelectricfactory.vibelab.domain.rules

import com.pico.theelectricfactory.vibelab.domain.model.TreatKind

/**
 * A helping hand for a player who is running out of time far from the goal, so the first parties
 * are not a frustrating way to learn the game: the piñata slips a [BOOST] into its volleys, aimed at
 * the middle of the catch zone.
 *
 * The even pace is the goal spread over the round (a third of the time, a third of the goal). Help
 * starts once [START] of the round has gone and the player is more than [SLACK] of the goal behind
 * that pace, and grows to full at [FULL] behind. It eases off as they catch up, never comes after
 * the goal, and fades out over the parties ([strength]): full in the first, none in the last.
 * A player on pace (any perfect run) never gets it, so the goals' balance is unaffected.
 */
object CatchUp {
    /** The treat the help throws: the biggest plain boost. */
    val BOOST = TreatKind.GOLDEN_CANDY

    /** Share of help per party, 1-based. */
    private val STRENGTH = floatArrayOf(1f, 0.7f, 0.45f, 0.25f, 0.1f, 0f)

    /** No help before this share of the round has gone. */
    const val START = 0.3f

    /** Behind the even pace by this share of the goal before any help… */
    const val SLACK = 0.15f

    /** …and full help from this far behind. */
    const val FULL = 0.4f

    /** At full help, the chance that a volley carries a boost. */
    const val MAX_CHANCE = 0.6f

    fun strength(partyNumber: Int): Float = STRENGTH.getOrElse(partyNumber - 1) { 0f }

    /**
     * Chance (0..1) that the next volley carries a [BOOST].
     *
     * @param timeUsed share of the round gone, 0..1.
     */
    fun chance(partyNumber: Int, timeUsed: Float, sweetness: Int, goal: Int): Float {
        if (goal <= 0 || sweetness >= goal || timeUsed < START) return 0f
        val deficit = timeUsed.coerceAtMost(1f) - sweetness.toFloat() / goal
        val need = ((deficit - SLACK) / (FULL - SLACK)).coerceIn(0f, 1f)
        return MAX_CHANCE * strength(partyNumber) * need
    }
}
