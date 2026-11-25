package com.pico.theelectricfactory.vibelab.domain.rules

import com.pico.theelectricfactory.vibelab.domain.model.Vec3

/**
 * Throw maths. Treats fly on a scripted arc under [GAME_GRAVITY] — lighter than real gravity, so
 * arcs are floaty and readable and stay under a normal ceiling — and only switch to the physics
 * engine (real gravity, bouncing off the room) once they get past the player.
 */
object Ballistics {
    /** m/s², pointing down. With real gravity a 1.2 s throw would peak ~1.4 m above the piñata. */
    const val GAME_GRAVITY = 3.0f

    private val gravity = Vec3(0f, -GAME_GRAVITY, 0f)

    /** The launch velocity that lands at [to] exactly [flightTime] seconds after leaving [from]. */
    fun launchVelocity(from: Vec3, to: Vec3, flightTime: Float): Vec3 {
        require(flightTime > 0f)
        // to = from + v·t + ½·g·t²  ⇒  v = (to − from − ½·g·t²) / t
        return (to - from - gravity * (0.5f * flightTime * flightTime)) / flightTime
    }

    fun positionAt(from: Vec3, velocity: Vec3, t: Float): Vec3 =
        from + velocity * t + gravity * (0.5f * t * t)

    fun velocityAt(velocity: Vec3, t: Float): Vec3 = velocity + gravity * t
}

/**
 * The area in front of the player where treats arrive — the catch zone, about chest height,
 * within arm's reach. Built by the game layer from the head pose at the start of each volley.
 *
 * @property center middle of the zone.
 * @property right unit vector to the player's right, level with the floor.
 * @property halfWidth / halfHeight extent of the zone in meters.
 */
data class CatchZone(
    val center: Vec3,
    val right: Vec3,
    val halfWidth: Float = 0.38f,
    val halfHeight: Float = 0.22f,
) {
    /** Where a [Throw] with the given lateral/vertical (-1..1) arrives. */
    fun target(lateral: Float, vertical: Float): Vec3 =
        center + right * (lateral * halfWidth) + Vec3(0f, vertical * halfHeight, 0f)

    companion object {
        /** Below the eyes, at the hands' natural height. */
        const val BELOW_EYES = 0.45f

        /** In front of the chest: arm's reach without stepping. */
        const val IN_FRONT = 0.42f

        /**
         * @param head eye position.
         * @param forward the way the player faces; only its horizontal part is used.
         */
        fun inFrontOf(head: Vec3, forward: Vec3): CatchZone {
            val flat = Vec3(forward.x, 0f, forward.z).normalized().let { if (it == Vec3.ZERO) Vec3(0f, 0f, -1f) else it }
            val right = Vec3(-flat.z, 0f, flat.x)
            val center = head + flat * IN_FRONT - Vec3(0f, BELOW_EYES, 0f)
            return CatchZone(center, right)
        }
    }
}
