package com.pico.theelectricfactory.vibelab.domain.model

/** The piñatas, in party order — one per delivered model (`assets/models/pinatas/`). */
enum class PinataShape {
    STAR,
    DONKEY,
    DONUT,
    CUPCAKE,
    HEART,
    CROWN,
}

/**
 * One level. Everything that makes a later party harder lives here, so balancing is one table.
 *
 * @property number 1-based, as shown to the player ("Party 3").
 * @property goal sweetness needed for one star.
 * @property durationSeconds the round's timer.
 * @property volleyIntervalStart seconds between volleys when the round starts…
 * @property volleyIntervalEnd …and just before the last ten seconds; the gap shrinks linearly.
 * @property volleySize treats per volley at the start and at the end of the round.
 * @property flightSeconds how long a treat takes to reach the catch zone; lower is faster.
 * @property mix relative odds of each treat kind. Kinds absent from the map are never thrown.
 * @property pinataScale the finale piñata is bigger.
 */
data class Party(
    val number: Int,
    val shape: PinataShape,
    val goal: Int,
    val durationSeconds: Int,
    val volleyIntervalStart: Float,
    val volleyIntervalEnd: Float,
    val volleySize: IntRange,
    val flightSeconds: Float,
    val mix: Map<TreatKind, Int>,
    val pinataScale: Float = 1f,
) {
    init {
        require(number >= 1) { "Party numbers are 1-based" }
        require(goal > 0 && durationSeconds > 10) { "A party needs a goal and more than 10 s" }
        require(mix.values.all { it >= 0 } && mix.values.sum() > 0) { "Mix needs positive odds" }
    }
}
