package com.pico.theelectricfactory.vibelab.game

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LookAtComponent
import com.pico.spatial.core.ecs.LookAtForwardDirection
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.domain.model.Vec3
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where the title screen left room for the 3D logo: the slot's centre relative to the menu
 * attachment's centre, and its width, in the menu's dp (x right, y down, as Compose lays out).
 */
data class TitleSlot(val centerX: Float, val centerY: Float, val width: Float)

/**
 * The 3D "Piñata POP" logo (`assets/models/title/`), shown on the title screen in the slot the
 * menu panel leaves for it, so it sits exactly where the 2D title was and moves with the panel.
 * It is a lit PBR model like the piñata, so the room's light and [StageLights] shade both alike.
 *
 * It billboards exactly like the panels and signs (a [LookAtComponent] on the viewer, upright),
 * and inside that it pops in when the title appears (a small overshoot), then floats: a slow bob
 * and a slight sway, out of step, so it never reads as a sticker pinned to the panel.
 */
class TitleLogo(root: Entity, library: ModelLibrary) {
    /** Placed in the slot and turned to the viewer by its LookAt, as the panels are. */
    private val holder = Entity().apply {
        enabled = false
        root.addChild(this)
        // Attach first: configuring a detached LookAtComponent silently does nothing.
        components.set(LookAtComponent())
        components[LookAtComponent::class.java]?.apply {
            setViewerAsTarget()
            alignLocalUpToWorldUp = true
            lookAtForwardDirection = LookAtForwardDirection.POSITIVE_Z
        }
    }

    /** The float (bob, sway, pop) inside the billboard, so the LookAt never overrides it. */
    private val float = Entity().apply { holder.addChild(this) }

    init {
        library.instantiateWhole(ModelCatalog.TITLE.file, ModelCatalog.TITLE.node)?.let { float.addChild(it) }
    }

    private var shown = 0f
    private var clock = 0f

    /**
     * Places the logo over the menu panel at [panel] (Stage space), facing [viewer], in [slot]
     * (null hides it). [metersPerDp] is the menu's size in the room per dp.
     */
    fun update(dt: Float, slot: TitleSlot?, panel: Vector3, viewer: Vec3, metersPerDp: Float) {
        val visible = slot != null
        shown = if (visible) (shown + dt / POP_SECONDS).coerceAtMost(1f) else 0f
        if (holder.enabled != visible) holder.enabled = visible
        if (slot == null) return
        clock += dt

        // The panel turns to face the viewer, upright: build the same frame.
        var tx = viewer.x - panel.x
        var tz = viewer.z - panel.z
        val len = sqrt(tx * tx + tz * tz).coerceAtLeast(1e-4f)
        tx /= len
        tz /= len
        val rx = tz // panel right = up × towards viewer
        val rz = -tx

        val ref = ModelCatalog.TITLE
        val scale = slot.width * metersPerDp / ref.width
        val height = ref.height * scale
        // Slot centre in the room, then down to the logo's base (its pivot), and forward by half its
        // depth so its back rests on the panel's plane instead of cutting through it.
        val cx = panel.x + rx * slot.centerX * metersPerDp + tx * ref.depth * scale * 0.5f
        val cy = panel.y - slot.centerY * metersPerDp - height / 2f
        val cz = panel.z + rz * slot.centerX * metersPerDp + tz * ref.depth * scale * 0.5f

        val bob = sin(clock * 2f * PI.toFloat() / BOB_PERIOD) * BOB_HEIGHT
        val sway = sin(clock * 2f * PI.toFloat() / SWAY_PERIOD + 1.1f) * SWAY_ANGLE
        val pop = popScale(shown)
        holder.components[TransformComponent::class.java]?.apply {
            position = Vector3(cx, cy, cz)
            scaleVector = Vector3(scale)
        }
        float.components[TransformComponent::class.java]?.apply {
            // In the logo's own units (the holder scales it): the bob is in meters, so unscale it.
            position = Vector3(0f, bob / scale, 0f)
            quaternion = Quat(Vector3.UP, sway)
            scaleVector = Vector3(pop)
        }
    }

    /** 0 → a little past 1 → 1: ease-out with overshoot. */
    private fun popScale(t: Float): Float {
        val c = 1.70158f * 1.2f
        val u = t - 1f
        return (1f + (c + 1f) * u * u * u + c * u * u).coerceAtLeast(0.001f)
    }

    private companion object {
        const val POP_SECONDS = 0.55f
        const val BOB_PERIOD = 3.2f
        const val BOB_HEIGHT = 0.012f
        const val SWAY_PERIOD = 5.1f
        const val SWAY_ANGLE = 0.045f
    }
}
