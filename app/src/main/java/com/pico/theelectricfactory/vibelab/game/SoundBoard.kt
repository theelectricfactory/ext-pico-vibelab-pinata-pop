package com.pico.theelectricfactory.vibelab.game

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import android.util.Log
import com.pico.spatial.core.ecs.ChannelAudioComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.domain.model.AppSettings
import kotlinx.coroutines.flow.StateFlow

/** Every sound in `assets/audio/`. */
enum class Sfx(val file: String, val spatial: Boolean) {
    CATCH_SWEET("catch_sweet", true),
    CATCH_COIN("catch_coin", true),
    CATCH_GOLDEN("catch_golden", true),
    SUGAR_RUSH("sugar_rush", true),
    YUCK_SPROUT("yuck_sprout", true),
    YUCK_SPIDER("yuck_spider", true),
    YUCK_WHOOPEE("yuck_whoopee", true),
    PINATA_RATTLE("pinata_rattle", true),
    PINATA_THROW("pinata_throw", true),
    PAPER_RUSTLE("paper_rustle", true),
    PINATA_BURST("pinata_burst", false),
    TIMER_TICK("timer_tick", false),
    COUNTDOWN_BEAT("countdown_beat", false),
    COUNTDOWN_GO("countdown_go", false),
    GOAL_REACHED("goal_reached", false),
    STAR_1("star_1", false),
    STAR_2("star_2", false),
    STAR_3("star_3", false),
    PARTY_COMPLETE("party_complete", false),
    PARTY_OVER("party_over", false),

    /** Every tap on a panel control (buttons, toggles, picker, shelf). */
    UI_CLICK("ui_click", false),
}

/**
 * Sound for one Stage visit.
 *
 * Effects (catches, throws, yucks, fanfares, countdown, ticks, the UI tap) play through Android's
 * [SoundPool]: the SDK's `AudioPlayerController.play()` blocks the main thread on the system audio
 * service on every call, and the SDK refuses calls from any other thread. SoundPool's play does
 * not block. The spatial effects are
 * approximated: an equal-power stereo pan from the listener's head to the source, and a gentle fall
 * off with distance ([listen] is fed the head pose every frame).
 *
 * Music: the party loop plays quietly in the menu ([MENU_LEVEL]) and through the countdown, and at
 * "Go!" the same loop just turns up — it is never restarted for that, since every SDK play()
 * blocks the main thread. The hurried loop takes over for the last ten
 * seconds. It stays on the SDK's head-locked [ChannelAudioComponent].
 *
 * Follows the Settings toggles live. Sounds off: no effect starts, in the game or the UI. Music off:
 * the loop is paused where it is, and turning it back on resumes it from there.
 */
class SoundBoard(root: Entity, private val settings: StateFlow<AppSettings>, context: Context) {
    private val pool =
        SoundPool.Builder()
            .setMaxStreams(MAX_STREAMS)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
    private val soundIds = mutableMapOf<Sfx, Int>()
    private val loaded = HashSet<Int>()

    // The listener: the head's position and its level forward/right directions.
    private var headX = 0f
    private var headY = 1.6f
    private var headZ = 0f
    private var rightX = 1f
    private var rightZ = 0f

    private val musicEntity = Entity().apply { components.set(ChannelAudioComponent(MUSIC_VOLUME)); root.addChild(this) }
    private val music = mutableMapOf<Boolean, AudioPlayerController>()

    /** The loop the game wants (null: silence) and whether it plays at the menu's lower level. */
    private var wantedFast: Boolean? = null
    private var quiet = false

    /** The game is paused: the loop waits. */
    private var gamePaused = false

    /** The wanted loop has been started since it was asked for. */
    private var started = false

    /** Its controller is paused by us (game paused or music turned off). */
    private var held = false

    private var musicOn = settings.value.music
    private var musicWatch = 0f
    private var musicStartedAt = 0L
    private var musicHeldAt = 0L
    private val musicLength = mutableMapOf<Boolean, Long>()

    private var musicResources = mutableListOf<AudioResource>()

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) loaded += id else Log.w(TAG, "Sound $id failed to load ($status)") }
        for (sfx in Sfx.entries) {
            try {
                context.assets.openFd("audio/${sfx.file}.wav").use { soundIds[sfx] = pool.load(it, 1) }
            } catch (e: Exception) {
                Log.w(TAG, "Missing sound ${sfx.file}", e)
            }
        }
        for (fast in listOf(false, true)) {
            val name = if (fast) "music_party_fast" else "music_party"
            try {
                val res = AudioResource.load(name, "asset://audio/$name.wav", LoadType.FROM_ASSETS)
                musicResources += res
                music[fast] = musicEntity.prepareAudio(res).apply { setLoop(true) }.also { musicLength[fast] = it.getDuration() }
            } catch (e: Exception) {
                Log.w(TAG, "Missing music $name", e)
            }
        }
    }

    /** The listener's head this frame (Stage space), for the spatial effects' pan and distance. */
    fun listen(head: Vector3, forward: Vector3) {
        headX = head.x
        headY = head.y
        headZ = head.z
        // Level right direction: forward × up, on the floor plane.
        val len = sqrt(forward.x * forward.x + forward.z * forward.z)
        if (len > 1e-4f) {
            rightX = -forward.z / len
            rightZ = forward.x / len
        }
    }

    /** A spatial one-shot at [position] (Stage space; the root sits at the Stage origin). */
    fun playAt(sfx: Sfx, position: Vector3, volume: Float = 1f) {
        if (!settings.value.sounds) return
        if (!sfx.spatial) return play(sfx, volume)
        val dx = position.x - headX
        val dy = position.y - headY
        val dz = position.z - headZ
        val distance = sqrt(dx * dx + dy * dy + dz * dz)
        val flat = sqrt(dx * dx + dz * dz)
        // -1 hard left … +1 hard right, from the source's direction in the floor plane.
        val pan = if (flat > 1e-4f) ((dx * rightX + dz * rightZ) / flat).coerceIn(-1f, 1f) else 0f
        val gain = volume / (1f + FALL_OFF * (distance - NEAR).coerceAtLeast(0f))
        val angle = (pan + 1f) * (PI.toFloat() / 4f) // equal-power pan
        fire(sfx, gain * cos(angle) * SQRT2, gain * sin(angle) * SQRT2)
    }

    /** A head-locked one-shot (fanfares, countdown, ticks, the UI tap). */
    fun play(sfx: Sfx, volume: Float = 1f) {
        if (!settings.value.sounds) return
        val v = volume * HEAD_LOCKED_LEVEL
        fire(sfx, v, v)
    }

    private fun fire(sfx: Sfx, left: Float, right: Float) {
        val id = soundIds[sfx] ?: return
        if (id !in loaded) return
        pool.play(id, left.coerceIn(0f, 1f), right.coerceIn(0f, 1f), 1, 0, 1f)
    }

    /** The tap sound of every panel control. */
    fun click() = play(Sfx.UI_CLICK, 0.8f)

    /**
     * Starts the party loop ([quiet] in the menu), or switches to the hurried one for the last ten
     * seconds. Asking for the loop already wanted only changes its level.
     */
    fun playMusic(fast: Boolean, quiet: Boolean = false) {
        if (wantedFast == fast) {
            if (this.quiet != quiet) {
                this.quiet = quiet
                music[fast]?.let { c -> val level = musicLevel(); c.setVolume(level) }
            }
            return
        }
        music[!fast]?.let { c -> c.stop() }
        wantedFast = fast
        this.quiet = quiet
        gamePaused = false
        started = false
        held = false
        musicWatch = 0f
        syncMusic()
    }

    fun stopMusic() {
        val all = music.values.toList()
        all.forEach { it.stop() }
        wantedFast = null
        gamePaused = false
        started = false
        held = false
    }

    fun pauseMusic() {
        gamePaused = true
        syncMusic()
    }

    fun resumeMusic() {
        gamePaused = false
        syncMusic()
    }

    private fun audible() = wantedFast != null && !gamePaused && settings.value.music

    /** Brings the wanted loop's controller in line with [audible]: start, hold or resume it. */
    private fun syncMusic() {
        val controller = wantedFast?.let { music[it] } ?: return
        val now = SystemClock.elapsedRealtime()
        if (!audible()) {
            if (started && !held) {
                controller.pause()
                held = true
                musicHeldAt = now
            }
            return
        }
        if (!started) {
            restartMusic(controller)
            started = true
            held = false
        } else if (held) {
            val level = musicLevel()
            controller.setVolume(level)
            controller.resume()
            held = false
            musicStartedAt += now - musicHeldAt
        }
    }

    /**
     * Call every frame. The SDK does not reliably honour [AudioPlayerController.setLoop] (the loop
     * can end and leave silence), so whenever the loop that should be playing has run its length,
     * it is started again from the top.
     */
    fun keepMusicAlive(dt: Float) {
        applyMusicSetting()
        val fast = wantedFast ?: return
        if (!audible() || !started || held) return
        musicWatch += dt
        if (musicWatch < MUSIC_WATCH) return
        musicWatch = 0f
        val controller = music[fast] ?: return
        val length = musicLength[fast] ?: 0L
        val played = SystemClock.elapsedRealtime() - musicStartedAt
        val ended = length > 0 && played >= length - MUSIC_END_SLACK_MS
        // Only our own clock: the player's isPlaying()/isCompleted() block the main thread too, and
        // their flags are not reliable.
        if (ended) {
            restartMusic(controller)
        }
    }

    private fun restartMusic(controller: AudioPlayerController) {
        val level = musicLevel()
        controller.stop()
        controller.seekTo(0)
        controller.setLoop(true)
        controller.setVolume(level)
        controller.play()
        musicStartedAt = SystemClock.elapsedRealtime()
    }

    /** The Music toggle, applied as soon as it flips: off pauses the loop, on resumes it. */
    private fun applyMusicSetting() {
        val on = settings.value.music
        if (on == musicOn) return
        musicOn = on
        syncMusic()
    }

    private fun musicLevel() = if (quiet) MENU_LEVEL else 1f

    fun release() {
        stopMusic()
        pool.release()
        music.values.forEach { it.close() }
        musicResources.forEach { it.close() }
    }

    private companion object {
        const val TAG = "SoundBoard"
        const val MUSIC_VOLUME = 0.55f

        /** Effects that can sound at once; the oldest is cut beyond that. */
        const val MAX_STREAMS = 12

        /** Head-locked effects' level (the old UI channel's gain). */
        const val HEAD_LOCKED_LEVEL = 0.9f

        /** Spatial effects play at full level up to this distance (m)… */
        const val NEAR = 0.6f

        /** …then fall off as 1 / (1 + FALL_OFF × metres beyond it). */
        const val FALL_OFF = 0.5f

        /** Equal-power pan scale, so a centred source keeps its full level. */
        val SQRT2 = sqrt(2f)

        /** The menu plays the party loop at this share of its in-party level. */
        const val MENU_LEVEL = 0.35f

        /** Seconds between checks that the music loop has run its length. */
        const val MUSIC_WATCH = 0.1f

        /** Restart this close to the end, so a missed loop leaves no audible gap. */
        const val MUSIC_END_SLACK_MS = 60L
    }
}
