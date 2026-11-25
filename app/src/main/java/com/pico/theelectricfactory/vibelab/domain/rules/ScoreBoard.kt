package com.pico.theelectricfactory.vibelab.domain.rules

import com.pico.theelectricfactory.vibelab.domain.model.TreatCategory
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind

/** What a single catch did, for signs, sounds and the HUD. */
data class CatchResult(
    val kind: TreatKind,
    /** Change to sweetness, after the multiplier and the floor at zero; can be negative. */
    val delta: Int,
    /** Non-null when this catch completed a streak of [STREAK_LENGTH]; the bonus is in [delta]. */
    val streak: Int?,
    /** True when this catch started (or restarted) a sugar rush. */
    val startedSugarRush: Boolean,
    /** True when sugar rush doubled this catch. */
    val doubled: Boolean,
)

/**
 * Sweetness, streaks and sugar rush for one round. Pure state, advanced by [tick] and [onCatch].
 *
 * - Sweets and super treats add their points; while a sugar rush runs, positive points double.
 * - Every [STREAK_LENGTH] catches in a row without a yucky catch or a dropped sweet adds
 *   [STREAK_BONUS] (the sign "Streak x5! +10").
 * - Yucky catches subtract and break the streak; sweetness never goes below zero.
 */
class ScoreBoard {
    var sweetness: Int = 0
        private set

    var streak: Int = 0
        private set

    var bestStreak: Int = 0
        private set

    var coins: Int = 0
        private set

    var treatsCaught: Int = 0
        private set

    /** Seconds of sugar rush left; 0 when inactive. */
    var sugarRushLeft: Float = 0f
        private set

    val sugarRushActive: Boolean
        get() = sugarRushLeft > 0f

    fun tick(dt: Float) {
        sugarRushLeft = (sugarRushLeft - dt).coerceAtLeast(0f)
    }

    fun onCatch(kind: TreatKind): CatchResult {
        if (kind.isYucky) {
            streak = 0
            val before = sweetness
            sweetness = (sweetness + kind.points).coerceAtLeast(0)
            return CatchResult(kind, sweetness - before, streak = null, startedSugarRush = false, doubled = false)
        }

        treatsCaught++
        if (kind == TreatKind.GOLD_COIN) coins++
        val doubled = sugarRushActive && kind.points > 0
        var delta = if (doubled) kind.points * 2 else kind.points

        streak++
        bestStreak = maxOf(bestStreak, streak)
        val completedStreak = streak.takeIf { it % STREAK_LENGTH == 0 }
        if (completedStreak != null) delta += STREAK_BONUS

        val startedRush = kind == TreatKind.RAINBOW_STAR
        if (startedRush) sugarRushLeft = SUGAR_RUSH_SECONDS

        sweetness += delta
        return CatchResult(kind, delta, completedStreak, startedRush, doubled)
    }

    /** A sweet or super treat hit the floor: the streak is over. Dodged yucky items are free. */
    fun onDropped(kind: TreatKind) {
        if (kind.category != TreatCategory.YUCKY) streak = 0
    }

    companion object {
        const val STREAK_LENGTH = 5
        const val STREAK_BONUS = 10
        const val SUGAR_RUSH_SECONDS = 6f
    }
}
