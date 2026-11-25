package com.pico.theelectricfactory.vibelab.state

import com.pico.theelectricfactory.vibelab.data.ProgressRepository
import com.pico.theelectricfactory.vibelab.domain.model.Party
import com.pico.theelectricfactory.vibelab.domain.model.PartyCatalog
import com.pico.theelectricfactory.vibelab.domain.model.TreatKind
import com.pico.theelectricfactory.vibelab.domain.rules.GameEvent
import com.pico.theelectricfactory.vibelab.domain.rules.GameSession
import com.pico.theelectricfactory.vibelab.domain.rules.PartyResult
import com.pico.theelectricfactory.vibelab.domain.rules.Phase
import com.pico.theelectricfactory.vibelab.domain.rules.SessionSnapshot
import com.pico.theelectricfactory.vibelab.domain.rules.Shelf
import com.pico.theelectricfactory.vibelab.domain.rules.ShelfSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.random.Random

/** Which menu the panel spot shows between parties. */
enum class MenuScreen {
    /** Logo, tagline, "Let's party". */
    TITLE,

    /** The next party, its goal and time, Start, and the shelf. */
    CARD,
}

data class MenuUiState(
    val screen: MenuScreen = MenuScreen.TITLE,
    val selectedParty: Party = PartyCatalog.party(1),
    val shelf: List<ShelfSlot> = emptyList(),
)

/**
 * What the room shows. [MENU] means no round is running: the panel spot shows [MenuUiState]
 * (title or party card) and the selected piñata hangs waiting.
 */
enum class StageScreen { MENU, COUNTDOWN, PLAYING, PAUSED, COMPLETE, OVER, FINALE }

/**
 * What covers the panel spot on top of [StageScreen]: nothing, the Settings panel (from the gear
 * next to the panel) or the "leave the app?" confirmation (from any exit button).
 */
enum class Overlay { NONE, SETTINGS, EXIT_CONFIRM }

data class PartyUiState(
    /** Changes whenever a new round starts, so the 3D world knows to reset. */
    val round: Int = 0,
    val party: Party = PartyCatalog.party(1),
    val screen: StageScreen = StageScreen.MENU,
    val hud: SessionSnapshot? = null,
    val result: PartyResult? = null,
    /** Beat the previous best stars for this party. */
    val newBest: Boolean = false,
    /** "Next party" is offered: goal reached and not the last party. */
    val hasNext: Boolean = false,
    /** First-ever Party 1: show "Catch the sweets! Dodge the yucky stuff." over the piñata. */
    val showHint: Boolean = false,
    /** Best stars per party, for the finale's golden shelf. */
    val bestStars: List<Int> = emptyList(),
)

/**
 * The app's single source of truth: menu, the running round, results and saved progress.
 *
 * Main-thread only. The 3D world drives it once per frame through [frame], reports catches and
 * drops, and reacts to the returned [GameEvent]s; the panels render [menu] and [party] and call
 * the action methods. Everything happens in one Stage, so there is no container to coordinate.
 */
class GameController(
    private val progress: ProgressRepository,
    private val random: () -> Random = { Random.Default },
) {
    private val _menu = MutableStateFlow(MenuUiState())
    val menu: StateFlow<MenuUiState> = _menu.asStateFlow()

    private val _party = MutableStateFlow(PartyUiState())
    val party: StateFlow<PartyUiState> = _party.asStateFlow()

    private val _overlay = MutableStateFlow(Overlay.NONE)
    val overlay: StateFlow<Overlay> = _overlay.asStateFlow()

    private var session: GameSession? = null
    private var hintShown = false

    init {
        refreshMenu(selected = Shelf.defaultParty(progress.bestStars()))
    }

    // ------------------------------------------------------------------ menu

    fun showCard() {
        refreshMenu(selected = _menu.value.selectedParty.number)
        _menu.update { it.copy(screen = MenuScreen.CARD) }
    }

    fun showTitle() = _menu.update { it.copy(screen = MenuScreen.TITLE) }

    /** Tap on a shelf slot; locked slots are ignored. */
    fun select(partyNumber: Int) {
        val slot = _menu.value.shelf.getOrNull(partyNumber - 1) ?: return
        if (slot.selectable) _menu.update { it.copy(selectedParty = PartyCatalog.party(partyNumber)) }
    }

    /** Start on the Party card: the piñata winds up and the countdown begins. */
    fun startSelected() = beginRound(_menu.value.selectedParty.number)

    // ------------------------------------------------------------------ overlays

    /** The gear next to the panel. Only offered where the panel spot is up. */
    fun openSettings() {
        _overlay.value = Overlay.SETTINGS
    }

    /**
     * Any exit button (next to the panel, or on the HUD mid-party). A running round is paused
     * first, so nothing is thrown while the player decides.
     */
    fun requestExit() {
        pause()
        _overlay.value = Overlay.EXIT_CONFIRM
    }

    /** "Done" on Settings, "Keep playing" on the exit confirmation: back to what was there. */
    fun closeOverlay() {
        _overlay.value = Overlay.NONE
    }

    // ------------------------------------------------------------------ in the Stage

    /** Advance one frame. Returns what happened, for the 3D world to show. */
    fun frame(dt: Float): List<GameEvent> {
        val s = session ?: return emptyList()
        val events = s.tick(dt)
        for (e in events) if (e is GameEvent.Finished) onFinished(e.result)
        publishHud()
        return events
    }

    fun catchTreat(kind: TreatKind): List<GameEvent> {
        val events = session?.onCatch(kind).orEmpty()
        if (events.isNotEmpty()) publishHud()
        return events
    }

    fun dropTreat(kind: TreatKind) {
        session?.onDropped(kind)
    }

    fun pause() {
        val s = session ?: return
        if (s.phase == Phase.COUNTDOWN || s.phase == Phase.PLAYING) {
            s.pause()
            _party.update { it.copy(screen = StageScreen.PAUSED) }
        }
    }

    fun resume() {
        val s = session ?: return
        if (s.phase != Phase.PAUSED) return
        s.resume()
        _party.update { it.copy(screen = if (s.phase == Phase.COUNTDOWN) StageScreen.COUNTDOWN else StageScreen.PLAYING) }
    }

    /** "Restart party" / "Replay" / "Try again". */
    fun replay() = beginRound(_party.value.party.number)

    fun nextParty() {
        val next = _party.value.party.number + 1
        if (next <= PartyCatalog.count) beginRound(next) else backToCard()
    }

    /** "Party card" / "Quit" / "Replay a party": end the round and show the card. */
    fun backToCard() {
        session = null
        _overlay.value = Overlay.NONE
        _party.update { it.copy(screen = StageScreen.MENU, hud = null) }
        showCard()
    }

    fun backToTitle() {
        backToCard()
        showTitle()
    }

    /** The app's Stage is going away: drop any running round, so a relaunch starts on the card. */
    fun onStageClosed() {
        if (session != null) backToCard()
    }

    // ------------------------------------------------------------------ internals

    private fun beginRound(number: Int) {
        val party = PartyCatalog.party(number)
        val s = GameSession(party, random())
        session = s
        _overlay.value = Overlay.NONE
        val stars = progress.bestStars()
        val hint = number == 1 && stars.all { it == 0 } && !hintShown
        if (hint) hintShown = true
        _party.value =
            PartyUiState(
                round = _party.value.round + 1,
                party = party,
                screen = StageScreen.COUNTDOWN,
                hud = s.snapshot(),
                showHint = hint,
                bestStars = stars,
            )
        _menu.update { it.copy(selectedParty = party) }
    }

    private fun publishHud() {
        val s = session ?: return
        val snapshot = s.snapshot()
        _party.update { state ->
            val screen =
                when {
                    state.screen == StageScreen.COUNTDOWN && snapshot.phase == Phase.PLAYING -> StageScreen.PLAYING
                    else -> state.screen
                }
            if (state.hud == snapshot && state.screen == screen) state else state.copy(hud = snapshot, screen = screen)
        }
    }

    private fun onFinished(result: PartyResult) {
        val before = progress.bestStars()
        progress.recordStars(result.partyNumber, result.stars)
        val after = progress.bestStars()
        val finale = Shelf.allWon(after) && !Shelf.allWon(before) && !progress.finaleShown()
        if (finale) progress.markFinaleShown()
        _party.update {
            it.copy(
                screen =
                    when {
                        finale -> StageScreen.FINALE
                        result.goalReached -> StageScreen.COMPLETE
                        else -> StageScreen.OVER
                    },
                result = result,
                newBest = result.stars > before[result.partyNumber - 1],
                hasNext = result.goalReached && result.partyNumber < PartyCatalog.count,
                bestStars = after,
            )
        }
        // Back on the card, offer the next party to win.
        refreshMenu(selected = Shelf.defaultParty(after))
    }

    private fun refreshMenu(selected: Int) {
        val stars = progress.bestStars()
        val shelf = Shelf.slots(stars, PartyCatalog.parties.map { it.shape })
        val pick = selected.takeIf { shelf.getOrNull(it - 1)?.selectable == true } ?: Shelf.defaultParty(stars)
        _menu.update { it.copy(shelf = shelf, selectedParty = PartyCatalog.party(pick)) }
    }
}
