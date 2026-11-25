package com.pico.theelectricfactory.vibelab.domain.rules

import kotlin.math.sin

/**
 * The piñata on its rope, as a pendulum: angles in radians, rates in radians per second.
 *
 * [roll] swings the rope sideways and [pitch] towards or away from the player (positive is away).
 * The body hangs from the rope's end on a stiff, damped spring ([bodyRoll], [bodyPitch], relative
 * to the rope), driven by the rope's own acceleration: when the rope changes direction the body
 * lags behind and then catches up, which is what makes it read as a heavy thing on a string rather
 * than a stiff stick. [twist] turns it about the rope, on the rope's own weak torsion spring, so it
 * slowly winds one way, unwinds and overshoots, the way a real piñata never quite faces you.
 *
 * A faint breeze (slow, out-of-step waves) keeps it from ever hanging dead still. Game events and
 * the player's hands add motion with [push]. Pure Kotlin, free of the Spatial SDK.
 */
class Swing {
    var roll = 0f
        private set
    var pitch = 0f
        private set
    var bodyRoll = 0f
        private set
    var bodyPitch = 0f
        private set
    var twist = 0f
        private set

    var rollRate = 0f
        private set
    var pitchRate = 0f
        private set
    private var twistRate = 0f
    private var bodyRollRate = 0f
    private var bodyPitchRate = 0f
    private var clock = 0f

    /** Adds angular speed, as a knock on the piñata would. */
    fun push(roll: Float, pitch: Float, twist: Float = 0f) {
        rollRate += roll
        pitchRate += pitch
        twistRate += twist
    }

    /**
     * Advances [dt] seconds for a pendulum whose bob (the body's centre) hangs [length] meters
     * below the pivot. Integrates in short steps so a long frame cannot blow it up.
     */
    fun update(dt: Float, length: Float) {
        var left = dt.coerceAtMost(MAX_FRAME)
        val stiffness = GRAVITY / length.coerceAtLeast(0.1f)
        while (left > 0f) {
            val h = left.coerceAtMost(STEP)
            left -= h

            clock += h
            val breezeRoll = BREEZE * (sin(clock * 0.6f) + 0.6f * sin(clock * 1.7f + 1.3f))
            val breezePitch = BREEZE * 0.5f * (sin(clock * 0.45f + 2f) + 0.5f * sin(clock * 1.3f))
            val breezeTwist = TWIST_BREEZE * (sin(clock * 0.31f + 0.7f) + 0.4f * sin(clock * 0.83f))

            // Rope: gravity pulls it back to hanging straight, air slowly damps it.
            val rollAccel = -stiffness * sin(roll) - DAMPING * rollRate + breezeRoll
            val pitchAccel = -stiffness * sin(pitch) - DAMPING * pitchRate + breezePitch
            rollRate += rollAccel * h
            pitchRate += pitchAccel * h
            roll = (roll + rollRate * h).coerceIn(-MAX_ANGLE, MAX_ANGLE)
            pitch = (pitch + pitchRate * h).coerceIn(-MAX_ANGLE, MAX_ANGLE)

            // Body: springs back in line with the rope, kicked the other way by the rope's acceleration.
            bodyRollRate += (-BODY_STIFFNESS * bodyRoll - BODY_DAMPING * bodyRollRate - BODY_LAG * rollAccel) * h
            bodyPitchRate += (-BODY_STIFFNESS * bodyPitch - BODY_DAMPING * bodyPitchRate - BODY_LAG * pitchAccel) * h
            bodyRoll = (bodyRoll + bodyRollRate * h).coerceIn(-MAX_BODY_ANGLE, MAX_BODY_ANGLE)
            bodyPitch = (bodyPitch + bodyPitchRate * h).coerceIn(-MAX_BODY_ANGLE, MAX_BODY_ANGLE)

            // Twist: a weak, lightly damped spring, so it turns slowly and overshoots.
            twistRate += (-TWIST_STIFFNESS * twist - TWIST_DAMPING * twistRate + breezeTwist) * h
            twist = (twist + twistRate * h).coerceIn(-MAX_TWIST, MAX_TWIST)
        }
    }

    private companion object {
        const val GRAVITY = 9.8f
        const val STEP = 1f / 120f
        const val MAX_FRAME = 0.25f

        /** Per second: a big swing takes ~10 s to settle, like a light piñata in still air. */
        const val DAMPING = 0.35f

        /** Rad/s²: sways it ~3° at rest. */
        const val BREEZE = 0.3f
        const val MAX_ANGLE = 0.6f

        const val BODY_STIFFNESS = 45f
        const val BODY_DAMPING = 4f
        const val BODY_LAG = 0.6f
        const val MAX_BODY_ANGLE = 0.35f

        /** A ~5.5 s turn-and-back: twine is soft in torsion. */
        const val TWIST_STIFFNESS = 1.3f
        const val TWIST_DAMPING = 0.25f
        const val TWIST_BREEZE = 0.06f
        const val MAX_TWIST = 1.6f
    }
}
