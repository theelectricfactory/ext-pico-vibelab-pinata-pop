package com.pico.theelectricfactory.vibelab.game

import android.util.Log
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.simulation.CollisionCastHitMode
import com.pico.spatial.core.ecs.simulation.CollisionFilter
import com.pico.spatial.core.ecs.simulation.CollisionGroup
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.lifecycle.Cancellable
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.sense.base.AnchorUpdate
import com.pico.spatial.sense.base.AnchorUpdateSubscriber
import com.pico.spatial.sense.mesh.MeshAnchor
import com.pico.spatial.sense.mesh.MeshTrackingManager
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Collision group of the room mesh (only ever ray cast against). */
object Groups {
    val TREAT = CollisionGroup(2u)
    val ROOM = CollisionGroup(4u)
}

/**
 * The real room as invisible, static colliders, ray cast to find the ceiling the piñata's rope is
 * tied to and the floor under it ([ceilingAbove], [surfaceBelow]). Nothing collides with them:
 * missed treats fall on a scripted path.
 *
 * Source: the headset's spatial mesh (`MeshTrackingManager`, Full Space only), turned into static
 * mesh colliders exactly as PICO's spatial-mesh sample does.
 *
 * Cooking a collider from a mesh chunk is expensive and runs on the main thread, and the scan keeps
 * updating while the player moves. So while [hold] is on (a round in progress) updates are only
 * remembered, the latest per chunk, and rebuilt afterwards one at a time, [REBUILD_GAP_MS] apart.
 */
class RoomColliders(private val root: Entity) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val meshes = mutableMapOf<UUID, Entity>()
    private val loading = mutableMapOf<UUID, Job>()

    /** Chunks updated while [hold] was on: rebuilt once it is off. */
    private val held = LinkedHashMap<UUID, MeshAnchor>()
    private var draining: Job? = null

    /** On during a round: no collider is cooked until it is switched off again. */
    var hold: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (!value) drainHeld()
        }
    private var subscription: Cancellable? = null
    // Global: mesh colliders are destroyed and rebuilt as the scan updates, and destroying one
    // would otherwise release this shared material for the rest. Closed in stop().
    private val material = PhysicsMaterialResource(0.5f, 0.4f, BOUNCE).apply { toGlobal() }

    fun start() {
        // Subscribe before start(), as the SDK requires.
        subscription = MeshTrackingManager.subscribeAnchorUpdate(
            AnchorUpdateSubscriber<MeshAnchor> { update -> scope.launch { onUpdate(update) } },
        )
        try {
            MeshTrackingManager.start()
        } catch (e: Exception) {
            Log.w(TAG, "Spatial mesh unavailable; using the flat floor only", e)
        }
    }

    /** Subscribes and starts the mesh again: it reports no room until the player has allowed it. */
    fun restartTracking() {
        subscription?.cancel()
        subscription = null
        try {
            MeshTrackingManager.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Mesh tracking stop failed", e)
        }
        start()
    }

    private fun onUpdate(update: AnchorUpdate<MeshAnchor>) {
        val anchor = update.anchor
        when (update.event) {
            AnchorUpdate.Event.REMOVED -> {
                held.remove(anchor.anchorUUID)
                loading.remove(anchor.anchorUUID)?.cancel()
                meshes.remove(anchor.anchorUUID)?.destroy()
            }
            else -> {
                loading.remove(anchor.anchorUUID)?.cancel()
                if (hold) {
                    held[anchor.anchorUUID] = anchor
                } else {
                    loading[anchor.anchorUUID] = scope.launch { rebuild(anchor) }
                }
            }
        }
    }

    /** Rebuilds the chunks held during the round, one at a time, until done or held again. */
    private fun drainHeld() {
        if (draining?.isActive == true) return
        draining =
            scope.launch {
                while (!hold && held.isNotEmpty()) {
                    val id = held.keys.first()
                    val anchor = held.remove(id) ?: continue
                    rebuild(anchor)
                    delay(REBUILD_GAP_MS)
                }
            }
    }

    private suspend fun rebuild(anchor: MeshAnchor) {
        // The tracker can hand over a chunk the SDK cannot build a mesh or a collider from ("Create
        // RawMesh failed": empty or degenerate while it is still scanning). That must never take the
        // app down: skip it and keep whatever collider that chunk had; its next update retries.
        val shape =
            try {
                val mesh = withContext(Dispatchers.IO) { MeshResource.loadFromMeshAnchor(anchor.anchorUUID) }
                ShapeResource.createStaticMesh(mesh)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Skipped a room mesh chunk the SDK could not build: ${e.message}")
                loading.remove(anchor.anchorUUID)
                return
            }
        // Static (no rigid body); rebuilt whole on every update, since the collider shape is cooked from the mesh.
        meshes.remove(anchor.anchorUUID)?.destroy()
        val entity =
            Entity().apply {
                components.set(
                    CollisionComponent(
                        listOf(shape),
                        material,
                        collisionFilter = CollisionFilter(Groups.ROOM, Groups.TREAT),
                    ),
                )
                components[TransformComponent::class.java]?.apply {
                    position = root.convertPositionFrom(anchor.transform.position, null)
                    quaternion = root.convertRotationFrom(anchor.transform.quaternion, null)
                }
            }
        root.addChild(entity)
        meshes[anchor.anchorUUID] = entity
        loading.remove(anchor.anchorUUID)
    }

    /**
     * Height (Stage y) of the first scanned surface straight above [from] within [maxDistance] —
     * the ceiling the piñata's rope is tied to — or null if the mesh has none there (not scanned
     * yet, an open stairwell, no spatial data allowed). Only downward-facing room mesh counts.
     */
    fun ceilingAbove(from: Vector3, maxDistance: Float): Float? = cast(from, Vector3(0f, 1f, 0f), maxDistance, facing = -1f)

    /** Height of the first scanned upward-facing surface below [from] (floor, table), or null. */
    fun surfaceBelow(from: Vector3, maxDistance: Float): Float? = cast(from, Vector3(0f, -1f, 0f), maxDistance, facing = 1f)

    private fun cast(from: Vector3, direction: Vector3, maxDistance: Float, facing: Float): Float? {
        val scene = root.scene ?: return null
        if (meshes.isEmpty()) return null
        val ids = meshes.values.mapTo(HashSet()) { it.id }
        return try {
            scene.rayCast(from, direction, maxDistance, CollisionCastHitMode.ALL, CollisionGroup(CollisionGroup.COLLISION_GROUP_ALL), root)
                .results
                .filter { it.entity.id in ids && it.normal.y * facing > 0.7f }
                .minByOrNull { it.distance }
                ?.position
                ?.y
        } catch (e: Exception) {
            Log.w(TAG, "Room ray cast failed", e)
            null
        }
    }

    fun stop() {
        subscription?.cancel()
        subscription = null
        try {
            MeshTrackingManager.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Mesh tracking stop failed", e)
        }
        scope.cancel()
        held.clear()
        meshes.values.forEach { it.destroy() }
        meshes.clear()
        material.close()
    }

    private companion object {
        const val TAG = "RoomColliders"
        const val BOUNCE = 0.55f

        /** Pause between two held chunks rebuilt after a round, so they never pile into one frame. */
        const val REBUILD_GAP_MS = 150L
    }
}
