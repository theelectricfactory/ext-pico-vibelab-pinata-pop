package com.pico.theelectricfactory.vibelab.game

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LookAtComponent
import com.pico.spatial.core.ecs.LookAtForwardDirection
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.domain.model.PartyCatalog
import com.pico.theelectricfactory.vibelab.domain.model.PinataShape
import com.pico.theelectricfactory.vibelab.domain.model.TreatCategory
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind
import com.pico.theelectricfactory.vibelab.domain.model.Vec3
import com.pico.theelectricfactory.vibelab.domain.rules.Ballistics
import com.pico.theelectricfactory.vibelab.domain.rules.CatchZone
import com.pico.theelectricfactory.vibelab.domain.rules.GameEvent
import com.pico.theelectricfactory.vibelab.domain.rules.Sign
import com.pico.theelectricfactory.vibelab.domain.rules.Signs
import com.pico.theelectricfactory.vibelab.domain.rules.Throw
import com.pico.theelectricfactory.vibelab.state.GameController
import com.pico.theelectricfactory.vibelab.state.MenuScreen
import com.pico.theelectricfactory.vibelab.state.StageScreen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** The Stage's AttachmentPanel entities, already added under the world root. */
class StagePanels(
    val hud: Entity,
    val countdown: Entity,
    val hint: Entity,
    val menu: Entity,
    val signs: List<Entity>,
    /** Meters per dp in this Stage, for sizing panels by the "1 px = 1 mm at 1 m" rule. */
    val metersPerDp: Float,
)

/**
 * Everything 3D in a party: the piñata on its rope, the treats it throws, catching, missed
 * treats falling away, confetti, signs, the countdown badge, the HUD and the result panel spot.
 *
 * Game rules live in [GameController] and the domain layer; this class only turns their events into
 * motion, sound and feedback, and reports catches and drops back. It runs from [GameSystem] once per
 * frame on the main thread, and owns every entity it creates (see [release]).
 *
 * Layout is a V around where the player looks when the app opens (straight ahead stays empty):
 * the piñata 20° to the right, 1.6 m away, its centre ~20 cm above the eyes; every panel opens at
 * one "panel spot" as far to the left, also 1.6 m away; the throwing lane stays free of UI; the HUD
 * is fixed right above the piñata, 1.2 m out, so the player never has to look away from it to read
 * score and time.
 */
class PartyWorld(
    val root: Entity,
    private val controller: GameController,
    private val library: ModelLibrary,
    private val sound: SoundBoard,
    private val haptics: Haptics?,
    private val input: HandInput,
    private val room: RoomColliders?,
    private val panels: StagePanels,
    private val fx: StageFx,
    private val random: Random = Random.Default,
) {
    // ------------------------------------------------------------------ treats

    private enum class State { IDLE, FLYING, LOOSE, CAUGHT }

    private inner class Treat(val kind: TreatKind, val pivot: Entity) {
        val transform = pivot.components[TransformComponent::class.java]
        var state = State.IDLE
        var from = Vec3.ZERO
        var velocity = Vec3.ZERO
        var t = 0f
        var flight = 1f
        var age = 0f
        var dropped = false
        var trail = 0f
        var spinAxis = Vector3(0f, 1f, 0f)
        var spinSpeed = 0f
        val pos = MutableVec()
        var catchTarget: CatchPoint? = null
        var lateral = 0f
    }

    private val treats: Map<TreatKind, List<Treat>> =
        ModelCatalog.treats.mapValues { (kind, refs) ->
            List(poolSize(kind)) { i ->
                val pivot = library.instantiate(refs[i % refs.size], ModelCatalog.TREAT_SIZE) ?: Entity()
                pivot.enabled = false
                root.addChild(pivot)
                Treat(kind, pivot)
            }
        }

    /** Throws waiting for their stagger delay: (seconds until launch, throw). */
    private val pending = ArrayList<Pair<Float, Throw>>()

    // ------------------------------------------------------------------ piñata

    private var pinataShape: PinataShape? = null
    private var pinataScale = 1f
    private var forward = Vec3(0f, 0f, -1f)
    private var right = Vec3(1f, 0f, 0f)
    private var eye = Vec3(0f, 1.6f, 0f)

    private var time = 0f

    // ------------------------------------------------------------------ feedback & UI anchors

    val confetti = Confetti(root, random)

    /** The piñata, its rope, its motion and its answers to the player's hands. */
    private val rig = PinataRig(root, library, sound, confetti, haptics, room, random)

    // Per-frame scratch for the catch test (no allocation in the loop).
    private val lastPos = MutableVec()
    private val catchers = arrayOf(input.left, input.right)
    /** Each hand's catch area, as the player sees it (see [CatchRing]). */
    private val catchRing = CatchRing(root)
    private val nearest = FloatArray(2)

    private class SignAnim(var sign: Sign? = null, var age: Float = 0f, val start: MutableVec = MutableVec(), var outward: Float = 1f)
    private val signAnims = List(StageFx.SIGN_SLOTS) { SignAnim() }

    private var goHold = 0f
    private var menuPop = 0f
    private var resultClock = -1f
    private var starsPlayed = 0
    private var lastScreen: StageScreen? = null
    private var round = 0
    private var laidOut = false
    private var settle = 0f
    private var hintVisible = false

    /** Per-round tallies, logged at the end of each round. */
    private var thrown = 0
    private var caught = 0
    private var drops = 0

    // Declared before init on purpose: init computes them via sizePanel(), and a property declared
    // further down would be re-initialised to 1f after init ran.
    private var menuScale = 1f

    /** Key and rim light on top of the room's own (see [StageLights]). */
    private val lights = StageLights(root)

    /** The 3D logo over the title screen. */
    private val title = TitleLogo(root, library)

    init {
        listOf(panels.hud, panels.countdown, panels.hint, panels.menu).plus(panels.signs).forEach { panel ->
            // Attach first: the target is resolved natively against the owning entity, so
            // configuring a detached LookAtComponent silently does nothing.
            panel.components.set(LookAtComponent())
            panel.components[LookAtComponent::class.java]?.apply {
                setViewerAsTarget()
                alignLocalUpToWorldUp = true
                lookAtForwardDirection = LookAtForwardDirection.POSITIVE_Z
            }
            panel.enabled = false
        }
        sizePanel(panels.hud, HUD_DISTANCE)
        sizePanel(panels.countdown, PINATA_DISTANCE - COUNTDOWN_IN_FRONT)
        sizePanel(panels.hint, PINATA_DISTANCE)
        sizePanel(panels.menu, PANEL_DISTANCE)
        panels.signs.forEach { sizePanel(it, SIGN_DISTANCE) }
    }

    // ------------------------------------------------------------------ frame

    /**
     * One rendered frame. The game clock follows real time, but the simulation runs in sub-steps
     * of at most [MAX_STEP] so a long frame (a hitch, or a slow emulator) neither slows
     * the party down nor lets a treat jump through a hand between two samples.
     */
    fun update(dt: Float) {
        input.update()
        if (input.hasHead) sound.listen(input.headPosition, input.headForward)
        if (!laidOut) {
            // Wait for a real, settled head pose (a warm resume can report a stale height for
            // about a second), but never longer than LAYOUT_TIMEOUT.
            settle += dt
            if (!(input.hasHead && settle >= LAYOUT_SETTLE) && settle < LAYOUT_TIMEOUT) return
            layoutRoom()
        }
        if (controller.party.value.round != round) startRound()
        syncPinata()

        val frame = dt.coerceIn(0f, MAX_FRAME)
        sound.keepMusicAlive(frame)
        updateTitle(frame)
        val now = controller.party.value.screen
        if (now != StageScreen.PAUSED) rig.touch(input.left, input.right, frame)
        val inRound = now == StageScreen.PLAYING || now == StageScreen.COUNTDOWN
        rig.lookForRoom(frame, allowed = !inRound)
        // No room collider is cooked during a round: chunk updates wait for its end.
        room?.hold = inRound

        var left = frame
        while (left > 0f) {
            val step = minOf(left, MAX_STEP)
            left -= step
            simulate(step)
        }
        val screen = controller.party.value.screen
        updateHud(dt.coerceAtMost(MAX_FRAME), screen)
        updateCatchRing(frame, screen)
    }

    private fun simulate(step: Float) {
        time += step
        val events = controller.frame(step)
        for (event in events) handle(event)

        val screen = controller.party.value.screen
        val live = screen == StageScreen.PLAYING || screen == StageScreen.COUNTDOWN
        if (live) {
            launchPending(step)
            updateTreats(step)
        }
        updateLooseOnly(step, live)
        confetti.update(step)
        rig.update(step, paused = screen == StageScreen.PAUSED, sulking = screen == StageScreen.OVER)
        updateSigns(step)
        updatePanels(step, screen)
    }

    // ------------------------------------------------------------------ rounds

    /** Clears everything a round left in the room: treats, signs, countdown, hint (not the music). */
    private fun clearRound() {
        pending.clear()
        treats.values.flatten().forEach { recycle(it) }
        signAnims.forEachIndexed { i, s ->
            s.sign = null
            fx.setSign(i, null)
            panels.signs[i].enabled = false
        }
        fx.showCountdown(null)
        hintVisible = false
        // The music keeps going: back in the menu it only drops to the menu level (see updatePanels).
        rig.reset()
    }

    private fun startRound() {
        val party = controller.party.value
        round = party.round
        pending.clear()
        treats.values.flatten().forEach { recycle(it) }
        confetti.clear()
        signAnims.forEachIndexed { i, s -> s.sign = null; fx.setSign(i, null) }
        resultClock = -1f
        starsPlayed = 0
        thrown = 0
        caught = 0
        drops = 0
        sound.playMusic(fast = false, quiet = true) // keeps the menu loop going, quietly, through the countdown
        rig.reset()
        hintVisible = party.showHint
        panels.hint.enabled = hintVisible
        fx.showCountdown(null)
    }

    /**
     * Places the party in the room once, from where the player stands and looks when the app
     * opens, as a V: straight ahead stays empty, the panel spot is [SIDE_ANGLE] to the left and the
     * piñata the same angle to the right, both [PINATA_DISTANCE] away. Everything that belongs to the
     * piñata (HUD, countdown, hint, lights, the throws' default aim) follows its axis, [forward].
     * Rounds never re-lay it out:
     * the player is looking at the panel spot when they press Start, which would swing the piñata
     * away. (The system's recenter re-anchors the whole Stage anyway.)
     */
    private fun layoutRoom() {
        laidOut = true
        var view = Vec3(0f, 0f, -1f)
        if (input.hasHead) {
            eye = Vec3(input.headPosition.x, input.headPosition.y.coerceIn(1.1f, 1.95f), input.headPosition.z)
            val f = Vec3(input.headForward.x, 0f, input.headForward.z).normalized()
            if (f != Vec3.ZERO) view = f
        }
        val viewRight = Vec3(-view.z, 0f, view.x)
        // The V: piñata to the right of where the player looks, panel spot as far to the left.
        forward = view * cos(SIDE_ANGLE) + viewRight * sin(SIDE_ANGLE)
        right = Vec3(-forward.z, 0f, forward.x)
        lights.aim(forward)
        val panelDir = view * cos(SIDE_ANGLE) - viewRight * sin(SIDE_ANGLE)
        place(panels.menu, eye + panelDir * PANEL_DISTANCE - Vec3(0f, 0.12f, 0f))
    }

    /** Hangs the right piñata: the star on the title, the picked party on the card, else the round's. */
    private fun syncPinata() {
        val state = controller.party.value
        val menu = controller.menu.value
        val inMenu = state.screen == StageScreen.MENU
        val onTitle = inMenu && menu.screen == MenuScreen.TITLE
        val party = if (inMenu) menu.selectedParty else state.party
        val shape = if (onTitle) PinataShape.STAR else party.shape
        val scale = if (onTitle) 1f else party.pinataScale
        if (shape == pinataShape && scale == pinataScale) return
        pinataShape = shape
        pinataScale = scale
        val center = eye + forward * PINATA_DISTANCE + Vec3(0f, PINATA_ABOVE_EYES + (pinataScale - 1f) * 0.15f, 0f)
        rig.hang(shape, scale, center, forward)
        place(panels.countdown, center - forward * COUNTDOWN_IN_FRONT - Vec3(0f, 0.05f, 0f))
        // Beside the piñata, on the side away from the menu (left), so it never stacks with the HUD
        // above: half the piñata, half the 560 dp hint (~0.45 m at this distance), and a gap.
        place(panels.hint, center + right * (ModelCatalog.PINATA_SIZE * pinataScale * 0.5f + 0.55f) - Vec3(0f, 0.1f, 0f))
    }

    // ------------------------------------------------------------------ events

    private fun handle(event: GameEvent) {
        when (event) {
            is GameEvent.CountdownBeat -> {
                fx.showCountdown(event.number)
                sound.play(Sfx.COUNTDOWN_BEAT)
            }
            GameEvent.Go -> {
                fx.showCountdown(0)
                goHold = GO_HOLD
                sound.play(Sfx.COUNTDOWN_GO)
                sound.playMusic(fast = false) // the same loop, only louder: never restarted (a restart blocks ~45 ms)
                confetti.burst(rig.center.v(), ConfettiPalette.RAINBOW, 40, speed = 2f)
            }
            GameEvent.WindUp -> rig.windUp()
            is GameEvent.VolleyThrown -> {
                rig.throwNow()
                event.volley.throws.forEach { pending += it.delay to it }
            }
            is GameEvent.Caught -> Unit // handled where the catch happens, which knows the position
            GameEvent.SugarRushEnded -> Unit
            GameEvent.GoalReached -> {
                sound.play(Sfx.GOAL_REACHED)
                rig.celebrate(1f)
                confetti.burst((rig.center + Vec3(0f, 0.2f, 0f)).v(), ConfettiPalette.GOLD, 36, speed = 2.2f)
                showSign(Signs.goalReached, (rig.center + Vec3(0f, 0.45f, 0f) - forward * 0.3f), 0f)
            }
            GameEvent.TenSecondsLeft -> {
                sound.playMusic(fast = true)
                showSign(Signs.tenSecondsLeft, (rig.center + Vec3(0f, 0.45f, 0f) - forward * 0.3f), 0f)
            }
            is GameEvent.TimerTick -> sound.play(Sfx.TIMER_TICK, 0.7f)
            is GameEvent.Finished -> onFinished(event.result.goalReached, event.result.partyNumber == PartyCatalog.count)
        }
    }

    private fun onFinished(goalReached: Boolean, lastParty: Boolean) {
        // Back to the menu's quiet loop under the fanfare: the results never fall silent.
        sound.playMusic(fast = false, quiet = true)
        pending.clear()
        // Treats still in the air drop to the floor rather than vanish.
        treats.values.flatten().filter { it.state == State.FLYING }.forEach { becomeLoose(it) }
        if (goalReached) {
            sound.play(Sfx.PARTY_COMPLETE)
            // A won party: the piñata bursts in confetti and its pieces fall to the real floor. The
            // last one also rains its sweets into the room. It hangs whole again for the next round.
            if (lastParty) rainCandy(rig.center)
            rig.burst()
            resultClock = 0f
        } else {
            sound.play(Sfx.PARTY_OVER)
        }
    }

    /** Sweets and coins spill out of the burst piñata and fall away to the floor. */
    private fun rainCandy(at: Vec3) {
        val kinds = listOf(TreatKind.GUMMY_BEAR, TreatKind.MARSHMALLOW, TreatKind.JELLY, TreatKind.HARD_CANDY, TreatKind.GOLD_COIN)
        repeat(CANDY_RAIN) {
            val treat = acquire(kinds[random.nextInt(kinds.size)]) ?: return@repeat
            treat.pos.set(at.x + (random.nextFloat() - 0.5f) * 0.2f, at.y + (random.nextFloat() - 0.5f) * 0.2f, at.z + (random.nextFloat() - 0.5f) * 0.2f)
            treat.transform?.apply {
                position = treat.pos.toVector3()
                scaleVector = Vector3(1f)
            }
            treat.pivot.enabled = true
            treat.dropped = true // the round is over: nothing to score
            // Out to the sides and away, never towards the player and the panels on that side.
            val angle = (random.nextFloat() - 0.5f) * PI.toFloat() * 1.2f
            val out = 0.4f + random.nextFloat() * 0.8f
            val dir = forward * cos(angle) + right * sin(angle)
            becomeLoose(treat, Vector3(dir.x * out, 0.6f + random.nextFloat() * 1.4f, dir.z * out))
        }
    }

    // ------------------------------------------------------------------ throwing

    private fun launchPending(dt: Float) {
        if (pending.isEmpty()) return
        val due = ArrayList<Throw>()
        for (i in pending.indices.reversed()) {
            val (delay, t) = pending[i]
            if (delay - dt <= 0f) {
                due += t
                pending.removeAt(i)
            } else {
                pending[i] = (delay - dt) to t
            }
        }
        if (due.isEmpty()) return
        // Aim at where the player is now, so turning a little does not make everything miss.
        val zone =
            CatchZone.inFrontOf(
                Vec3(input.headPosition.x, input.headPosition.y, input.headPosition.z),
                Vec3(input.headForward.x, input.headForward.y, input.headForward.z),
            ).takeIf { input.hasHead } ?: CatchZone.inFrontOf(eye, forward)
        for (t in due) launch(t, zone)
    }

    private fun launch(t: Throw, zone: CatchZone) {
        val treat = acquire(t.kind) ?: return
        val jitter = Vec3((random.nextFloat() - 0.5f) * 0.12f, (random.nextFloat() - 0.5f) * 0.1f, 0f)
        val from = rig.center + right * jitter.x + Vec3(0f, jitter.y, 0f)
        // The rubber spider aims closer to the body: it is the one you have to lean out of the way of.
        val target = if (t.kind == TreatKind.RUBBER_SPIDER) zone.target(t.lateral * 0.4f, t.vertical * 0.5f) else zone.target(t.lateral, t.vertical)
        val flight = controller.party.value.party.flightSeconds
        treat.from = from
        treat.velocity = Ballistics.launchVelocity(from, target, flight)
        treat.flight = flight
        treat.t = 0f
        treat.age = 0f
        treat.dropped = false
        treat.trail = 0f
        treat.lateral = t.lateral
        treat.spinAxis = Vector3(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, random.nextFloat() - 0.5f).normalize()
        treat.spinSpeed = if (t.kind.isYucky) 0f else 3f + random.nextFloat() * 4f
        treat.state = State.FLYING
        thrown++
        treat.pos.set(from.x, from.y, from.z)
        treat.transform?.apply {
            position = from.v()
            scaleVector = Vector3(1f)
        }
        treat.pivot.enabled = true
    }

    private fun acquire(kind: TreatKind): Treat? {
        val pool = treats[kind] ?: return null
        pool.firstOrNull { it.state == State.IDLE }?.let { return it }
        // Pool exhausted: reuse the treat that has been falling the longest.
        val oldest = pool.filter { it.state == State.LOOSE }.maxByOrNull { it.age } ?: return null
        recycle(oldest)
        return oldest
    }

    // ------------------------------------------------------------------ flight & catching

    private fun updateTreats(dt: Float) {
        for (pool in treats.values) for (treat in pool) {
            when (treat.state) {
                State.FLYING -> fly(treat, dt)
                State.CAUGHT -> caughtAnim(treat, dt)
                else -> Unit
            }
        }
    }

    private fun fly(treat: Treat, dt: Float) {
        treat.t += dt
        val p = Ballistics.positionAt(treat.from, treat.velocity, treat.t)
        lastPos.set(treat.pos.x, treat.pos.y, treat.pos.z)
        treat.pos.set(p.x, p.y, p.z)
        val rotation =
            if (treat.kind.isYucky) {
                // Duller and wobbly: a side-to-side waggle instead of a clean spin.
                Quat(forwardV(), sin(treat.t * 13f) * 0.45f) * Quat(Vector3.UP, sin(treat.t * 5f) * 0.6f)
            } else {
                Quat(treat.spinAxis, treat.t * treat.spinSpeed)
            }
        treat.transform?.apply {
            position = p.v()
            quaternion = rotation
        }
        if (treat.kind.category == TreatCategory.SUPER) {
            treat.trail -= dt
            if (treat.trail <= 0f) {
                treat.trail = 0.05f
                val palette = if (treat.kind == TreatKind.RAINBOW_STAR) ConfettiPalette.RAINBOW else ConfettiPalette.GOLD
                confetti.burst(p.v(), palette, 2, speed = 0.3f, up = 0.1f, size = 0.6f)
            }
        }

        // Catch: touching it with any part of either hand (or a controller) is enough. Tested along
        // the whole path the treat flew this step, so a fast one cannot slip between two frames.
        for (point in catchers) {
            if (!point.active) continue
            if (point.touches(lastPos, treat.pos, reachOf(point))) {
                onCatch(treat, point)
                return
            }
        }
        if (treat.t >= treat.flight + PAST_PLAYER) becomeLoose(treat)
    }

    /** A treat was caught by [point] (a hand or controller). */
    private fun onCatch(treat: Treat, point: CatchPoint) {
        val events = controller.catchTreat(treat.kind)
        caught++
        val isRight = point === input.right
        catchRing.flash(
            if (isRight) 1 else 0,
            when {
                treat.kind.isYucky -> CatchRing.Flash.YUCKY
                treat.kind.category == TreatCategory.SUPER -> CatchRing.Flash.SUPER
                else -> CatchRing.Flash.SWEET
            },
        )
        val at = treat.pos.toVector3()
        treat.state = State.CAUGHT
        treat.catchTarget = point
        treat.age = 0f
        for (e in events) {
            when (e) {
                is GameEvent.Caught -> {
                    val r = e.result
                    when {
                        r.kind.isYucky -> {
                            sound.playAt(yuckSound(r.kind), at)
                            if (point.catcher == Catcher.CONTROLLER) haptics?.yuck(isRight)
                            confetti.burst(at, ConfettiPalette.DUST, 10, speed = 0.8f, up = 0.3f)
                        }
                        r.kind.category == TreatCategory.SUPER -> {
                            sound.playAt(if (r.startedSugarRush) Sfx.SUGAR_RUSH else if (r.kind == TreatKind.GOLD_COIN) Sfx.CATCH_COIN else Sfx.CATCH_GOLDEN, at)
                            if (point.catcher == Catcher.CONTROLLER) haptics?.golden(isRight)
                            val palette = if (r.kind == TreatKind.RAINBOW_STAR) ConfettiPalette.RAINBOW else ConfettiPalette.GOLD
                            confetti.burst(at, palette, 18, speed = 1.4f, up = 0.6f)
                        }
                        else -> {
                            sound.playAt(Sfx.CATCH_SWEET, at, 0.9f)
                            if (point.catcher == Catcher.CONTROLLER) haptics?.sweet(isRight)
                            confetti.burst(at, ConfettiPalette.RAINBOW, 6, speed = 0.9f, up = 0.4f, size = 0.8f)
                        }
                    }
                    Signs.forCatch(r).forEachIndexed { i, sign ->
                        showSign(sign, Vec3(at.x, at.y + i * 0.09f, at.z), if (treat.lateral >= 0f) 1f else -1f)
                    }
                }
                else -> handle(e) // GoalReached and friends
            }
        }
    }

    private fun yuckSound(kind: TreatKind) =
        when (kind) {
            TreatKind.SPROUT -> Sfx.YUCK_SPROUT
            TreatKind.RUBBER_SPIDER -> Sfx.YUCK_SPIDER
            else -> Sfx.YUCK_WHOOPEE
        }

    /** The treat zips into the hand and vanishes. */
    private fun caughtAnim(treat: Treat, dt: Float) {
        treat.age += dt
        val k = (treat.age / CAUGHT_ANIM).coerceIn(0f, 1f)
        val target = treat.catchTarget?.position
        if (target != null) {
            treat.pos.set(lerp(treat.pos.x, target.x, k), lerp(treat.pos.y, target.y, k), lerp(treat.pos.z, target.z, k))
        }
        treat.transform?.apply {
            position = treat.pos.toVector3()
            scaleVector = Vector3((1f + 0.3f * sin(k * PI.toFloat())) * (1f - k))
        }
        if (k >= 1f) recycle(treat)
    }

    // ------------------------------------------------------------------ missed treats

    /**
     * A treat nobody caught: it keeps going and falls under real gravity, scripted like the flight
     * (no physics: creating a rigid body and collider at the miss would stall the frame),
     * and vanishes as soon as it is below the floor.
     */
    private fun becomeLoose(treat: Treat, thrown: Vector3? = null) {
        val launch =
            if (thrown != null) {
                Vec3(thrown.x, thrown.y, thrown.z)
            } else if (treat.kind == TreatKind.RUBBER_SPIDER) {
                // Boing: hop towards the player's feet.
                val toward = Vec3(eye.x - treat.pos.x, 0f, eye.z - treat.pos.z).normalized()
                Vec3(toward.x * 1.2f, 2.2f, toward.z * 1.2f)
            } else {
                Ballistics.velocityAt(treat.velocity, treat.t)
            }
        treat.state = State.LOOSE
        treat.age = 0f
        treat.from = Vec3(treat.pos.x, treat.pos.y, treat.pos.z)
        treat.velocity = launch
        treat.t = 0f
        treat.spinAxis = Vector3(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, random.nextFloat() - 0.5f).normalize()
        treat.spinSpeed = 4f + random.nextFloat() * 6f
    }

    /** Missed treats keep falling even while the game is paused or over, and vanish below the floor. */
    private fun updateLooseOnly(dt: Float, live: Boolean) {
        val floor = rig.floor
        for (pool in treats.values) for (treat in pool) {
            if (treat.state != State.LOOSE) continue
            treat.age += dt
            treat.t += dt
            val t = treat.t
            treat.pos.set(
                treat.from.x + treat.velocity.x * t,
                treat.from.y + treat.velocity.y * t - 0.5f * FALL_GRAVITY * t * t,
                treat.from.z + treat.velocity.z * t,
            )
            treat.transform?.apply {
                position = treat.pos.toVector3()
                quaternion = Quat(treat.spinAxis, t * treat.spinSpeed)
            }
            if (live && !treat.dropped && treat.age > DROP_AFTER) markDropped(treat)
            if (treat.pos.y < floor || treat.age > LOOSE_MAX_AGE) {
                if (live && !treat.dropped) markDropped(treat)
                recycle(treat)
            }
        }
    }

    private fun markDropped(treat: Treat) {
        treat.dropped = true
        drops++
        controller.dropTreat(treat.kind)
    }

    private fun recycle(treat: Treat) {
        treat.state = State.IDLE
        treat.catchTarget = null
        treat.pivot.enabled = false
        treat.transform?.scaleVector = Vector3(1f)
    }

    // ------------------------------------------------------------------ signs

    private fun showSign(sign: Sign, at: Vec3, outward: Float) {
        // Free slot first; otherwise replace the lowest-priority sign if the new one outranks it.
        val slot =
            signAnims.indexOfFirst { it.sign == null }.takeIf { it >= 0 }
                ?: signAnims.indices.minByOrNull { signAnims[it].sign!!.priority }
                    ?.takeIf { signAnims[it].sign!!.priority <= sign.priority }
                ?: return
        val anim = signAnims[slot]
        anim.sign = sign
        anim.age = 0f
        anim.outward = outward
        // Offset 20 cm up and to the outside so a sign never covers the falling sweets.
        val start = if (sign.atCatchPoint) at + Vec3(0f, 0.2f, 0f) + right * (0.12f * outward) else at
        anim.start.set(start.x, start.y, start.z)
        fx.setSign(slot, sign)
        panels.signs[slot].enabled = true
    }

    private fun updateSigns(dt: Float) {
        signAnims.forEachIndexed { i, anim ->
            if (anim.sign == null) return@forEachIndexed
            anim.age += dt
            if (anim.age >= StageFx.SIGN_LIFE) {
                anim.sign = null
                fx.setSign(i, null)
                panels.signs[i].enabled = false
                return@forEachIndexed
            }
            // Float up 15 cm. The pop and shrink are drawn by the sign panel itself (StageFx.signPop):
            // the entity's scale is never touched after setup.
            val rise = 0.15f * (anim.age / StageFx.SIGN_LIFE)
            panels.signs[i].components[TransformComponent::class.java]?.position =
                Vector3(anim.start.x, anim.start.y + rise, anim.start.z)
        }
    }

    // ------------------------------------------------------------------ HUD & panels

    private fun updateHud(dt: Float, screen: StageScreen) {
        val show = screen == StageScreen.PLAYING || screen == StageScreen.COUNTDOWN || screen == StageScreen.PAUSED
        if (panels.hud.enabled != show) panels.hud.enabled = show
        if (!show) return
        // Fixed in the room, right above the piñata, so score and time are read without looking
        // away from it. Nearer than the piñata (the rope runs behind it), and high enough that, seen
        // from the eyes, its lower edge clears the top of the body, and that the sweets' arcs pass
        // under it: they peak right about this far from the player.
        val pinataTop = PINATA_ABOVE_EYES + (pinataScale - 1f) * 0.15f + ModelCatalog.PINATA_SIZE * pinataScale * 0.5f
        val overPinata = pinataTop * HUD_DISTANCE / PINATA_DISTANCE + HUD_CLEARANCE
        val overThrows = highestThrowAt(HUD_DISTANCE) + HUD_HALF_HEIGHT + THROW_CLEARANCE
        place(panels.hud, eye + forward * HUD_DISTANCE + Vec3(0f, maxOf(overPinata, overThrows), 0f))
    }

    /**
     * How high above the eyes the highest throw of this party passes at [distance] in front of the
     * player: from the piñata at rest (plus its launch jitter) to the top of the catch zone, at the
     * party's flight time.
     */
    private fun highestThrowAt(distance: Float): Float {
        val from = rig.rest + Vec3(0f, LAUNCH_JITTER_UP, 0f)
        val to = CatchZone.inFrontOf(eye, forward).target(0f, 1f)
        val flight = controller.party.value.party.flightSeconds
        val v = Ballistics.launchVelocity(from, to, flight)
        val startDepth = (from.x - eye.x) * forward.x + (from.z - eye.z) * forward.z
        val speedTowards = v.x * forward.x + v.z * forward.z
        if (speedTowards >= 0f) return 0f
        val t = ((distance - startDepth) / speedTowards).coerceIn(0f, flight)
        return Ballistics.positionAt(from, v, t).y - eye.y
    }

    /** The 3D logo, in the slot the title screen leaves for it, while the title is up. */
    private fun updateTitle(dt: Float) {
        val onTitle = controller.party.value.screen == StageScreen.MENU && controller.menu.value.screen == MenuScreen.TITLE
        val slot = if (onTitle) fx.titleSlot.value else null
        val panel = panels.menu.components[TransformComponent::class.java]?.position ?: return
        val viewer = if (input.hasHead) Vec3(input.headPosition.x, input.headPosition.y, input.headPosition.z) else eye
        // The menu is sized so 1 dp is UI_SCALE mm at its distance (see sizePanel).
        title.update(dt, slot, panel, viewer, UI_SCALE * PANEL_DISTANCE * 0.001f)
    }

    private fun updatePanels(dt: Float, screen: StageScreen) {
        // Countdown badge: up during the countdown, and briefly for "Go!".
        goHold = (goHold - dt).coerceAtLeast(0f)
        val showCountdown = screen == StageScreen.COUNTDOWN || goHold > 0f
        if (panels.countdown.enabled != showCountdown) {
            panels.countdown.enabled = showCountdown
            if (!showCountdown) fx.showCountdown(null)
        }

        // First-time hint, during the countdown and the first seconds of play.
        val hint = hintVisible && (screen == StageScreen.COUNTDOWN || (screen == StageScreen.PLAYING && (controller.party.value.hud?.secondsLeft ?: 0) > controller.party.value.party.durationSeconds - 3))
        if (panels.hint.enabled != hint) panels.hint.enabled = hint
        if (!hint && screen == StageScreen.PLAYING) hintVisible = false

        // The one panel spot: pause and results. Scale 0.9 → 1 when it appears.
        val showMenu = screen == StageScreen.MENU || screen == StageScreen.PAUSED || screen == StageScreen.COMPLETE || screen == StageScreen.OVER || screen == StageScreen.FINALE
        if (screen != lastScreen) {
            if (showMenu) menuPop = 0f
            if (screen == StageScreen.MENU) {
                clearRound() // "Party card" or "Quit" mid-round
                sound.playMusic(fast = false, quiet = true) // the menu's quieter loop
            }
            if (screen == StageScreen.PAUSED) sound.pauseMusic()
            if (lastScreen == StageScreen.PAUSED && screen == StageScreen.PLAYING) sound.resumeMusic()
            lastScreen = screen
        }
        if (panels.menu.enabled != showMenu) panels.menu.enabled = showMenu
        if (showMenu) {
            menuPop = (menuPop + dt / 0.2f).coerceAtMost(1f)
            // The party card with its shelf is the tallest panel: show the menu a little smaller.
            val size = if (screen == StageScreen.MENU) MENU_SIZE else 1f
            panels.menu.components[TransformComponent::class.java]?.scaleVector = Vector3(menuScale * size * lerp(0.9f, 1f, menuPop))
        }

        // Party complete: stars pop in one by one, 0.3 s apart, with a rising chime.
        if (resultClock >= 0f) {
            resultClock += dt
            val stars = controller.party.value.result?.stars ?: 0
            val due = ((resultClock - 0.5f) / 0.3f).toInt() + 1
            while (starsPlayed < minOf(stars, due)) {
                sound.play(listOf(Sfx.STAR_1, Sfx.STAR_2, Sfx.STAR_3)[starsPlayed])
                starsPlayed++
            }
        }
    }

    /** The catch rings: shown in the countdown and in play, lit by the closest good treat in flight. */
    private fun updateCatchRing(dt: Float, screen: StageScreen) {
        val show = screen == StageScreen.PLAYING || screen == StageScreen.COUNTDOWN
        if (show) {
            catchers.forEachIndexed { side, point ->
                var best = Float.MAX_VALUE
                if (point.active) {
                    for (pool in treats.values) for (t in pool) {
                        if (t.state != State.FLYING || t.kind.isYucky) continue
                        best = minOf(best, t.pos.distanceSquared(point.position.x, point.position.y, point.position.z))
                    }
                }
                nearest[side] = if (best == Float.MAX_VALUE) best else sqrt(best)
            }
        }
        catchRing.update(dt, catchers, ::reachOf, nearest, show)
    }

    private fun reachOf(point: CatchPoint) = if (point.catcher == Catcher.HAND) HAND_REACH else CONTROLLER_REACH

    // ------------------------------------------------------------------ cleanup

    fun release() {
        sound.stopMusic()
        rig.release()
        root.removeAllChildren()
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Design sizes are "1 px = 1 dmm (1 mm at 1 m)": panels keep the same angular size at any
     * distance. Panels are authored with 1 dp per design px, so at [distance] meters each dp should
     * span `distance` mm; the entity scale converts from the Stage's own dp size. Every panel is then
     * drawn at [UI_SCALE] of that.
     */
    private fun sizePanel(panel: Entity, distance: Float) {
        // The menu is drawn at [MENU_DENSITY] px per Stage px (see PartyStage), so it comes out that
        // much smaller in the room: scale it back up.
        val scale = UI_SCALE * (distance * 0.001f) / panels.metersPerDp / (if (panel === panels.menu) MENU_DENSITY else 1f)
        panel.components[TransformComponent::class.java]?.scaleVector = Vector3(scale)
        if (panel === panels.menu) menuScale = scale
    }

    private fun place(panel: Entity, at: Vec3) {
        panel.components[TransformComponent::class.java]?.position = at.v()
    }

    private fun forwardV() = Vector3(forward.x, forward.y, forward.z)

    private fun poolSize(kind: TreatKind) =
        when (kind.category) {
            TreatCategory.SWEET -> 10
            TreatCategory.SUPER -> 5
            TreatCategory.YUCKY -> 4
        }

    private companion object {

        /** Head pose must have been seen this long before the room is laid out. */
        const val LAYOUT_SETTLE = 1.0f
        const val LAYOUT_TIMEOUT = 3.0f

        /** Menu panels at 80 % of the design angular size: the card with its shelf is tall. */
        const val MENU_SIZE = 0.8f

        /** Longest simulation sub-step: a treat moves < 10 cm per step, well inside a hand's reach. */
        const val MAX_STEP = 0.05f

        /** Longer frames (e.g. resuming from the background) are not replayed in full. */
        const val MAX_FRAME = 1.5f
        const val PINATA_DISTANCE = 1.6f
        const val PINATA_ABOVE_EYES = 0.2f

        const val COUNTDOWN_IN_FRONT = 0.35f
        /** The panel spot sits as far from the player as the piñata, so the V is symmetric. */
        const val PANEL_DISTANCE = PINATA_DISTANCE

        /** Each side of the V: the panel spot this far left of the player's view, the piñata this far right. */
        const val SIDE_ANGLE = (20.0 * PI / 180.0).toFloat()
        const val HUD_DISTANCE = 1.2f

        /** From the top of the piñata (as seen from the eyes) to the HUD's centre: half the bar plus a gap. */
        const val HUD_CLEARANCE = 0.12f

        /** Half the HUD bar's height at its distance, and the air left between it and the sweets. */
        const val HUD_HALF_HEIGHT = 0.07f * UI_SCALE
        const val THROW_CLEARANCE = 0.12f

        /** The most a treat's launch point is jittered upwards (see launch). */
        const val LAUNCH_JITTER_UP = 0.05f
        const val SIGN_DISTANCE = 0.65f
        const val GO_HOLD = 0.7f

        /**
         * Catch radius per hand contact (palm, fingertips) and for a controller: a little more than
         * the hand's own size, so catching feels generous without reaching for distant treats.
         */
        const val HAND_REACH = 0.078f
        const val CONTROLLER_REACH = 0.091f

        /** Seconds past the arrival time before a missed treat is handed to physics. */
        const val PAST_PLAYER = 0.3f
        const val DROP_AFTER = 0.6f
        /** Real gravity for missed treats (the flight uses the lighter game gravity). */
        const val FALL_GRAVITY = 9.81f

        /** A missed treat is gone by then even if it never reached the floor (a deep stairwell). */
        const val LOOSE_MAX_AGE = 4f

        /** Sweets spilled by the last party's burst, and how long they lie around before poofing. */
        const val CANDY_RAIN = 22
        const val CAUGHT_ANIM = 0.14f

        fun Vec3.v() = Vector3(x, y, z)

        fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    }
}

/**
 * Pixel density the menu panel is drawn at, relative to the Stage's. Every attachment is capped at
 * the Stage's height (1440 px = 720 dp), explicit size or not, and the menu's screens run to
 * ~1000 dp; at 0.6 they fit up to 1200 dp. `PartyWorld.sizePanel` scales the entity back up, so
 * the size in the room is unchanged.
 */
const val MENU_DENSITY = 0.6f

/**
 * Every panel (menu, HUD, signs, countdown, hint) and the 3D title logo with it, as a share of the
 * design's "1 px = 1 mm at 1 m" size: at full size the panels read too big in the headset.
 */
const val UI_SCALE = 0.7f
