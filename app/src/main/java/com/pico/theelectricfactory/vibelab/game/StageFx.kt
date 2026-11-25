package com.pico.theelectricfactory.vibelab.game

import com.pico.theelectricfactory.vibelab.domain.rules.Sign
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A sign on show in a slot; [serial] tells two equal signs in a row apart, so each one pops. */
data class ShownSign(val sign: Sign, val serial: Int)

/**
 * The short-lived visuals the 3D world decides and the Stage panels draw: which countdown badge
 * is up and what the two sign slots say. Written only when something changes — never per frame —
 * so the panels recompose a few times a second at most.
 *
 * Their pop animations run inside the panels (a graphics layer), never on the panel entities:
 * changing an attachment entity's scale every frame makes every panel of the Stage recompose and
 * re-lay out every frame.
 */
class StageFx {
    /** 3, 2, 1, 0 for "Go!", or null when no badge is up. */
    private val _countdown = MutableStateFlow<Int?>(null)
    val countdown: StateFlow<Int?> = _countdown.asStateFlow()

    private val _signs = List(SIGN_SLOTS) { MutableStateFlow<ShownSign?>(null) }
    val signs: List<StateFlow<ShownSign?>> = _signs.map { it.asStateFlow() }
    private var serial = 0

    /** Where the title screen left room for the 3D logo, or null while it is not on screen. */
    private val _titleSlot = MutableStateFlow<TitleSlot?>(null)
    val titleSlot: StateFlow<TitleSlot?> = _titleSlot.asStateFlow()

    /** Reported by the title screen's layout (only when it changes). */
    fun setTitleSlot(slot: TitleSlot?) {
        _titleSlot.value = slot
    }

    internal fun showCountdown(value: Int?) {
        _countdown.value = value
    }

    internal fun setSign(slot: Int, sign: Sign?) {
        _signs[slot].value = sign?.let { ShownSign(it, ++serial) }
    }

    companion object {
        const val SIGN_SLOTS = 2

        /** Seconds a sign stays up (the world hides it then; the panel's pop follows the same clock). */
        const val SIGN_LIFE = 1.1f

        /** A sign's size over its life [age] (s): pops 0 → 1.15 → 1 in 150 ms, shrinks away at the end. */
        fun signPop(age: Float): Float =
            when {
                age < 0.1f -> 1.15f * (age / 0.1f)
                age < 0.15f -> 1.15f + (1f - 1.15f) * ((age - 0.1f) / 0.05f)
                age > SIGN_LIFE - 0.15f -> ((SIGN_LIFE - age) / 0.15f).coerceAtLeast(0f)
                else -> 1f
            }

        /** The countdown badge's pop on each beat: from this size back to 1 in [COUNTDOWN_POP_MS]. */
        const val COUNTDOWN_POP = 1.4f
        const val COUNTDOWN_POP_MS = 250
    }
}
