package com.pico.theelectricfactory.vibelab.domain.model

import kotlin.math.sqrt

/**
 * A plain 3D vector in meters, so the game rules stay free of the Spatial SDK.
 * The game layer converts to and from the SDK's `Vector3` at the boundary.
 */
data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)

    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)

    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)

    operator fun div(s: Float) = Vec3(x / s, y / s, z / s)

    val length: Float
        get() = sqrt(x * x + y * y + z * z)

    /** Same direction, length 1; the zero vector stays zero. */
    fun normalized(): Vec3 = if (length == 0f) ZERO else this / length

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
    }
}
