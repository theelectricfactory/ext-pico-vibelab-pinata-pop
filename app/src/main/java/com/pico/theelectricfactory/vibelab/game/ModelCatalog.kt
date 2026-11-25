package com.pico.theelectricfactory.vibelab.game

import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.domain.model.PinataShape
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind

/**
 * One mesh node inside a .glb under `app/src/main/assets/`.
 *
 * [center] and [size] are the node's local bounds, so the game can pivot it on
 * its centre and scale it to a target size without reading bounds at runtime. Re-measure them
 * after replacing a model.
 */
data class ModelRef(val file: String, val node: String, val center: Vector3, val size: Vector3) {
    val maxDimension: Float
        get() = maxOf(size.x, size.y, size.z)
}

/**
 * A delivered piñata (`assets/models/pinatas/<name>.glb`): root `<name>` with one child
 * `<name>_cuerpo`, pivot at the base of the body. The rope is not in the model: [PartyWorld] makes
 * it in code so the piñata can swing on it.
 *
 * [width] and [height] are the body's bounds in the model's own meters; [hookY] is where a rope
 * hanging down the vertical centre axis (x = z = 0) first meets the body, found by casting a ray
 * straight down through the mesh. It is lower than [height] where the outline dips: the heart's
 * notch, the donkey's back behind its raised head, the cherry under the cupcake's stem. Measure
 * the exact axis, not the highest point near it: on a slope that is centimetres too high, and the
 * rope stops short. Re-measure all three after replacing a model.
 */
data class PinataRef(val name: String, val width: Float, val height: Float, val hookY: Float) {
    val file: String
        get() = "models/pinatas/$name.glb"

    val maxDimension: Float
        get() = maxOf(width, height)
}

/** The 3D title logo: one mesh, pivot at its base centre, front +Z; bounds in its own meters. */
data class TitleRef(val file: String, val node: String, val width: Float, val height: Float, val depth: Float)

private fun v(x: Float, y: Float, z: Float) = Vector3(x, y, z)

/**
 * Which model each treat and piñata uses, and how big it appears in the room.
 *
 * Real candy is 4–11 cm, too small to read at 1.6 m, so every treat is scaled to [TREAT_SIZE]
 * on its longest side: chunky enough to read at a glance and to hit easily.
 */
object ModelCatalog {
    /** Longest side of a treat in the room, meters. */
    const val TREAT_SIZE = 0.12f

    /** Longest side of a regular piñata's body in the room, meters (the finale is bigger). */
    const val PINATA_SIZE = 0.7f

    private const val CARAMEL = "models/candy/caramel_candies.glb"
    private const val BEARS = "models/candy/jelly_bear.glb"
    private const val JELLY = "models/candy/jelly_candies.glb"
    private const val MALLOWS = "models/candy/marshmallows.glb"
    private const val GEN = "models/generated"

    private val bear = v(0.0404f, 0.0228f, 0.0302f)
    private val bearCenter = v(0f, 0.0114f, 0f)

    val treats: Map<TreatKind, List<ModelRef>> =
        mapOf(
            TreatKind.GUMMY_BEAR to listOf("blue", "green", "orange", "pink", "purple", "yellow").map {
                ModelRef(BEARS, "gummy_bear_$it", bearCenter, bear)
            },
            TreatKind.MARSHMALLOW to listOf(
                ModelRef(MALLOWS, "swirl_marshmallow", v(0f, 0.0274f, -0.0001f), v(0.0989f, 0.0547f, 0.0966f)),
                ModelRef(MALLOWS, "spiral_marshmallow", v(0f, 0.0273f, 0f), v(0.0838f, 0.0542f, 0.0544f)),
                ModelRef(MALLOWS, "flower_marshmallow", v(0f, 0.0189f, 0f), v(0.0948f, 0.0378f, 0.0976f)),
            ),
            TreatKind.JELLY to listOf(
                ModelRef(JELLY, "blue_jelly", v(0f, 0.0114f, 0f), v(0.0776f, 0.0229f, 0.0776f)),
                ModelRef(JELLY, "jelly_cherries", v(0f, 0.0111f, 0f), v(0.0773f, 0.0225f, 0.0862f)),
            ),
            TreatKind.HARD_CANDY to listOf(
                ModelRef(CARAMEL, "citrus_slice_candy", v(-0.0026f, 0.0157f, -0.0027f), v(0.1104f, 0.0314f, 0.0634f)),
                ModelRef(CARAMEL, "peppermint_candy", v(0f, 0.0155f, 0f), v(0.1113f, 0.0310f, 0.1113f)),
                ModelRef(CARAMEL, "butterscotch_candy", v(0f, 0.0164f, 0f), v(0.1106f, 0.0327f, 0.1112f)),
            ),
            TreatKind.GOLD_COIN to listOf(ModelRef("$GEN/gold_coin.glb", "gold_coin", Vector3.ZERO, v(0.11f, 0.11f, 0.0168f))),
            TreatKind.GOLDEN_CANDY to listOf(ModelRef("$GEN/golden_candy.glb", "golden_candy", Vector3.ZERO, v(0.2f, 0.08f, 0.08f))),
            TreatKind.RAINBOW_STAR to listOf(ModelRef("$GEN/rainbow_star.glb", "rainbow_star", v(0f, 0.0065f, 0f), v(0.1293f, 0.123f, 0.032f))),
            TreatKind.SPROUT to listOf(ModelRef("$GEN/sprout.glb", "sprout", v(0f, 0.0053f, 0.0019f), v(0.0899f, 0.0933f, 0.0905f))),
            TreatKind.RUBBER_SPIDER to listOf(ModelRef("$GEN/rubber_spider.glb", "rubber_spider", v(0f, -0.0019f, 0.0009f), v(0.1434f, 0.059f, 0.0977f))),
            TreatKind.WHOOPEE_CUSHION to listOf(ModelRef("$GEN/whoopee_cushion.glb", "whoopee_cushion", v(0f, 0f, -0.019f), v(0.14f, 0.0448f, 0.178f))),
        )

    val pinatas: Map<PinataShape, PinataRef> =
        mapOf(
            PinataShape.STAR to PinataRef("pinata_estrella", width = 1.0861f, height = 1.0371f, hookY = 1.0255f),
            PinataShape.DONKEY to PinataRef("pinata_burro", width = 1.2315f, height = 1.4238f, hookY = 0.8342f),
            PinataShape.DONUT to PinataRef("pinata_dona", width = 1.0437f, height = 1.0546f, hookY = 1.0459f),
            PinataShape.CUPCAKE to PinataRef("pinata_cupcake", width = 0.9796f, height = 1.4411f, hookY = 1.2767f),
            PinataShape.HEART to PinataRef("pinata_corazon", width = 1.1049f, height = 1.2189f, hookY = 1.0635f),
            PinataShape.CROWN to PinataRef("pinata_corona", width = 1.1670f, height = 1.1578f, hookY = 1.1525f),
        )

    val TITLE = TitleRef("models/title/titulo_pinata_pop.glb", "titulo_pinata_pop", width = 1.9933f, height = 1.3225f, depth = 0.3899f)

    val files: Set<String>
        get() = treats.values.flatten().map { it.file }.toSet() + pinatas.values.map { it.file } + TITLE.file
}
