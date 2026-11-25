package com.pico.theelectricfactory.vibelab.game

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.controller.ControllerTrackingProvider
import com.pico.spatial.tracking.hand.HandJoint
import com.pico.spatial.tracking.hand.HandPose
import com.pico.spatial.tracking.hand.HandTrackingProvider
import com.pico.spatial.tracking.hmd.HMDTrackingProvider

/** Which physical thing is catching on one side. */
enum class Catcher { NONE, HAND, CONTROLLER }

/**
 * One side's catcher this frame, in Stage space: [position] is the palm (or the controller's ring),
 * where a caught treat flies to; [contacts] are every point that counts as touching a treat — for a
 * hand the palm and all five fingertips (not the wrist: a sweet brushing the forearm is no catch).
 */
class CatchPoint {
    var catcher: Catcher = Catcher.NONE
        internal set
    val position = MutableVec()

    /** The palm's orientation (its local Y is the palm's normal), or the controller's. */
    var rotation: Quat = Quat()
        internal set
    val contacts = Array(MAX_CONTACTS) { MutableVec() }
    var contactCount = 0
        internal set

    val active: Boolean
        get() = catcher != Catcher.NONE

    /** True if any contact point comes within [reach] of the segment [from]→[to] a treat just flew. */
    fun touches(from: MutableVec, to: MutableVec, reach: Float): Boolean {
        val r2 = reach * reach
        for (i in 0 until contactCount) if (contacts[i].distanceSquaredToSegment(from, to) <= r2) return true
        return false
    }

    companion object {
        const val MAX_CONTACTS = 8
    }
}

/**
 * Hands, controllers and head, read straight from the tracking providers each frame — never
 * through Compose state (the 2D→3D round trip adds latency, see the plugin's ECS rules).
 *
 * The providers report world space; every pose is converted into [space] (the party's root
 * entity) so it matches where the world draws things. Used raw, hands and head sat in a different
 * frame than the treats and the piñata, offset from the real hands by however far the Stage's
 * anchor is from the tracking origin.
 *
 * Tracked hands win; a controller fills in for a side whose hand is not seen. All three providers
 * need Full Space, which the Stage provides; until it does they simply report no data.
 */
class HandInput {
    private val hands = HandTrackingProvider()
    private val controllers = ControllerTrackingProvider()
    private val head = HMDTrackingProvider()

    val left = CatchPoint()
    val right = CatchPoint()

    /** The entity whose local space every pose is reported in (the party's root); set once it exists. */
    var space: Entity? = null

    /** Eye position and look direction, Stage space. */
    var headPosition: Vector3 = Vector3(0f, DEFAULT_EYE_HEIGHT, 0f)
        private set
    var headForward: Vector3 = Vector3(0f, 0f, -1f)
        private set
    private var headSeen = false

    /** True once the headset has reported a real pose. */
    val hasHead: Boolean
        get() = headSeen

    fun start() {
        hands.start()
        controllers.start()
        head.start()
    }

    /** Starts hand tracking again: it reports no hands until the player has allowed it. */
    fun restartHands() {
        hands.stop()
        hands.start()
    }

    fun stop() {
        hands.stop()
        controllers.stop()
        head.stop()
    }

    /** Refreshes [left], [right] and the head pose. Main thread, once per frame. */
    fun update() {
        val pose = head.latestData.hmdPose
        // Before the first sample the provider reports the origin; a real head is never at the floor.
        if (pose.position.y > 0.3f) {
            headSeen = true
            headPosition = toSpace(pose.position)
            headForward = toSpace(pose.rotation).rotateVector(FORWARD)
        }
        val handData = hands.latestData
        val pads = controllers.latestData
        // Each side is read on its own, so both hands (or a hand and a controller) catch at once.
        read(left, handData.left, pads.left?.position, pads.left?.rotation)
        read(right, handData.right, pads.right?.position, pads.right?.rotation)
    }

    private fun read(point: CatchPoint, hand: HandPose?, pad: Vector3?, padRotation: Quat?) {
        when {
            hand != null -> {
                point.catcher = Catcher.HAND
                val palm = hand[HandJoint.Index.PALM]
                point.position.set(toSpace(palm.position))
                point.rotation = toSpace(palm.rotation)
                HAND_CONTACTS.forEachIndexed { i, joint -> point.contacts[i].set(toSpace(hand[joint].position)) }
                point.contactCount = HAND_CONTACTS.size
            }
            pad != null -> {
                point.catcher = Catcher.CONTROLLER
                // Catch a little ahead of the grip, where the controller's ring is.
                val at = toSpace(pad)
                val turn = padRotation?.let { toSpace(it) } ?: Quat()
                point.rotation = turn
                val ahead = turn.rotateVector(FORWARD)
                point.position.set(at.x + ahead.x * 0.05f, at.y + ahead.y * 0.05f, at.z + ahead.z * 0.05f)
                point.contacts[0].set(point.position.x, point.position.y, point.position.z)
                point.contactCount = 1
            }
            else -> {
                point.catcher = Catcher.NONE
                point.contactCount = 0
            }
        }
    }

    /** World → [space]. */
    private fun toSpace(p: Vector3): Vector3 = space?.convertPositionFrom(p, null) ?: p

    private fun toSpace(q: Quat): Quat = space?.convertRotationFrom(q, null) ?: q

    private companion object {
        val FORWARD = Vector3(0f, 0f, -1f)

        /** The joints that count as touching: the palm and the fingertips (not the wrist). */
        val HAND_CONTACTS =
            listOf(
                HandJoint.Index.PALM,
                HandJoint.Index.THUMB_TIP,
                HandJoint.Index.INDEX_TIP,
                HandJoint.Index.MIDDLE_TIP,
                HandJoint.Index.RING_TIP,
                HandJoint.Index.LITTLE_TIP,
            )
        const val DEFAULT_EYE_HEIGHT = 1.6f
    }
}

/** A reusable mutable vector, so per-frame code does not allocate (see the plugin pitfalls). */
class MutableVec(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(v: Vector3) = set(v.x, v.y, v.z)

    fun set(x: Float, y: Float, z: Float): MutableVec {
        this.x = x
        this.y = y
        this.z = z
        return this
    }

    fun distanceSquared(x: Float, y: Float, z: Float): Float {
        val dx = this.x - x
        val dy = this.y - y
        val dz = this.z - z
        return dx * dx + dy * dy + dz * dz
    }

    /** Squared distance from this point to the segment [a]→[b]. */
    fun distanceSquaredToSegment(a: MutableVec, b: MutableVec): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val abz = b.z - a.z
        val len2 = abx * abx + aby * aby + abz * abz
        val t = if (len2 < 1e-8f) 0f else (((x - a.x) * abx + (y - a.y) * aby + (z - a.z) * abz) / len2).coerceIn(0f, 1f)
        return distanceSquared(a.x + abx * t, a.y + aby * t, a.z + abz * t)
    }

    fun toVector3() = Vector3(x, y, z)
}
