package com.pico.theelectricfactory.vibelab.game

import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System

/**
 * The frame loop. Systems are global and run once per open container per frame, each time with
 * that container's scene — so it only advances the world from the scene that holds the world's
 * root, and never twice in the same frame.
 */
class GameSystem : System() {
    private var lastFrameNanos = 0L

    override fun update(context: SceneUpdateContext) {
        val world = active ?: return
        if (context.scene.findById(world.root.id) == null) return
        val now = java.lang.System.nanoTime()
        if (now - lastFrameNanos < SAME_FRAME_NANOS) return
        lastFrameNanos = now
        world.update(context.deltaTime)
    }

    companion object {
        /** Set by the Stage while a party world exists; main thread only. */
        @Volatile
        var active: PartyWorld? = null

        /** Shorter than any display frame (90 Hz = 11 ms). */
        private const val SAME_FRAME_NANOS = 4_000_000L
    }
}
