package com.pico.theelectricfactory.vibelab.domain.rules

import com.pico.theelectricfactory.vibelab.domain.model.PinataShape

/** Shelf slot variants. */
enum class SlotState {
    /** Played, shows its best stars; can be replayed. */
    DONE,

    /** The next party to play: glows and pulses. */
    NEXT,

    /** Dimmed with a lock; not selectable. */
    LOCKED,
}

data class ShelfSlot(val partyNumber: Int, val shape: PinataShape, val stars: Int, val state: SlotState) {
    val selectable: Boolean
        get() = state != SlotState.LOCKED
}

/**
 * The shelf under the Party card, one slot per party: parties won so far, the next one, the rest locked.
 * A party counts as won once it has at least one star.
 */
object Shelf {
    fun slots(bestStars: List<Int>, shapes: List<PinataShape>): List<ShelfSlot> {
        require(bestStars.size == shapes.size)
        val next = firstUnwon(bestStars)
        return shapes.mapIndexed { i, shape ->
            val number = i + 1
            val state =
                when {
                    bestStars[i] > 0 -> SlotState.DONE
                    number == next -> SlotState.NEXT
                    else -> SlotState.LOCKED
                }
            ShelfSlot(number, shape, bestStars[i], state)
        }
    }

    /** The party the Party card shows by default; the last one once every party is won. */
    fun defaultParty(bestStars: List<Int>): Int = firstUnwon(bestStars) ?: bestStars.size

    fun allWon(bestStars: List<Int>): Boolean = bestStars.all { it > 0 }

    private fun firstUnwon(bestStars: List<Int>): Int? =
        bestStars.indexOfFirst { it == 0 }.takeIf { it >= 0 }?.plus(1)
}
