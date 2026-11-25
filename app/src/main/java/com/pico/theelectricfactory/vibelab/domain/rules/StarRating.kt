package com.pico.theelectricfactory.vibelab.domain.rules

/**
 * Stars for a finished party: one for the goal, two for goal + 25 %,
 * three for goal + 50 %. Missing the goal earns none.
 */
object StarRating {
    const val TWO_STAR_BONUS = 0.25f
    const val THREE_STAR_BONUS = 0.50f

    fun starsFor(sweetness: Int, goal: Int): Int {
        require(goal > 0)
        return (3 downTo 1).firstOrNull { sweetness >= sweetnessFor(it, goal) } ?: 0
    }

    /** Sweetness needed for [stars] (1..3). */
    fun sweetnessFor(stars: Int, goal: Int): Int =
        when (stars) {
            1 -> goal
            2 -> threshold(goal, TWO_STAR_BONUS)
            3 -> threshold(goal, THREE_STAR_BONUS)
            else -> throw IllegalArgumentException("stars must be 1..3, was $stars")
        }

    // Integer maths on purpose: 125 % of 200 must be exactly 250, not 249.99997.
    private fun threshold(goal: Int, bonus: Float): Int = goal + (goal * (bonus * 100).toInt() + 99) / 100
}
