package com.pico.theelectricfactory.vibelab.game

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * The catch area, drawn as part of the game: one thin candy ring
 * per hand, lying in the palm's plane, around the area the catch test really uses (the contacts'
 * spread plus the reach). A ring hides nothing of the real hand inside it.
 *
 * It stays faint, brightens and swells a little as a good treat comes within reach (so the player
 * learns where to put their hand), and flashes on a catch: gold for a super treat, white for a
 * sweet, violet for a yucky one. Shown in the countdown and in play.
 */
class CatchRing(private val root: Entity) {
    private inner class Ring {
        val material = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply { setBaseColor(IDLE_COLOR); setOpacity(IDLE_OPACITY) }
        val holder = Entity().apply { enabled = false; root.addChild(this) }
        val mesh = ModelEntity(torus, material).apply {
            components[TransformComponent::class.java]?.quaternion = upright
            holder.addChild(this)
        }
        var radius = 0f
        var near = 0f
        var flash = 0f
        var flashColor = IDLE_COLOR
        var shownOpacity = IDLE_OPACITY
        var tinted = false
    }

    private val torus = MeshResource.createTorus(RADIUS + TUBE, RADIUS - TUBE)

    /** Turns the torus so it lies in its holder's XZ plane (the palm's), whichever plane it is built in. */
    private val upright: Quat =
        torus.getBoundingBox().halfExtent.let { e ->
            val thin = minOf(e.x, e.y, e.z)
            when (thin) {
                e.y -> Quat()
                e.z -> Quat(X_AXIS, HALF_PI)
                else -> Quat(Z_AXIS, HALF_PI)
            }
        }

    private val rings = List(2) { Ring() }
    private val centre = MutableVec()

    /**
     * Places and lights each side's ring. [nearest] is, per side, how far the closest good treat
     * still in flight is from that hand (m; a large number for none).
     */
    fun update(dt: Float, points: Array<CatchPoint>, reach: (CatchPoint) -> Float, nearest: FloatArray, visible: Boolean) {
        points.forEachIndexed { side, point ->
            val ring = rings[side]
            val on = visible && point.active && point.contactCount > 0
            if (ring.holder.enabled != on) {
                ring.holder.enabled = on
                if (on) ring.radius = 0f
            }
            if (!on) return@forEachIndexed

            // Centre and spread of the contacts: the ring encloses all of them plus the reach.
            centre.set(0f, 0f, 0f)
            for (i in 0 until point.contactCount) {
                val c = point.contacts[i]
                centre.set(centre.x + c.x, centre.y + c.y, centre.z + c.z)
            }
            val n = point.contactCount.toFloat()
            centre.set(centre.x / n, centre.y / n, centre.z / n)
            var spread = 0f
            for (i in 0 until point.contactCount) spread = maxOf(spread, sqrt(point.contacts[i].distanceSquared(centre.x, centre.y, centre.z)))
            val target = spread + reach(point)
            // Smoothed, so finger twitches do not make it breathe.
            ring.radius = if (ring.radius == 0f) target else ring.radius + (target - ring.radius) * (1f - kotlin.math.exp(-dt * RADIUS_RATE))

            val wantNear = (1f - ((nearest[side] - ring.radius) / NEAR_RANGE)).coerceIn(0f, 1f)
            ring.near += (wantNear - ring.near) * (1f - kotlin.math.exp(-dt * NEAR_RATE))
            ring.flash = (ring.flash - dt / FLASH_SECONDS).coerceAtLeast(0f)

            val swell = 1f + NEAR_SWELL * ring.near + FLASH_SWELL * ring.flash
            ring.holder.components[TransformComponent::class.java]?.apply {
                position = centre.toVector3()
                quaternion = point.rotation
                scaleVector = Vector3(ring.radius / RADIUS * swell)
            }

            // Material writes only when they show: opacity in small steps, colour on flash edges.
            val opacity = (IDLE_OPACITY + (NEAR_OPACITY - IDLE_OPACITY) * ring.near).coerceAtLeast(FLASH_OPACITY * ring.flash)
            if (abs(opacity - ring.shownOpacity) > OPACITY_STEP) {
                ring.material.setOpacity(opacity)
                ring.shownOpacity = opacity
            }
            val tinted = ring.flash > 0.25f
            if (tinted != ring.tinted) {
                ring.material.setBaseColor(if (tinted) ring.flashColor else IDLE_COLOR)
                ring.tinted = tinted
            }
        }
    }

    /** A catch on [side] (0 left, 1 right). */
    fun flash(side: Int, kind: Flash) {
        val ring = rings.getOrNull(side) ?: return
        ring.flash = 1f
        ring.flashColor =
            when (kind) {
                Flash.SUPER -> GOLD
                Flash.SWEET -> WHITE
                Flash.YUCKY -> VIOLET
            }
        ring.tinted = false // re-tinted on the next update
    }

    enum class Flash { SWEET, SUPER, YUCKY }

    fun hide() = rings.forEach { it.holder.enabled = false }

    private companion object {
        val X_AXIS = Vector3(1f, 0f, 0f)
        val Z_AXIS = Vector3(0f, 0f, 1f)
        const val HALF_PI = (Math.PI / 2).toFloat()

        /** The mesh's own size; each ring is scaled to its hand. Tube half-thickness: 3 mm. */
        const val RADIUS = 0.15f
        const val TUBE = 0.003f

        const val RADIUS_RATE = 12f
        const val NEAR_RATE = 10f

        /** A treat starts lighting the ring this far (m) outside it. */
        const val NEAR_RANGE = 0.45f
        const val NEAR_SWELL = 0.08f
        const val FLASH_SWELL = 0.18f
        const val FLASH_SECONDS = 0.35f

        const val IDLE_OPACITY = 0.28f
        const val NEAR_OPACITY = 0.8f
        const val FLASH_OPACITY = 1f
        const val OPACITY_STEP = 0.03f

        // Blush, Yellow, White, Purple
        val IDLE_COLOR = Color4(1f, 0.69f, 0.78f, 1f)
        val GOLD = Color4(1f, 0.82f, 0.25f, 1f)
        val WHITE = Color4(1f, 1f, 1f, 1f)
        val VIOLET = Color4(0.61f, 0.42f, 1f, 1f)
    }
}
