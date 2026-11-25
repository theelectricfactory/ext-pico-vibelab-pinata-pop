package com.pico.theelectricfactory.vibelab.domain.rules

import com.pico.theelectricfactory.vibelab.domain.model.Party
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind
import kotlin.math.ceil
import kotlin.random.Random

enum class Phase { COUNTDOWN, PLAYING, PAUSED, FINISHED }

/** The outcome of a party, as shown on "Party complete" / "Party's over". */
data class PartyResult(
    val partyNumber: Int,
    val sweetness: Int,
    val goal: Int,
    val stars: Int,
    val bestStreak: Int,
    val coins: Int,
    val treatsCaught: Int,
) {
    val goalReached: Boolean
        get() = sweetness >= goal

    /** "So close! Just 32 sweetness short." */
    val shortBy: Int
        get() = (goal - sweetness).coerceAtLeast(0)
}

/** Things that just happened; the game layer turns them into sound, signs and 3D motion. */
sealed interface GameEvent {
    /** 3, 2, 1 — one per second. */
    data class CountdownBeat(val number: Int) : GameEvent

    data object Go : GameEvent

    /** The piñata shakes and rattles: a volley follows in [WIND_UP_SECONDS]. */
    data object WindUp : GameEvent

    data class VolleyThrown(val volley: Volley) : GameEvent

    data class Caught(val result: CatchResult) : GameEvent

    data object SugarRushEnded : GameEvent

    data object GoalReached : GameEvent

    data object TenSecondsLeft : GameEvent

    /** Once per second during the last ten seconds. */
    data class TimerTick(val secondsLeft: Int) : GameEvent

    data class Finished(val result: PartyResult) : GameEvent
}

/** What the HUD needs, read every frame. */
data class SessionSnapshot(
    val phase: Phase,
    val partyNumber: Int,
    val sweetness: Int,
    val goal: Int,
    val secondsLeft: Int,
    val goalReached: Boolean,
    val sugarRush: Boolean,
    /** 3, 2, 1 during the countdown, 0 for "Go!", null otherwise. */
    val countdown: Int?,
) {
    /** The timer turns red at ten seconds. */
    val hurry: Boolean
        get() = phase == Phase.PLAYING && secondsLeft <= 10
}

/**
 * One party, from countdown to result. Pure and frame-driven: call [tick] with the frame's
 * delta time and react to the events it returns. Nothing here knows about entities or sounds.
 */
class GameSession(val party: Party, random: Random = Random.Default) {
    private val planner = VolleyPlanner(party, random)
    private val score = ScoreBoard()

    var phase: Phase = Phase.COUNTDOWN
        private set

    private var phaseBeforePause = Phase.COUNTDOWN
    private var countdownElapsed = 0f
    private var lastBeat = COUNTDOWN_FROM + 1

    /** Seconds of play so far (excludes the countdown and pauses). */
    var elapsed: Float = 0f
        private set

    private var nextVolleyAt = FIRST_VOLLEY_DELAY
    private var windUpSent = false
    private var goalAnnounced = false
    private var hurryAnnounced = false
    private var lastTickSecond = Int.MAX_VALUE
    private var result: PartyResult? = null

    val secondsLeft: Float
        get() = (party.durationSeconds - elapsed).coerceAtLeast(0f)

    fun tick(dt: Float): List<GameEvent> {
        if (dt <= 0f) return emptyList()
        return when (phase) {
            Phase.COUNTDOWN -> tickCountdown(dt)
            Phase.PLAYING -> tickPlaying(dt)
            Phase.PAUSED, Phase.FINISHED -> emptyList()
        }
    }

    private fun tickCountdown(dt: Float): List<GameEvent> {
        val events = mutableListOf<GameEvent>()
        countdownElapsed += dt
        // Beat n fires at (COUNTDOWN_FROM - n) seconds: 3 at 0 s, 2 at 1 s, 1 at 2 s, Go at 3 s.
        val due = COUNTDOWN_FROM - countdownElapsed.toInt()
        while (lastBeat - 1 >= maxOf(due, 1)) {
            lastBeat--
            events += GameEvent.CountdownBeat(lastBeat)
        }
        if (countdownElapsed >= COUNTDOWN_FROM) {
            phase = Phase.PLAYING
            events += GameEvent.Go
        }
        return events
    }

    private fun tickPlaying(dt: Float): List<GameEvent> {
        val events = mutableListOf<GameEvent>()
        val wasRush = score.sugarRushActive
        elapsed += dt
        score.tick(dt)
        if (wasRush && !score.sugarRushActive) events += GameEvent.SugarRushEnded

        val left = secondsLeft
        if (!hurryAnnounced && left <= HURRY_SECONDS) {
            hurryAnnounced = true
            events += GameEvent.TenSecondsLeft
        }
        if (left <= HURRY_SECONDS) {
            val whole = ceil(left).toInt()
            if (whole in 1 until lastTickSecond) {
                lastTickSecond = whole
                events += GameEvent.TimerTick(whole)
            }
        }

        // Stop throwing just before the end: a treat still in the air at time-up is unfair.
        val throwing = left > party.flightSeconds * 0.5f
        if (throwing && !windUpSent && elapsed >= nextVolleyAt - WIND_UP_SECONDS) {
            windUpSent = true
            events += GameEvent.WindUp
        }
        if (throwing && elapsed >= nextVolleyAt) {
            val help = CatchUp.chance(party.number, elapsed / party.durationSeconds, score.sweetness, party.goal)
            events += GameEvent.VolleyThrown(planner.next(elapsed, help))
            nextVolleyAt += planner.intervalAt(elapsed)
            windUpSent = false
        }

        if (elapsed >= party.durationSeconds) {
            phase = Phase.FINISHED
            val r = buildResult()
            result = r
            events += GameEvent.Finished(r)
        }
        return events
    }

    /** A treat touched a hand. Ignored outside play (e.g. a late catch after time-up). */
    fun onCatch(kind: TreatKind): List<GameEvent> {
        if (phase != Phase.PLAYING) return emptyList()
        val events = mutableListOf<GameEvent>(GameEvent.Caught(score.onCatch(kind)))
        if (!goalAnnounced && score.sweetness >= party.goal) {
            goalAnnounced = true
            events += GameEvent.GoalReached
        }
        return events
    }

    /** A treat got past the player and hit the floor. */
    fun onDropped(kind: TreatKind) {
        if (phase == Phase.PLAYING) score.onDropped(kind)
    }

    fun pause() {
        if (phase == Phase.COUNTDOWN || phase == Phase.PLAYING) {
            phaseBeforePause = phase
            phase = Phase.PAUSED
        }
    }

    fun resume() {
        if (phase == Phase.PAUSED) phase = phaseBeforePause
    }

    fun snapshot(): SessionSnapshot =
        SessionSnapshot(
            phase = phase,
            partyNumber = party.number,
            sweetness = score.sweetness,
            goal = party.goal,
            secondsLeft = ceil(secondsLeft).toInt(),
            goalReached = score.sweetness >= party.goal,
            sugarRush = score.sugarRushActive,
            countdown =
                when {
                    phase != Phase.COUNTDOWN -> null
                    else -> (COUNTDOWN_FROM - countdownElapsed.toInt()).coerceAtLeast(0)
                },
        )

    fun result(): PartyResult? = result

    private fun buildResult() =
        PartyResult(
            partyNumber = party.number,
            sweetness = score.sweetness,
            goal = party.goal,
            stars = StarRating.starsFor(score.sweetness, party.goal),
            bestStreak = score.bestStreak,
            coins = score.coins,
            treatsCaught = score.treatsCaught,
        )

    companion object {
        const val COUNTDOWN_FROM = 3
        const val FIRST_VOLLEY_DELAY = 1.0f
        const val WIND_UP_SECONDS = 0.7f
        const val HURRY_SECONDS = 10f
    }
}
