package com.pico.theelectricfactory.vibelab.domain.model

/** How a treat reads mid-air, and what catching it does. */
enum class TreatCategory {
    /** Bright and colourful: adds sweetness. */
    SWEET,

    /** Gold or rainbow: a big boost or a power-up. */
    SUPER,

    /** Duller, wobbles in flight: takes sweetness away if caught. */
    YUCKY,
}

/**
 * Everything the piñata can throw, and what each is worth.
 *
 * [points] is what a catch adds (negative for yucky surprises) before any sugar-rush multiplier.
 */
enum class TreatKind(val category: TreatCategory, val points: Int) {
    GUMMY_BEAR(TreatCategory.SWEET, 5),
    MARSHMALLOW(TreatCategory.SWEET, 5),
    JELLY(TreatCategory.SWEET, 5),
    HARD_CANDY(TreatCategory.SWEET, 10),

    GOLD_COIN(TreatCategory.SUPER, 25),
    GOLDEN_CANDY(TreatCategory.SUPER, 50),

    /** Worth nothing itself: starts a sugar rush, doubling sweetness for a few seconds. */
    RAINBOW_STAR(TreatCategory.SUPER, 0),

    SPROUT(TreatCategory.YUCKY, -10),
    RUBBER_SPIDER(TreatCategory.YUCKY, -15),
    WHOOPEE_CUSHION(TreatCategory.YUCKY, -20),
    ;

    val isYucky: Boolean
        get() = category == TreatCategory.YUCKY
}
