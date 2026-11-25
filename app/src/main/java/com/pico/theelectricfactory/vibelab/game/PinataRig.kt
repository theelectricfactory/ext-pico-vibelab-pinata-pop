package com.pico.theelectricfactory.vibelab.game

import android.util.Log
import com.pico.spatial.core.ecs.BlendShapeControllerComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.domain.model.PinataShape
import com.pico.theelectricfactory.vibelab.domain.model.Vec3
import com.pico.theelectricfactory.vibelab.domain.rules.CrackPulse
import com.pico.theelectricfactory.vibelab.domain.rules.Swing
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The piñata as a physical thing in the room: its body, the rope it hangs from, how it moves and
 * how it answers the player.
 *
 * - **Rope**: made in code, tied to the real ceiling when the spatial mesh has found one above it
 *   (with a small mount where it meets it); otherwise [DEFAULT_ROPE] long, ending out of sight.
 * - **Motion**: a pendulum with a lagging body and torsion ([Swing]); anticipation before a throw
 *   (it leans back and squashes) and a fling with overshoot when it throws (a damped spring on
 *   [pose]); the happy spin, the sulk when a party is lost, and a burst for the last party.
 * - **Touch**: a hand (or controller) that hits the body pushes it according to how fast and
 *   where it hit, with a paper rustle, crepe scraps and a haptic tick.
 * - **Pieces**: each piñata is built from pieces (`<name>_pieza_NN`, origin at each centroid) that
 *   sit together as one body. Each volley cracks it open a little and it closes again
 *   ([CrackPulse]); winning the last party bursts it, the pieces flying out under gravity to land on
 *   the real floor.
 * - **Fringe**: every piece carries the fringe's shape keys; one set of weights, from the body's
 *   velocity in its own frame, drives them all ([Fringe]).
 *
 * Driven by [PartyWorld] on the main thread: [update] per simulation step, [touch] and
 * [lookForRoom] once per frame. Entities are created once and live under the world root.
 */
class PinataRig(
    private val root: Entity,
    private val library: ModelLibrary,
    private val sound: SoundBoard,
    private val confetti: Confetti,
    private val haptics: Haptics?,
    private val room: RoomColliders?,
    private val random: Random,
) {
    // ------------------------------------------------------------------ entities

    /** Where the rope is tied; the pendulum rotates this. */
    private val pivot = Entity().apply { root.addChild(this) }

    /** A unit-length cylinder, stretched to the rope's length in [refit]. */
    private val rope = ModelEntity(MeshResource.createCylinder(1f, ROPE_RADIUS), ropeMaterial()).apply { pivot.addChild(this) }

    /** The knot at the rope's end: the body lags, leans and twists here. */
    private val joint = Entity().apply { pivot.addChild(this) }

    /** Scales and spins the body about the knot; each model sits below it, offset by its hook. */
    private val holder = Entity().apply { joint.addChild(this) }

    /** A small ceiling plate where the rope meets a real ceiling. */
    private val mount =
        ModelEntity(MeshResource.createCylinder(MOUNT_HEIGHT, MOUNT_RADIUS), mountMaterial()).apply {
            enabled = false
            root.addChild(this)
        }

    /** One loaded piñata: its root (under the holder) and its pieces. */
    private class PinataModel(val root: Entity, val pieces: List<Piece>, val fringe: Fringe?, val center: Vector3) {
        /** Pieces thrown into the room by the burst (parented to the world root). */
        var scattered = false
    }

    /**
     * A piece: its home transform inside the model (to put it back exactly), how far it opens on a
     * crack (home − centre, times its factor) and the axis it tilts about.
     */
    private class Piece(val entity: Entity, val position: Vector3, val rotation: Quat, val scale: Vector3, val outward: Vector3) {
        var factor = CrackPulse.MIN_OPEN
        var tiltAxis = Vector3(1f, 0f, 0f)

        // Burst flight, Stage space.
        val pos = MutableVec()
        val vel = MutableVec()
        var spinAxis = Vector3(0f, 1f, 0f)
        var spinRate = 0f
        var spinAngle = 0f
        var flightRotation = Quat()
        var resting = false
    }

    private val models = mutableMapOf<PinataShape, PinataModel>()
    private var shape: PinataShape? = null
    private val crack = CrackPulse()
    private var crackShown = 0f

    // ------------------------------------------------------------------ layout

    /** Where the body's centre hangs at rest, Stage space. Panels are placed from this. */
    var rest = Vec3(0f, 1.8f, -1.6f)
        private set

    /** The body's centre right now, as it swings: where treats leave from. */
    var center = rest
        private set

    private var forward = Vec3(0f, 0f, -1f)
    private var right = Vec3(1f, 0f, 0f)
    private var yaw = 0f
    private var holderScale = 1f
    private var bodyRadius = 0.3f
    private var knotToCenter = 0.3f
    private var ropeLength = DEFAULT_ROPE
    private var anchor = Vec3(0f, 2.9f, -1.6f)
    private var ceilingY: Float? = null
    private var floorY = 0f

    /** Height (Stage y) of the real floor under the piñata: y = 0 until the room mesh finds it. */
    val floor: Float
        get() = floorY

    // ------------------------------------------------------------------ motion state

    private val swing = Swing()
    private var time = 0f
    private var windUp = 0f
    private var pose = 0f
    private var poseRate = 0f
    private var joy = 0f
    private var sulk = 0f
    private var burstClock = -1f
    private var roomTimer = 0f
    private var lastCenter = rest

    private class Side {
        val previous = MutableVec()
        var seen = false
        var cooldown = 0f
    }

    private val sides = arrayOf(Side(), Side())

    // ------------------------------------------------------------------ setup

    /** Hangs [newShape] at [scale] with its centre at [at], facing the player along [facing]. */
    fun hang(newShape: PinataShape, scale: Float, at: Vec3, facing: Vec3) {
        val ref = ModelCatalog.pinatas.getValue(newShape)
        forward = facing
        right = Vec3(-facing.z, 0f, facing.x)
        yaw = atan2(-facing.x, -facing.z)
        holderScale = ModelCatalog.PINATA_SIZE * scale / ref.maxDimension
        bodyRadius = 0.5f * minOf(ref.width, ref.height) * holderScale
        knotToCenter = (ref.hookY - ref.height / 2f) * holderScale
        rest = at
        center = at
        if (shape != newShape) {
            models[shape]?.let {
                mend(it)
                it.root.enabled = false
            }
            models.getOrPut(newShape) { load(ref) }.root.enabled = true
            shape = newShape
        }
        lastCenter = center
        // A new piñata is a new rope: look for the ceiling again from here.
        ceilingY = null
        roomTimer = 0f
        ropeLength = DEFAULT_ROPE
        refit()
    }

    /**
     * Clones a piñata under the holder, offset so the hook (not the base) sits on the knot, and
     * finds its pieces (home transforms, crack directions) and the fringe's shape keys on them.
     */
    private fun load(ref: PinataRef): PinataModel {
        val model = (library.instantiateWhole(ref.file, ref.name) ?: Entity()).also { hangBelowKnot(it, ref) }
        val found =
            model.getChildren()
                .filter { it.getName().startsWith("${ref.name}_pieza_") }
                .sortedBy { it.getName() }
                .mapNotNull { piece -> piece.components[TransformComponent::class.java]?.let { piece to it } }
        // The centre the pieces open away from: the mean of their home positions.
        val n = found.size.coerceAtLeast(1)
        val center = Vector3(
            found.sumOf { it.second.position.x.toDouble() }.toFloat() / n,
            found.sumOf { it.second.position.y.toDouble() }.toFloat() / n,
            found.sumOf { it.second.position.z.toDouble() }.toFloat() / n,
        )
        val pieces = found.map { (piece, t) ->
            Piece(
                piece,
                Vector3(t.position.x, t.position.y, t.position.z),
                Quat(t.quaternion),
                Vector3(t.scaleVector.x, t.scaleVector.y, t.scaleVector.z),
                Vector3(t.position.x - center.x, t.position.y - center.y, t.position.z - center.z),
            ).also { pickCrack(it) }
        }
        val fringe = Fringe.attach(pieces.map { it.entity })
        return PinataModel(model, pieces, fringe, center)
    }

    /** A fresh opening factor (the front opens most) and tilt axis for a piece's next crack. */
    private fun pickCrack(piece: Piece) {
        val o = piece.outward
        val len = sqrt(o.x * o.x + o.y * o.y + o.z * o.z).coerceAtLeast(1e-4f)
        // Model space: +Z faces the player, where the sweets come out.
        piece.factor = CrackPulse.openFactor(front = o.z / len, jitter = random.nextFloat())
        // Hinge about an axis across the opening direction.
        val r = Vector3(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, random.nextFloat() - 0.5f)
        val ax = o.y * r.z - o.z * r.y
        val ay = o.z * r.x - o.x * r.z
        val az = o.x * r.y - o.y * r.x
        val a = sqrt(ax * ax + ay * ay + az * az)
        piece.tiltAxis = if (a > 1e-5f) Vector3(ax / a, ay / a, az / a) else Vector3(1f, 0f, 0f)
    }

    private fun hangBelowKnot(model: Entity, ref: PinataRef) {
        holder.addChild(model)
        model.components[TransformComponent::class.java]?.position = Vector3(0f, -ref.hookY, 0f)
    }

    /** Re-ties the rope: pivot ROPE_LENGTH above the knot, which sits [knotToCenter] above [rest]. */
    private fun refit() {
        val knot = rest + Vec3(0f, knotToCenter, 0f)
        anchor = knot + Vec3(0f, ropeLength, 0f)
        pivot.components[TransformComponent::class.java]?.position = anchor.v()
        joint.components[TransformComponent::class.java]?.position = Vector3(0f, -ropeLength, 0f)
        // Past the knot into the body (no gap on a slope or when the body tilts), and a little into
        // the ceiling at the top.
        val length = ropeLength + ROPE_SINK
        rope.components[TransformComponent::class.java]?.apply {
            position = Vector3(0f, -length / 2f + ROPE_SINK / 2f, 0f)
            scaleVector = Vector3(1f, length + ROPE_SINK, 1f)
        }
        val tied = ceilingY != null
        mount.enabled = tied
        if (tied) mount.components[TransformComponent::class.java]?.position = Vector3(anchor.x, anchor.y - MOUNT_HEIGHT / 2f, anchor.z)
    }

    // ------------------------------------------------------------------ game events

    /** About to throw: it leans back, squashes, rattles and cracks open. */
    fun windUp() {
        windUp = WIND_UP
        swing.push(roll = (if (random.nextBoolean()) 1f else -1f) * (0.2f + random.nextFloat() * 0.15f), pitch = 0f)
        sound.playAt(Sfx.PINATA_RATTLE, center.v(), 0.8f)
        crackOpen()
    }

    /** Throws: flings forward with a stretch and overshoot, recoils on the rope, sheds a few scraps. */
    fun throwNow() {
        windUp = 0f
        poseRate += FLING
        swing.push(roll = (random.nextFloat() - 0.5f) * 0.2f, pitch = 0.3f, twist = (random.nextFloat() - 0.5f) * 0.8f)
        sound.playAt(Sfx.PINATA_THROW, center.v(), 0.6f)
        confetti.burst(center.v(), ConfettiPalette.CREPE, 3, speed = 0.5f, up = 0.1f, size = 1.6f)
        // The sweets are out: the crack closes again.
        crack.release()
    }

    /**
     * The shake before a volley: the pieces crack apart (the front, where the sweets come out,
     * most) and stay open until [throwNow] releases them. While it is closed, each piece gets a
     * fresh opening for the next one.
     */
    private fun crackOpen() {
        val model = models[shape] ?: return
        if (model.pieces.isEmpty() || model.scattered) return
        if (!crack.active) model.pieces.forEach { pickCrack(it) }
        crack.open()
    }


    /** Each piece at home, opened by [amount] of its crack. */
    private fun placeCracked(model: PinataModel, amount: Float) {
        model.pieces.forEach { piece ->
            piece.entity.components[TransformComponent::class.java]?.apply {
                val k = piece.factor * amount
                val o = piece.outward
                position = Vector3(piece.position.x + o.x * k, piece.position.y + o.y * k, piece.position.z + o.z * k)
                quaternion = if (amount > 0f) Quat(piece.tiltAxis, CRACK_TILT * amount) * piece.rotation else piece.rotation
                scaleVector = piece.scale
            }
        }
    }

    /** Whole again: pieces back home and closed. */
    private fun mend(model: PinataModel) {
        gather(model)
        crack.reset()
        crackShown = 0f
        placeCracked(model, 0f)
    }

    /** A happy spin; [amount] 1 for the goal, 1.5 for a party won. */
    fun celebrate(amount: Float) {
        joy = amount
    }

    /** The last party is won: it bursts open, leaving the rope whipping. */
    fun burst() {
        if (burstClock >= 0f) return
        burstClock = 0f
        sound.play(Sfx.PINATA_BURST)
        val at = center.v()
        // Nothing heads towards the player: the result panel and the HUD are on that side.
        val toPlayer = Vector3(-forward.x, 0f, -forward.z)
        confetti.burst(at, ConfettiPalette.CREPE, 60, speed = 1.8f, up = 1.0f, size = 2.0f, notTowards = toPlayer)
        confetti.burst(at, ConfettiPalette.RAINBOW, 50, speed = 2.0f, up = 1.5f, notTowards = toPlayer)
        confetti.burst(at, ConfettiPalette.GOLD, 30, speed = 1.6f, up = 1.3f, notTowards = toPlayer)
        swing.push(roll = (random.nextFloat() - 0.5f) * 1.6f, pitch = -0.5f, twist = (random.nextFloat() - 0.5f) * 3f)
    }

    /** Back to normal for a new round or the menu: whole again, no sulk or spin left over. */
    fun reset() {
        burstClock = -1f
        models[shape]?.let {
            mend(it)
            it.root.enabled = true
        }
        holder.enabled = true
        joy = 0f
        sulk = 0f
        windUp = 0f
    }

    // ------------------------------------------------------------------ per step

    fun update(dt: Float, paused: Boolean, sulking: Boolean) {
        time += dt
        sulk = if (sulking) (sulk + dt).coerceAtMost(1f) else (sulk - dt).coerceAtLeast(0f)
        if (!paused) {
            windUp = (windUp - dt).coerceAtLeast(0f)
            joy = (joy - dt * 0.6f).coerceAtLeast(0f)
            swing.update(dt, ropeLength + knotToCenter)
            // Anticipation pose: pulled towards -1 while winding up, 0 otherwise; under-damped,
            // so the fling overshoots and settles with a wobble.
            val target = if (windUp > 0f) -1f else 0f
            poseRate += (POSE_STIFFNESS * (target - pose) - POSE_DAMPING * poseRate) * dt
            pose = (pose + poseRate * dt).coerceIn(-1.5f, 1.5f)
        }

        // The rope swings as a pendulum about the anchor.
        pivot.components[TransformComponent::class.java]?.quaternion =
            Quat(Vector3.UP, yaw) * Quat(Z_AXIS, swing.roll) * Quat(X_AXIS, swing.pitch)

        // At the knot: lag, rattle, lean (back on wind-up, towards the player on the throw), sulk, twist.
        val shake = if (windUp > 0f) sin(time * 38f) * 0.06f * (windUp / WIND_UP) else 0f
        val lean = -0.2f * pose + sulk * 0.22f
        joint.components[TransformComponent::class.java]?.quaternion =
            Quat(Z_AXIS, swing.bodyRoll + shake) * Quat(X_AXIS, swing.bodyPitch + lean) * Quat(Vector3.UP, swing.twist)

        // Squash on the wind-up, stretch on the fling; the burst puffs it up just before it pops.
        val stretch = 0.07f * pose
        val puff = if (burstClock >= 0f) 1f + 0.3f * (burstClock / BURST_PUFF).coerceAtMost(1f) else 1f
        val spin = if (joy > 0f) (1f - joy.coerceAtMost(1f)) * 2f * PI.toFloat() else 0f
        val s = holderScale * puff
        holder.components[TransformComponent::class.java]?.apply {
            scaleVector = Vector3(s * (1f - 0.5f * stretch), s * (1f + stretch) * (1f - sulk * 0.08f), s * (1f - 0.5f * stretch))
            quaternion = Quat(Vector3.UP, spin)
        }
        if (burstClock >= 0f) {
            burstClock += dt
            if (burstClock >= BURST_PUFF && models[shape]?.scattered == false) shatter()
            fly(dt)
        }

        // The volley crack: written only while it moves (and once more to land exactly home).
        if (!paused) crack.update(dt)
        val model = models[shape]
        if (model != null && !model.scattered && (crack.amount != crackShown)) {
            placeCracked(model, crack.amount)
            crackShown = crack.amount
        }

        // Where the body is now. Roll swings it to the player's right, pitch away from them.
        val reach = ropeLength + knotToCenter
        val r = swing.roll
        val p = swing.pitch
        center = anchor + right * (reach * cos(p) * sin(r)) - Vec3(0f, reach * cos(p) * cos(r), 0f) + forward * (reach * sin(p))

        updateFringe(dt, spin)
    }

    /**
     * Drives the fringe from the body's velocity in its own frame: the strips trail the opposite
     * way to the motion (moving to +X raises `flecos_x_neg`), through a first-order lag so they
     * answer with inertia, and shiver ([Fringe.WAVE_HZ]) more the faster it goes.
     */
    private fun updateFringe(dt: Float, spin: Float) {
        val model = models[shape]
        val fringe = model?.fringe
        if (dt <= 0f || fringe == null) {
            lastCenter = center
            return
        }
        // Burst: the pieces lie in the room, no longer on the rope, which keeps whipping. Following
        // it would ripple the strips (and their shading) on pieces at rest on the floor.
        if (model.scattered) {
            lastCenter = center
            fringe.settle(dt)
            return
        }
        val vx = (center.x - lastCenter.x) / dt
        val vz = (center.z - lastCenter.z) / dt
        lastCenter = center
        // The model's own X and Z: the holder turns it by yaw, the rope's twist and the happy spin.
        val a = yaw + swing.twist + spin
        val localX = vx * cos(a) - vz * sin(a)
        val localZ = vx * sin(a) + vz * cos(a)
        val speed = sqrt(localX * localX + localZ * localZ)
        // Only real motion (a throw, a push, a big swing) moves the strips: below the idle sway they
        // ease back to rest and then stop being written, instead of updating every piece each frame.
        if (speed < Fringe.MOVING_SPEED) {
            fringe.settle(dt)
            return
        }
        fringe.follow(
            xPos = Fringe.MAX_DIRECTIONAL * (-localX / Fringe.FULL_SPEED).coerceIn(0f, 1f),
            xNeg = Fringe.MAX_DIRECTIONAL * (localX / Fringe.FULL_SPEED).coerceIn(0f, 1f),
            zPos = Fringe.MAX_DIRECTIONAL * (-localZ / Fringe.FULL_SPEED).coerceIn(0f, 1f),
            zNeg = Fringe.MAX_DIRECTIONAL * (localZ / Fringe.FULL_SPEED).coerceIn(0f, 1f),
            shiver = (speed / Fringe.FULL_SPEED).coerceIn(0f, 1f),
            time = time,
            dt = dt,
        )
    }

    /**
     * The burst: the pieces leave the model for the world root (at the very transform they had) and
     * fly out from their centre, outwards and up, spinning, under [BURST_GRAVITY]. Integrated here
     * (not on physics), they bounce and settle on the real floor ([floorY]).
     */
    private fun shatter() {
        val model = models[shape] ?: return
        if (model.pieces.isEmpty() || model.scattered) return
        val poses = model.pieces.map { piece ->
            Triple(
                piece.entity.convertPositionTo(Vector3(0f), root),
                piece.entity.convertRotationTo(Quat(), root),
                piece.entity.convertScaleTo(Vector3(1f), root),
            )
        }
        val n = poses.size.toFloat()
        val mx = poses.sumOf { it.first.x.toDouble() }.toFloat() / n
        val my = poses.sumOf { it.first.y.toDouble() }.toFloat() / n
        val mz = poses.sumOf { it.first.z.toDouble() }.toFloat() / n
        model.pieces.forEachIndexed { i, piece ->
            val (pos, rot, scale) = poses[i]
            piece.entity.setParent(root)
            piece.entity.components[TransformComponent::class.java]?.apply {
                position = pos
                quaternion = rot
                scaleVector = scale
            }
            var dx = pos.x - mx
            var dy = pos.y - my
            var dz = pos.z - mz
            val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
            dx /= len
            dy /= len
            dz /= len
            // Never towards the player (and the panels on that side): mirror that part away.
            val toPlayer = -(dx * forward.x + dz * forward.z)
            if (toPlayer > 0f) {
                dx += 2f * toPlayer * forward.x
                dz += 2f * toPlayer * forward.z
            }
            val out = BURST_SPEED * (0.7f + random.nextFloat() * 0.6f)
            piece.pos.set(pos.x, pos.y, pos.z)
            piece.vel.set(dx * out, dy * out + BURST_UP * (0.6f + random.nextFloat() * 0.6f), dz * out)
            val ax = random.nextFloat() - 0.5f
            val ay = random.nextFloat() - 0.5f
            val az = random.nextFloat() - 0.5f
            val a = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-4f)
            piece.spinAxis = Vector3(ax / a, ay / a, az / a)
            piece.spinRate = BURST_SPIN * (0.5f + random.nextFloat())
            piece.spinAngle = 0f
            piece.flightRotation = rot
            piece.resting = false
        }
        model.scattered = true
        holder.enabled = false
    }

    /** Burst pieces in flight: gravity, a damped bounce on the real floor, then rest. */
    private fun fly(dt: Float) {
        val model = models[shape] ?: return
        if (!model.scattered) return
        val ground = floorY + PIECE_REST_HEIGHT
        model.pieces.forEach { piece ->
            if (piece.resting) return@forEach
            piece.vel.y -= BURST_GRAVITY * dt
            piece.pos.set(piece.pos.x + piece.vel.x * dt, piece.pos.y + piece.vel.y * dt, piece.pos.z + piece.vel.z * dt)
            if (piece.pos.y < ground) {
                piece.pos.y = ground
                piece.vel.set(piece.vel.x * FLOOR_FRICTION, -piece.vel.y * FLOOR_BOUNCE, piece.vel.z * FLOOR_FRICTION)
                piece.spinRate *= FLOOR_FRICTION
                if (piece.vel.y < 0.3f) {
                    piece.vel.set(0f, 0f, 0f)
                    piece.spinRate = 0f
                    piece.resting = true
                }
            }
            piece.spinAngle += piece.spinRate * dt
            piece.entity.components[TransformComponent::class.java]?.apply {
                position = piece.pos.toVector3()
                quaternion = Quat(piece.spinAxis, piece.spinAngle) * piece.flightRotation
            }
        }
    }

    /** Puts a burst piñata back together: pieces home in the model. */
    private fun gather(model: PinataModel) {
        if (!model.scattered) return
        model.pieces.forEach { it.entity.setParent(model.root) }
        model.scattered = false
        placeCracked(model, 0f)
    }

    // ------------------------------------------------------------------ per frame

    /** Hands and controllers hitting the body push it. [dt] is the frame time. */
    fun touch(left: CatchPoint, rightHand: CatchPoint, dt: Float) {
        if (dt <= 0f) return
        touchSide(left, sides[0], isRight = false, dt)
        touchSide(rightHand, sides[1], isRight = true, dt)
    }

    private fun touchSide(point: CatchPoint, side: Side, isRight: Boolean, dt: Float) {
        side.cooldown = (side.cooldown - dt).coerceAtLeast(0f)
        if (!point.active || !holder.enabled || models[shape]?.scattered == true) {
            side.seen = false
            return
        }
        val palm = point.position
        if (side.seen && side.cooldown <= 0f) {
            val vx = (palm.x - side.previous.x) / dt
            val vy = (palm.y - side.previous.y) / dt
            val vz = (palm.z - side.previous.z) / dt
            val speed = sqrt(vx * vx + vy * vy + vz * vz)
            // The contact nearest the body's centre: a fingertip brushing it counts.
            var nearest = -1
            var best = Float.MAX_VALUE
            for (i in 0 until point.contactCount) {
                val d = point.contacts[i].distanceSquared(center.x, center.y, center.z)
                if (d < best) {
                    best = d
                    nearest = i
                }
            }
            val touchRadius = bodyRadius + TOUCH_MARGIN
            if (nearest >= 0 && best <= touchRadius * touchRadius && speed in MIN_PUSH_SPEED..MAX_HAND_SPEED) {
                push(point.contacts[nearest], vx, vz, speed)
                side.cooldown = PUSH_GAP
                if (point.catcher == Catcher.CONTROLLER) haptics?.sweet(isRight)
            }
        }
        side.previous.set(palm.x, palm.y, palm.z)
        side.seen = true
    }

    private fun push(at: MutableVec, vx: Float, vz: Float, speed: Float) {
        val reach = ropeLength + knotToCenter
        // Into the pendulum's frame: sideways is roll, away from the player is +pitch.
        val lateral = vx * right.x + vz * right.z
        val depth = vx * forward.x + vz * forward.z
        // An off-centre hit also turns it about the rope: the horizontal torque of the push.
        val ox = at.x - center.x
        val oz = at.z - center.z
        val torque = (oz * vx - ox * vz) / (bodyRadius * bodyRadius)
        swing.push(
            roll = (lateral / reach * PUSH_TRANSFER).coerceIn(-MAX_PUSH, MAX_PUSH),
            pitch = (depth / reach * PUSH_TRANSFER).coerceIn(-MAX_PUSH, MAX_PUSH),
            twist = (torque * TWIST_TRANSFER).coerceIn(-MAX_TWIST_PUSH, MAX_TWIST_PUSH),
        )
        sound.playAt(Sfx.PAPER_RUSTLE, center.v(), (0.35f + speed * 0.3f).coerceAtMost(1f))
        confetti.burst(at.toVector3(), ConfettiPalette.CREPE, (2 + speed * 3f).toInt().coerceAtMost(8), speed = 0.6f, up = 0.2f, size = 1.6f)
    }

    /**
     * Ties the rope to the real ceiling and finds the real floor under the piñata (where burst pieces
     * and missed treats end), once the spatial mesh has scanned them. Checked every [ROOM_CHECK] seconds while [allowed] (not mid-round: re-tying
     * a swinging rope would jerk the body), since the mesh fills in over the first seconds.
     */
    fun lookForRoom(dt: Float, allowed: Boolean) {
        val room = room ?: return
        roomTimer -= dt
        if (!allowed || roomTimer > 0f) return
        roomTimer = ROOM_CHECK
        val knot = rest + Vec3(0f, knotToCenter, 0f)
        val ceiling = room.ceilingAbove(Vector3(knot.x, knot.y + 0.05f, knot.z), MAX_ROPE)
        val length = ceiling?.let { it - knot.y }?.takeIf { it in MIN_ROPE..MAX_ROPE }
        room.surfaceBelow(Vector3(rest.x, rest.y, rest.z), 3f)?.let { floorY = it }
        val newLength = length ?: DEFAULT_ROPE
        val tiedChanged = (length != null) != (ceilingY != null)
        if (tiedChanged || abs(newLength - ropeLength) > 0.03f) {
            ceilingY = if (length != null) ceiling else null
            ropeLength = newLength
            refit()
        }
    }

    fun release() {
        // Nothing of its own to close: its entities go with the world's root.
    }

    // ------------------------------------------------------------------ materials

    private fun ropeMaterial() =
        PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0xC9 / 255f, 0xA2 / 255f, 0x6B / 255f, 1f))
            setRoughness(0.9f)
        }

    private fun mountMaterial() =
        PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.82f, 0.82f, 0.85f, 1f))
            setMetallic(0.8f)
            setRoughness(0.35f)
        }

    private companion object {
        val X_AXIS = Vector3(1f, 0f, 0f)
        val Z_AXIS = Vector3(0f, 0f, 1f)

        /** Rope when no ceiling is found: long enough to read as hanging from above. */
        const val DEFAULT_ROPE = 0.9f
        const val MIN_ROPE = 0.35f
        const val MAX_ROPE = 3f
        const val ROPE_RADIUS = 0.006f
        const val ROPE_SINK = 0.03f
        const val MOUNT_RADIUS = 0.028f
        const val MOUNT_HEIGHT = 0.008f
        const val ROOM_CHECK = 1.5f

        const val WIND_UP = 0.7f
        const val FLING = 11f
        const val POSE_STIFFNESS = 160f
        const val POSE_DAMPING = 11f
        const val BURST_PUFF = 0.09f

        const val TOUCH_MARGIN = 0.04f
        const val MIN_PUSH_SPEED = 0.25f

        /** Faster than this is a tracking glitch (a hand re-acquired across the room), not a push. */
        const val MAX_HAND_SPEED = 6f
        const val PUSH_GAP = 0.35f
        const val PUSH_TRANSFER = 0.9f
        const val MAX_PUSH = 1.4f
        const val TWIST_TRANSFER = 0.5f
        const val MAX_TWIST_PUSH = 2f


        /** Radians a piece tilts at the crack's widest (~3°). Opening and timing live in [CrackPulse]. */
        const val CRACK_TILT = 0.05f

        // The final burst: pieces fly out under extra-strong gravity, spinning.
        /** Low enough that the pieces land within ~0.6 m of the piñata, well clear of the panels. */
        const val BURST_SPEED = 0.9f
        const val BURST_UP = 1.4f
        const val BURST_SPIN = 10f
        const val BURST_GRAVITY = 14f
        const val FLOOR_BOUNCE = 0.35f
        const val FLOOR_FRICTION = 0.55f

        /** A piece lying on the floor: its centre sits about this high. */
        const val PIECE_REST_HEIGHT = 0.03f

        fun Vec3.v() = Vector3(x, y, z)
    }
}

/**
 * The fringe's shape keys (`flecos_x_pos`, `_x_neg`, `_z_pos`, `_z_neg`, `flecos_ondulado`) on
 * every piece of a piñata: one set of weights, first-order smoothed, written to all of them. Writes
 * only when a weight has moved, since every write schedules graphics work.
 */
private class Fringe private constructor(private val targets: List<Target>) {
    /** One mesh carrying the keys: its controller and where each of [KEYS] sits in its list. */
    private class Target(val control: BlendShapeControllerComponent, names: List<String>) {
        val slots = KEYS.map { names.indexOf(it) }
        val weights = MutableList(names.size) { 0f }
    }

    private val values = FloatArray(KEYS.size)
    private val written = FloatArray(KEYS.size) { -1f }
    private val direction = FloatArray(4)
    private var shiver = 0f
    private var warned = false

    fun follow(xPos: Float, xNeg: Float, zPos: Float, zNeg: Float, shiver: Float, time: Float, dt: Float) {
        val k = 1f - exp(-dt / LAG)
        val targetsNow = floatArrayOf(xPos, xNeg, zPos, zNeg)
        for (i in 0 until 4) direction[i] += (targetsNow[i] - direction[i]) * k
        this.shiver += (shiver - this.shiver) * k
        for (i in 0 until 4) values[i] = direction[i]
        values[4] = WAVE_MAX * this.shiver * (0.5f + 0.5f * sin(2f * PI.toFloat() * WAVE_HZ * time))
        var changed = false
        for (i in values.indices) if (abs(values[i] - written[i]) > 0.002f) changed = true
        if (changed) write()
    }

    /** Eases every key back to zero; once there, writes nothing more until the next motion. */
    fun settle(dt: Float) {
        if (written.all { it == 0f }) return
        val k = 1f - exp(-dt / LAG)
        for (i in 0 until 4) direction[i] -= direction[i] * k
        shiver -= shiver * k
        for (i in 0 until 4) values[i] = direction[i]
        values[4] = 0f
        if (values.all { it < REST }) {
            values.fill(0f)
            direction.fill(0f)
            shiver = 0f
        }
        write()
    }

    private fun write() {
        var refused = false
        for (t in targets) {
            for (i in KEYS.indices) if (t.slots[i] >= 0) t.weights[t.slots[i]] = values[i]
            if (!t.control.setBlendShapeWeights(t.weights)) refused = true
        }
        if (!refused) {
            values.copyInto(written)
        } else if (!warned) {
            warned = true
            Log.w("PinataRig", "Fringe: setBlendShapeWeights was refused")
        }
    }

    companion object {
        val KEYS = listOf("flecos_x_pos", "flecos_x_neg", "flecos_z_pos", "flecos_z_neg", "flecos_ondulado")

        // Tuning.
        /** Peak weight of the four directional keys. */
        const val MAX_DIRECTIONAL = 0.3f

        /** Peak weight of `flecos_ondulado`. */
        const val WAVE_MAX = 0.15f

        /** Shiver frequency, Hz. */
        const val WAVE_HZ = 3f

        /**
         * Body speed (m/s) at which the fringe peaks. Low, so it follows the pendulum: it opens as the
         * piñata swings through the middle and falls back at each turning point. The idle sway moves
         * ~0.15 m/s, a throw's recoil ~0.5, a big push ~2.
         */
        const val FULL_SPEED = 0.5f

        /** Time constant (s) of the fringe's lag behind the motion. */
        const val LAG = 0.12f

        /**
         * Body speed (m/s) the fringe starts answering at: just above the idle sway (~0.15), so a
         * piñata hanging still costs nothing, and throws, pushes and swings still move the strips.
         */
        const val MOVING_SPEED = 0.2f

        /** Below this every key snaps to 0 and the fringe is at rest. */
        const val REST = 0.005f


        /**
         * Adds (or reuses) a controller on every mesh among [pieces] (and their direct children, in
         * case the importer split a piece's two materials) that carries the keys; null if none does.
         */
        fun attach(pieces: List<Entity>): Fringe? {
            val meshes = pieces.flatMap { listOf(it) + it.getChildren() }
            val targets = meshes.mapNotNull { e ->
                val keys = e.components[ModelComponent::class.java]?.mesh?.getBlendShapeNames()?.toList().orEmpty()
                if (KEYS.none { it in keys }) return@mapNotNull null
                val control =
                    e.components[BlendShapeControllerComponent::class.java]
                        ?: BlendShapeControllerComponent().also { e.components.set(it) }
                Target(control, keys)
            }
            return if (targets.isEmpty()) null else Fringe(targets)
        }
    }
}
