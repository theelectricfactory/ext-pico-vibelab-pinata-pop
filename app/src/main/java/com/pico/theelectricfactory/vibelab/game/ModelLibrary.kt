package com.pico.theelectricfactory.vibelab.game

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3

/**
 * The loaded .glb files, kept out of any scene and used only as clone sources.
 *
 * Load once per Stage visit with [load] (each file is read from `assets/` off the main thread by
 * the SDK), then [instantiate] builds ready-to-place copies. Cloning is slow, so callers build
 * their pools up front rather than cloning mid-round.
 */
class ModelLibrary private constructor(private val files: Map<String, Entity>) {
    /**
     * A new pivot entity holding the model, centred on the pivot and scaled so its longest side
     * is [targetSize] meters. Spinning the pivot spins the model about its own centre.
     */
    fun instantiate(ref: ModelRef, targetSize: Float): Entity? {
        val source = files[ref.file]?.findEntity(ref.node) ?: return null
        val model = source.clone(Entity.CloneOptions(recursive = true, shouldShareMaterialInstance = true)) ?: return null
        val s = targetSize / ref.maxDimension
        model.components[TransformComponent::class.java]?.apply {
            position = Vector3(-ref.center.x * s, -ref.center.y * s, -ref.center.z * s)
            scaleVector = Vector3(s)
        }
        return Entity().apply {
            setName("${ref.node}_pivot")
            addChild(model)
        }
    }

    /**
     * A copy of the whole node [node] of [file], as authored (no re-centring or scaling) — for
     * models whose own pivot matters, like the piñatas hanging from their rope.
     */
    fun instantiateWhole(file: String, node: String): Entity? =
        files[file]?.findEntity(node)?.clone(Entity.CloneOptions(recursive = true, shouldShareMaterialInstance = true))

    fun release() {
        files.values.forEach { it.destroy() }
    }

    companion object {
        suspend fun load(paths: Set<String>): ModelLibrary =
            ModelLibrary(paths.associateWith { Entity.loadSuspend("asset://$it") })
    }
}
