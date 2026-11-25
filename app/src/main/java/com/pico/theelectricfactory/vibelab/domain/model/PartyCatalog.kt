package com.pico.theelectricfactory.vibelab.domain.model

import com.pico.theelectricfactory.vibelab.domain.model.TreatKind.GOLDEN_CANDY
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind.GOLD_COIN
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind.GUMMY_BEAR
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind.HARD_CANDY
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind.JELLY
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind.MARSHMALLOW
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind.RAINBOW_STAR
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind.RUBBER_SPIDER
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind.SPROUT
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind.WHOOPEE_CUSHION

/**
 * The six parties, one per piñata. Each party adds speed, volley size or a new surprise.
 *
 * Goals sit at about 40 % of a perfect run (every good treat caught, every yucky one dodged),
 * with super treats (coins, golden candy, rainbow stars) coming often from the first party, so
 * three stars (goal + 50 %) still need most of them. Keep each goal between 35 % and 50 % of a
 * perfect run when changing any number here.
 */
object PartyCatalog {
    private val sweets = mapOf(GUMMY_BEAR to 30, MARSHMALLOW to 25, JELLY to 25, HARD_CANDY to 20)

    val parties: List<Party> =
        listOf(
            Party(
                number = 1, shape = PinataShape.STAR, goal = 270, durationSeconds = 60,
                volleyIntervalStart = 2.6f, volleyIntervalEnd = 2.0f, volleySize = 2..3,
                flightSeconds = 1.35f,
                mix = sweets + mapOf(GOLD_COIN to 14, GOLDEN_CANDY to 4, RAINBOW_STAR to 4, SPROUT to 6),
            ),
            Party(
                number = 2, shape = PinataShape.DONKEY, goal = 400, durationSeconds = 60,
                volleyIntervalStart = 2.4f, volleyIntervalEnd = 1.8f, volleySize = 2..4,
                flightSeconds = 1.3f,
                mix = sweets + mapOf(GOLD_COIN to 14, GOLDEN_CANDY to 5, RAINBOW_STAR to 4, SPROUT to 8),
            ),
            Party(
                number = 3, shape = PinataShape.DONUT, goal = 540, durationSeconds = 75,
                volleyIntervalStart = 2.3f, volleyIntervalEnd = 1.7f, volleySize = 2..4,
                flightSeconds = 1.25f,
                mix = sweets + mapOf(GOLD_COIN to 14, GOLDEN_CANDY to 5, RAINBOW_STAR to 5,
                    SPROUT to 8, RUBBER_SPIDER to 5),
            ),
            Party(
                number = 4, shape = PinataShape.CUPCAKE, goal = 850, durationSeconds = 80,
                volleyIntervalStart = 2.1f, volleyIntervalEnd = 1.5f, volleySize = 3..5,
                flightSeconds = 1.15f,
                mix = sweets + mapOf(GOLD_COIN to 14, GOLDEN_CANDY to 6, RAINBOW_STAR to 5,
                    SPROUT to 8, RUBBER_SPIDER to 6, WHOOPEE_CUSHION to 5),
            ),
            Party(
                number = 5, shape = PinataShape.HEART, goal = 1460, durationSeconds = 90,
                volleyIntervalStart = 1.9f, volleyIntervalEnd = 1.3f, volleySize = 4..6,
                flightSeconds = 1.05f,
                mix = sweets + mapOf(GOLD_COIN to 14, GOLDEN_CANDY to 6, RAINBOW_STAR to 6,
                    SPROUT to 10, RUBBER_SPIDER to 8, WHOOPEE_CUSHION to 7),
            ),
            Party(
                number = 6, shape = PinataShape.CROWN, goal = 1860, durationSeconds = 90,
                volleyIntervalStart = 1.8f, volleyIntervalEnd = 1.2f, volleySize = 4..7,
                flightSeconds = 1.0f,
                mix = sweets + mapOf(GOLD_COIN to 15, GOLDEN_CANDY to 7, RAINBOW_STAR to 7,
                    SPROUT to 10, RUBBER_SPIDER to 9, WHOOPEE_CUSHION to 8),
                pinataScale = 1.4f,
            ),
        )

    val count: Int
        get() = parties.size

    /** @param number 1-based party number. */
    fun party(number: Int): Party = parties[number - 1]
}
