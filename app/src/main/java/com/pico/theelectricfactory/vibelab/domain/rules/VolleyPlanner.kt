package com.pico.theelectricfactory.vibelab.domain.rules

import com.pico.theelectricfactory.vibelab.domain.model.Party
import com.pico.theelectricfactory.vibelab.domain.model.TreatCategory
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind
import kotlin.random.Random

/**
 * One treat in a volley.
 *
 * @property lateral where it lands across the catch zone, -1 (left) .. 1 (right).
 * @property vertical where it lands up/down the catch zone, -1 (low) .. 1 (high).
 * @property delay seconds after the volley starts; staggering keeps a volley readable.
 */
data class Throw(val kind: TreatKind, val lateral: Float, val vertical: Float, val delay: Float)

data class Volley(val throws: List<Throw>)

/**
 * Decides when the piñata throws and what. Deterministic for a given [random], so a whole party
 * can be replayed when balancing it.
 *
 * Pacing: the gap between volleys shrinks linearly from [Party.volleyIntervalStart] to
 * [Party.volleyIntervalEnd]; the last [FINALE_SECONDS] throw the biggest volleys, faster
 * (in the last 10 seconds the piñata throws its biggest volleys).
 *
 * Composition rules, so a volley is always fair and readable:
 * - at most one super treat per volley;
 * - yucky surprises never make up more than half of a volley;
 * - treats are spread across the zone, not stacked on one spot.
 */
class VolleyPlanner(private val party: Party, private val random: Random) {
    private val playSeconds = party.durationSeconds.toFloat()
    private val kinds = party.mix.filterValues { it > 0 }.keys.toList()
    private val weights = kinds.map { party.mix.getValue(it) }
    private val totalWeight = weights.sum()

    fun isFinale(elapsed: Float): Boolean = elapsed >= playSeconds - FINALE_SECONDS

    /** Seconds until the next volley, if one starts at [elapsed]. */
    fun intervalAt(elapsed: Float): Float {
        if (isFinale(elapsed)) return party.volleyIntervalEnd * FINALE_INTERVAL_FACTOR
        val progress = (elapsed / (playSeconds - FINALE_SECONDS)).coerceIn(0f, 1f)
        return party.volleyIntervalStart + (party.volleyIntervalEnd - party.volleyIntervalStart) * progress
    }

    fun sizeAt(elapsed: Float): IntRange {
        val range = party.volleySize
        if (isFinale(elapsed)) return range.last..(range.last + 1)
        val progress = (elapsed / (playSeconds - FINALE_SECONDS)).coerceIn(0f, 1f)
        // Early on, favour the small end; by the end of regular play, the full range.
        val top = range.first + ((range.last - range.first) * (0.5f + 0.5f * progress)).toInt()
        return range.first..maxOf(range.first, top)
    }

    /**
     * The volley thrown at [elapsed]. With [boostChance] > 0 ([CatchUp]), it may also carry a
     * [CatchUp.BOOST], on top of the one-super rule: it takes a yucky surprise's place if there is
     * one (else it is one more treat), and the lane nearest the middle, at mid height.
     */
    fun next(elapsed: Float, boostChance: Float = 0f): Volley {
        val size = sizeAt(elapsed).random(random)
        val picked = mutableListOf<TreatKind>()
        var supers = 0
        var yucky = 0
        while (picked.size < size) {
            val kind = pick()
            when {
                kind.category == TreatCategory.SUPER && supers >= 1 -> continue
                kind.isYucky && (yucky + 1) * 2 > size -> continue
            }
            if (kind.category == TreatCategory.SUPER) supers++
            if (kind.isYucky) yucky++
            picked += kind
        }
        // Drawn only when help is on, so a volley without it is the same as it always was.
        var boost = -1
        if (boostChance > 0f && random.nextFloat() < boostChance) {
            boost = picked.indexOfFirst { it.isYucky }
            if (boost >= 0) picked[boost] = CatchUp.BOOST else { picked += CatchUp.BOOST; boost = picked.lastIndex }
        }
        val count = picked.size
        // Even slots across the zone, jittered, then shuffled so position doesn't reveal kind.
        val lanes = (0 until count).map { i -> lane(i, count) }.shuffled(random).toMutableList()
        if (boost >= 0) {
            val middle = lanes.indices.minBy { kotlin.math.abs(lanes[it]) }
            lanes[middle] = lanes[boost].also { lanes[boost] = lanes[middle] }
        }
        val throws =
            picked.mapIndexed { i, kind ->
                val vertical = random.nextFloat() * 2f - 1f
                Throw(
                    kind = kind,
                    lateral = lanes[i],
                    vertical = if (i == boost) vertical * BOOST_HEIGHT else vertical,
                    delay = i * STAGGER_SECONDS,
                )
            }
        return Volley(throws)
    }

    private fun lane(i: Int, size: Int): Float {
        if (size == 1) return random.nextFloat() * 1.2f - 0.6f
        val slot = -1f + 2f * i / (size - 1)
        val jitter = (random.nextFloat() - 0.5f) * (1.6f / size)
        return (slot + jitter).coerceIn(-1f, 1f)
    }

    private fun pick(): TreatKind {
        var r = random.nextInt(totalWeight)
        for (i in kinds.indices) {
            r -= weights[i]
            if (r < 0) return kinds[i]
        }
        return kinds.last()
    }

    companion object {
        const val FINALE_SECONDS = 10f
        const val FINALE_INTERVAL_FACTOR = 0.8f
        const val STAGGER_SECONDS = 0.12f

        /** A boost lands within this share of the zone's half-height from its middle. */
        const val BOOST_HEIGHT = 0.3f
    }
}
