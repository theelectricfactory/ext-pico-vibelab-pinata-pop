package com.pico.theelectricfactory.vibelab.domain.rules

/**
 * The piñata cracking open for each volley of sweets and closing again. It [open]s as it starts
 * shaking before a throw (0 → 1 in [OPEN_SECONDS], easing out) and stays open; once the sweets are
 * out it is [release]d, holds a moment ([RELEASE_HOLD]) and closes back to exactly 0 over
 * [CLOSE_SECONDS]. Nothing accumulates: once closed the piñata is whole.
 *
 * Opening again while it is still open starts from wherever it is, so the pieces never jump; if a
 * release never comes (the round ended mid-shake), it closes by itself after [MAX_OPEN_SECONDS].
 * Pure Kotlin, free of the Spatial SDK.
 */
class CrackPulse {
    /** 0 = closed (every piece home), 1 = fully open. */
    var amount = 0f
        private set

    /** True while opening, open or closing. */
    val active: Boolean
        get() = state != State.IDLE

    private enum class State { IDLE, OPENING, HOLDING, CLOSING }

    private var state = State.IDLE
    private var clock = 0f
    private var from = 0f
    private var openFor = 0f

    /** Starts opening (the shake before a throw). */
    fun open() {
        from = amount
        clock = 0f
        openFor = 0f
        state = State.OPENING
    }

    /** The sweets are out: hold a moment, then close. */
    fun release() {
        if (state == State.IDLE || state == State.CLOSING) return
        state = State.HOLDING
        clock = 0f
    }

    fun reset() {
        amount = 0f
        state = State.IDLE
    }

    fun update(dt: Float) {
        if (state == State.IDLE) return
        clock += dt
        openFor += dt
        when (state) {
            State.OPENING -> {
                val t = (clock / OPEN_SECONDS).coerceAtMost(1f)
                amount = from + (1f - from) * (1f - (1f - t) * (1f - t)) // ease out, then stays open
                if (openFor >= MAX_OPEN_SECONDS) release()
            }
            State.HOLDING -> {
                // Finish opening if the release came early, then close after the hold.
                amount = (amount + dt / OPEN_SECONDS).coerceAtMost(1f)
                if (clock >= RELEASE_HOLD) {
                    from = amount
                    clock = 0f
                    state = State.CLOSING
                }
            }
            State.CLOSING -> {
                val t = clock / CLOSE_SECONDS
                if (t >= 1f) {
                    amount = 0f
                    state = State.IDLE
                } else {
                    amount = from * (1f - t * t * (3f - 2f * t)) // smoothstep down
                }
            }
            State.IDLE -> Unit
        }
    }

    companion object {
        const val OPEN_SECONDS = 0.15f
        const val RELEASE_HOLD = 0.15f
        const val CLOSE_SECONDS = 0.4f

        /** Closes by itself if no throw follows the shake within this long. */
        const val MAX_OPEN_SECONDS = 2f

        /** Each piece opens by (its position − the pieces' centre) × a factor in this range. */
        const val MIN_OPEN = 0.1f
        const val MAX_OPEN = 0.25f

        /**
         * The opening factor for a piece whose direction from the centre has [front] as its
         * component towards the player (−1 back … 1 front): the side the sweets come out of opens
         * most. [jitter] (0…1) adds a little variety.
         */
        fun openFactor(front: Float, jitter: Float): Float {
            val facing = ((front.coerceIn(-1f, 1f) + 1f) / 2f)
            val mix = (0.75f * facing + 0.25f * jitter.coerceIn(0f, 1f))
            return MIN_OPEN + (MAX_OPEN - MIN_OPEN) * mix
        }
    }
}
