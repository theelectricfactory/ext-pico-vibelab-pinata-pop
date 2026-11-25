package com.pico.theelectricfactory.vibelab.game

import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.domain.model.Vec3
import kotlin.math.PI
import kotlin.math.atan2

/**
 * A small "product shot" rig on top of the room's own light. In the Mixed stage the system lights
 * PBR materials from the real room (image-based lighting), which keeps the piñata and the sweets
 * grounded but flat; two directional lights add shape:
 *
 * - **Key**: warm, from above and behind the player, straight ahead (both sides of the V), so the crepe
 *   layers and the crack between pieces read, and the sweets catch a highlight in flight.
 * - **Rim**: cool and dimmer, from above and behind the piñata, outlining it against the room.
 *
 * No shadows; two directional lights are well inside the SDK's budget. Intensities are in lux:
 * change them here.
 */
class StageLights(root: Entity) {
    private val key = light(KEY_COLOR, KEY_LUX).also { root.addChild(it) }
    private val rim = light(RIM_COLOR, RIM_LUX).also { root.addChild(it) }

    /** Points both lights relative to where the player faces (the piñata's axis). */
    fun aim(forward: Vec3) {
        val yaw = atan2(-forward.x, -forward.z)
        // A light shines along its entity's -Z: turn it about Y, then tip it down about X.
        key.components[TransformComponent::class.java]?.quaternion =
            Quat(Vector3.UP, yaw + KEY_TURN) * Quat(X_AXIS, -KEY_ELEVATION)
        // From behind the piñata, shining back towards the player.
        rim.components[TransformComponent::class.java]?.quaternion =
            Quat(Vector3.UP, yaw + PI.toFloat() + RIM_TURN) * Quat(X_AXIS, -RIM_ELEVATION)
    }

    private fun light(color: Color4, lux: Float) =
        Entity().apply { components.set(DirectionalLightComponent(color, lux, false)) }

    private companion object {
        val X_AXIS = Vector3(1f, 0f, 0f)

        // Kept low: much brighter, on top of the room's light, they wash the crepe out to pastel next
        // to the saturated UI.
        val KEY_COLOR = Color4(1f, 0.96f, 0.9f, 1f)
        // Straight from behind the player, so both arms of the V (the piñata on the right, the 3D
        // title over the panel on the left, each facing the player) catch it alike. Turned towards
        // the piñata (it was −25° at 450 lux) the title got ~30% less and looked dull; 520 lux keeps
        // the piñata as lit as it was.
        const val KEY_LUX = 520f
        const val KEY_ELEVATION = (50.0 * PI / 180.0).toFloat()
        /** Negative turns it to the player's right. */
        const val KEY_TURN = 0f

        val RIM_COLOR = Color4(0.82f, 0.88f, 1f, 1f)
        const val RIM_LUX = 250f
        const val RIM_ELEVATION = (35.0 * PI / 180.0).toFloat()
        const val RIM_TURN = (20.0 * PI / 180.0).toFloat()
    }
}
