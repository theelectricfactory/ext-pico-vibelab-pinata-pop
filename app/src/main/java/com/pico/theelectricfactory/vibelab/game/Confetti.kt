package com.pico.theelectricfactory.vibelab.game

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.random.Random

/**
 * Which paper colours a burst uses. [CREPE] is scraps of the piñata itself (its crepe-paper
 * colours), kept in a pool of their own so a shower of scraps never starves the catch confetti.
 */
enum class ConfettiPalette { RAINBOW, GOLD, DUST, CREPE }

/**
 * Paper confetti: small flat flakes from a fixed pool, moved by hand each frame (gravity, drag,
 * flutter). Used for catches, the Go!, goal and party-complete showers, sparkle trails behind
 * super treats, dust from yucky catches, and crepe scraps shaken off the piñata. No entity is
 * created after setup.
 */
class Confetti(root: Entity, private val random: Random = Random.Default) {
    private class Flake(val entity: Entity, val palette: ConfettiPalette) {
        val transform = entity.components[TransformComponent::class.java]
        var life = 0f
        var age = 0f
        val pos = MutableVec()
        val vel = MutableVec()
        var spin = 0f
        var angle = 0f
        lateinit var axis: Vector3
        var size = 1f
    }

    private val flake = MeshResource.createBox(Vector3(0.022f, 0.014f, 0.002f))
    private val colours =
        mapOf(
            ConfettiPalette.RAINBOW to listOf(0xFF4FA3, 0xFF8A3D, 0xFFD23F, 0x2ED3A6, 0x3FB6FF, 0x9B6BFF),
            ConfettiPalette.GOLD to listOf(0xFFB31F, 0xFFD23F, 0xFFF1A8),
            ConfettiPalette.DUST to listOf(0xF1EAFF, 0xD9CCE0, 0xFFFFFF),
            ConfettiPalette.CREPE to listOf(0xF0479A, 0xFFC93C, 0x2EC4D6, 0xFF7B2E, 0x8E5BE8, 0x5CCB5F),
        )
    private val flakes: List<Flake> =
        colours.flatMap { (palette, hexes) ->
            val materials = hexes.map { unlit(it) }
            List(POOL[palette]!!) { i ->
                Flake(ModelEntity(flake, materials[i % materials.size]).apply { enabled = false; root.addChild(this) }, palette)
            }
        }

    /** Throw [count] flakes outwards from [at] at roughly [speed] m/s. */
    /**
     * [count] flakes of [palette] from [at]. With [notTowards] (a level unit direction), no flake
     * heads that way: its horizontal velocity is mirrored, so a burst can stay off the player's side.
     */
    fun burst(
        at: Vector3,
        palette: ConfettiPalette,
        count: Int,
        speed: Float = 1.6f,
        up: Float = 1.2f,
        size: Float = 1f,
        notTowards: Vector3? = null,
    ) {
        var spawned = 0
        for (f in flakes) {
            if (spawned >= count) break
            if (f.palette != palette || f.life > 0f) continue
            spawned++
            f.pos.set(at.x, at.y, at.z)
            var dx = random.nextFloat() * 2 - 1
            val dy = random.nextFloat() * 2 - 1
            var dz = random.nextFloat() * 2 - 1
            if (notTowards != null) {
                val d = dx * notTowards.x + dz * notTowards.z
                if (d > 0f) {
                    dx -= 2f * d * notTowards.x
                    dz -= 2f * d * notTowards.z
                }
            }
            val s = speed * (0.4f + random.nextFloat() * 0.6f)
            f.vel.set(dx * s, dy * s * 0.6f + up * (0.5f + random.nextFloat() * 0.5f), dz * s)
            f.life = 0.7f + random.nextFloat() * 0.6f
            f.age = 0f
            f.spin = 6f + random.nextFloat() * 10f
            f.angle = random.nextFloat() * 6.28f
            f.axis = Vector3(dx, dy, dz + 0.01f).normalize()
            f.size = size * (0.7f + random.nextFloat() * 0.6f)
            f.entity.enabled = true
        }
    }

    fun update(dt: Float) {
        for (f in flakes) {
            if (f.life <= 0f) continue
            f.age += dt
            if (f.age >= f.life) {
                f.life = 0f
                f.entity.enabled = false
                continue
            }
            // Paper: falls slowly, with drag and a side-to-side flutter.
            f.vel.y -= GRAVITY * dt
            val drag = 1f - DRAG * dt
            f.vel.set(f.vel.x * drag, f.vel.y * drag, f.vel.z * drag)
            f.pos.set(f.pos.x + f.vel.x * dt, f.pos.y + f.vel.y * dt, f.pos.z + f.vel.z * dt)
            f.angle += f.spin * dt
            val shrink = ((f.life - f.age) / 0.2f).coerceIn(0f, 1f)
            f.transform?.apply {
                position = f.pos.toVector3()
                quaternion = Quat(f.axis, f.angle)
                scaleVector = Vector3(f.size * shrink)
            }
        }
    }

    fun clear() {
        for (f in flakes) {
            f.life = 0f
            f.entity.enabled = false
        }
    }

    private fun unlit(hex: Int) =
        UnlitMaterial.create().apply {
            setBaseColor(Color4(((hex shr 16) and 255) / 255f, ((hex shr 8) and 255) / 255f, (hex and 255) / 255f, 1f))
        }

    private companion object {
        val POOL = mapOf(ConfettiPalette.RAINBOW to 90, ConfettiPalette.GOLD to 40, ConfettiPalette.DUST to 30, ConfettiPalette.CREPE to 60)
        const val GRAVITY = 2.2f
        const val DRAG = 1.8f
    }
}
