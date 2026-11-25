package com.pico.theelectricfactory.vibelab.ui.party

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.graphics.graphicsLayer
import com.pico.theelectricfactory.vibelab.game.ShownSign
import com.pico.theelectricfactory.vibelab.game.StageFx
import com.pico.theelectricfactory.vibelab.ui.components.panelPainter
import com.pico.theelectricfactory.vibelab.ui.i18n.tr
import com.pico.theelectricfactory.vibelab.game.TitleSlot
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.domain.model.PartyCatalog
import com.pico.theelectricfactory.vibelab.domain.rules.Shelf
import com.pico.theelectricfactory.vibelab.state.MenuUiState
import com.pico.theelectricfactory.vibelab.state.PartyUiState
import com.pico.theelectricfactory.vibelab.ui.menu.MenuEvent
import com.pico.theelectricfactory.vibelab.ui.menu.MenuPanel
import com.pico.theelectricfactory.vibelab.ui.menu.menuPanelTop
import com.pico.theelectricfactory.vibelab.state.StageScreen
import com.pico.theelectricfactory.vibelab.state.Overlay
import com.pico.theelectricfactory.vibelab.domain.model.AppSettings
import com.pico.theelectricfactory.vibelab.ui.components.WithPanelTools
import com.pico.theelectricfactory.vibelab.ui.menu.ExitConfirmPanel
import com.pico.theelectricfactory.vibelab.ui.menu.SettingsEvent
import com.pico.theelectricfactory.vibelab.ui.menu.SettingsPanel
import com.pico.theelectricfactory.vibelab.ui.components.ButtonKind
import com.pico.theelectricfactory.vibelab.ui.components.CountdownBadge
import com.pico.theelectricfactory.vibelab.ui.components.HudBar
import com.pico.theelectricfactory.vibelab.ui.components.PinataButton
import com.pico.theelectricfactory.vibelab.ui.components.PinataPanel
import com.pico.theelectricfactory.vibelab.ui.components.ShelfGrid
import com.pico.theelectricfactory.vibelab.ui.components.SignView
import com.pico.theelectricfactory.vibelab.ui.components.StarRow
import com.pico.theelectricfactory.vibelab.ui.components.StatTile
import com.pico.theelectricfactory.vibelab.ui.components.StickerText
import com.pico.theelectricfactory.vibelab.ui.components.SweetnessBar
import com.pico.theelectricfactory.vibelab.ui.components.pinataIcon
import com.pico.theelectricfactory.vibelab.ui.theme.PinataColors
import com.pico.theelectricfactory.vibelab.ui.theme.PinataType
import kotlinx.coroutines.delay

/** Actions from the Stage's panels. */
sealed interface PartyEvent {
    data object Pause : PartyEvent

    data object Resume : PartyEvent

    data object Replay : PartyEvent

    data object Next : PartyEvent

    data object PartyCard : PartyEvent

    data object Title : PartyEvent

    data object Settings : PartyEvent

    data object Exit : PartyEvent

    /** "Keep playing" on the exit confirmation. */
    data object CloseOverlay : PartyEvent
}

/** HUD: top of view, three facts and a pause button. */
@Composable
fun HudPanel(state: PartyUiState, onEvent: (PartyEvent) -> Unit) {
    val hud = state.hud ?: return
    val paused = state.screen == StageScreen.PAUSED
    HudBar(hud, paused, onPauseToggle = { onEvent(if (paused) PartyEvent.Resume else PartyEvent.Pause) }, onExit = { onEvent(PartyEvent.Exit) })
}

/** Countdown: no panel, one badge per second, in front of the piñata. */
@Composable
fun CountdownPanel(value: Int?) {
    if (value == null) return
    // The pop runs in a graphics layer: the panel redraws, nothing recomposes or re-lays out.
    val pop = remember(value) { Animatable(StageFx.COUNTDOWN_POP) }
    LaunchedEffect(value) { pop.animateTo(1f, tween(StageFx.COUNTDOWN_POP_MS, easing = LinearEasing)) }
    CountdownBadge(
        value,
        Modifier
            .padding(COUNTDOWN_POP_ROOM)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            },
    )
}

/** Room around the badge for its 1.4× pop (420 dp badge), so the panel never clips it. */
private val COUNTDOWN_POP_ROOM = 84.dp

/** First time only: one hint over the piñata before Party 1. */
@Composable
fun HintPanel() {
    PinataPanel(width = 560.dp, contentPadding = 32.dp, spacing = 8.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            // Both hands, shown open: catching is just reaching out.
            Text(text = "✋", fontSize = 64.sp, color = PinataColors.White)
            Text(text = "✋", fontSize = 64.sp, color = PinataColors.White)
        }
        Text(
            text = tr(R.string.hint_catch),
            style = PinataType.value,
            color = PinataColors.White,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun SignPanel(shown: ShownSign?) {
    // A fixed box, there even with no sign: the panel never resizes. When it wrapped its content
    // every new sign would resize the attachment's window (and shrink it to nothing in between),
    // re-laying out and re-allocating it each time.
    Box(Modifier.size(SIGN_PANEL_WIDTH, SIGN_PANEL_HEIGHT), contentAlignment = Alignment.Center) {
        if (shown == null) return@Box
        // Pop and shrink in a graphics layer, on the same clock as the world that hides the sign.
        val progress = remember(shown.serial) { Animatable(0f) }
        LaunchedEffect(shown.serial) {
            progress.animateTo(1f, tween((StageFx.SIGN_LIFE * 1000).toInt(), easing = LinearEasing))
        }
        SignView(
            shown.sign,
            Modifier
                .wrapContentSize(unbounded = true)
                .graphicsLayer {
                    val s = StageFx.signPop(progress.value * StageFx.SIGN_LIFE)
                    scaleX = s
                    scaleY = s
                },
        )
    }
}

/** Room for the longest sign ("Sweet! Goal reached", 96 sp) at its 1.15× pop. */
private val SIGN_PANEL_WIDTH = 1200.dp
private val SIGN_PANEL_HEIGHT = 200.dp

/**
 * The one panel spot: the menu between parties, pause, and the three result screens — with the
 * Settings and Exit buttons beside them — or, on top of any of those, Settings or the exit
 * confirmation.
 */
@Composable
fun StageMenuPanel(
    state: PartyUiState,
    menu: MenuUiState,
    overlay: Overlay,
    settings: AppSettings,
    onMenuEvent: (MenuEvent) -> Unit,
    onEvent: (PartyEvent) -> Unit,
    onSettingsEvent: (SettingsEvent) -> Unit,
    onExitConfirmed: () -> Unit,
    onTitleSlot: (TitleSlot?) -> Unit = {},
) {
    when (overlay) {
        Overlay.SETTINGS -> return SettingsPanel(settings, onSettingsEvent)
        Overlay.EXIT_CONFIRM -> return ExitConfirmPanel(onExit = onExitConfirmed, onStay = { onEvent(PartyEvent.CloseOverlay) })
        Overlay.NONE -> Unit
    }
    WithPanelTools(
        showTools = state.screen in PANEL_SCREENS,
        settingsLabel = tr(R.string.settings_open),
        exitLabel = tr(R.string.exit_open),
        onSettings = { onEvent(PartyEvent.Settings) },
        onExit = { onEvent(PartyEvent.Exit) },
        toolsTop = if (state.screen == StageScreen.MENU) menuPanelTop(menu) else 0.dp,
    ) {
        when (state.screen) {
            StageScreen.MENU -> MenuPanel(menu, onMenuEvent, onTitleSlot)
            StageScreen.PAUSED -> PausedPanel(onEvent)
            StageScreen.COMPLETE -> CompletePanel(state, onEvent)
            StageScreen.OVER -> OverPanel(state, onEvent)
            StageScreen.FINALE -> FinalePanel(state, onEvent)
            else -> Unit
        }
    }
}

private val PANEL_SCREENS = setOf(StageScreen.MENU, StageScreen.PAUSED, StageScreen.COMPLETE, StageScreen.OVER, StageScreen.FINALE)

/** Pause: the game freezes; resume, restart or quit. */
@Composable
private fun PausedPanel(onEvent: (PartyEvent) -> Unit) {
    PinataPanel(width = 720.dp, spacing = 24.dp) {
        Image(panelPainter(R.drawable.ic_pause), null, Modifier.size(72.dp))
        Text(text = tr(R.string.pause_title), style = PinataType.header, color = PinataColors.White)
        PinataButton(tr(R.string.pause_resume), { onEvent(PartyEvent.Resume) }, minWidth = 560)
        PinataButton(tr(R.string.pause_restart), { onEvent(PartyEvent.Replay) }, kind = ButtonKind.SECONDARY, minWidth = 560)
        PinataButton(tr(R.string.pause_quit), { onEvent(PartyEvent.PartyCard) }, kind = ButtonKind.SECONDARY, minWidth = 560)
    }
}

/**
 * Party complete: stars pop in one by one (0.3 s apart, the 3D world plays the chime),
 * the gold bar against the goal, and three stats.
 */
@Composable
private fun CompletePanel(state: PartyUiState, onEvent: (PartyEvent) -> Unit) {
    val result = state.result ?: return
    var shown by remember(state.round) { mutableIntStateOf(0) }
    LaunchedEffect(state.round) {
        delay(500)
        while (shown < 3) {
            shown++
            delay(300)
        }
    }
    PinataPanel(width = 900.dp, spacing = 26.dp) {
        StickerText(tr(R.string.complete_title, result.partyNumber), PinataType.header.copy(fontFamily = PinataType.Display, fontSize = 84.sp), SolidColor(PinataColors.White), PinataColors.Ink, rimWidth = 10f, depth = 5.dp)
        StarRow(result.stars, size = 96.dp, large = true, shown = shown)
        if (state.newBest && result.stars > 0) Text(text = tr(R.string.complete_new_best), style = PinataType.body, color = PinataColors.Yellow)
        SweetnessBar(result.sweetness, result.goal, width = 440.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            StatTile(R.drawable.ic_flame, "${result.bestStreak}", tr(R.string.stat_best_streak), Modifier.weight(1f))
            StatTile(R.drawable.ic_coin, "${result.coins}", tr(R.string.stat_gold_coins), Modifier.weight(1f))
            StatTile(R.drawable.ic_candy, "${result.treatsCaught}", tr(R.string.stat_treats_caught), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            if (state.hasNext) {
                PinataButton(tr(R.string.result_next_party), { onEvent(PartyEvent.Next) })
                PinataButton(tr(R.string.result_replay), { onEvent(PartyEvent.Replay) }, kind = ButtonKind.SECONDARY)
            } else {
                PinataButton(tr(R.string.result_replay), { onEvent(PartyEvent.Replay) })
                PinataButton(tr(R.string.result_party_card), { onEvent(PartyEvent.PartyCard) }, kind = ButtonKind.SECONDARY)
            }
        }
    }
}

/**
 * Party's over: warm, never punishing — no red, no buzzer. The bar stays where the
 * player ended, and the gap to the goal is spelled out.
 */
@Composable
private fun OverPanel(state: PartyUiState, onEvent: (PartyEvent) -> Unit) {
    val result = state.result ?: return
    PinataPanel(width = 860.dp, spacing = 26.dp) {
        Image(panelPainter(pinataIcon(state.party.shape)), null, Modifier.size(150.dp))
        StickerText(tr(R.string.over_title), PinataType.header.copy(fontFamily = PinataType.Display, fontSize = 84.sp), SolidColor(PinataColors.White), PinataColors.Ink, rimWidth = 10f, depth = 5.dp)
        SweetnessBar(result.sweetness, result.goal, width = 440.dp)
        Text(
            text =
                buildAnnotatedString {
                    append(tr(R.string.over_short_before))
                    withStyle(SpanStyle(color = PinataColors.Yellow)) { append(tr(R.string.over_short_amount, result.shortBy)) }
                    append(tr(R.string.over_short_after))
                },
            style = PinataType.body,
            color = PinataColors.White,
            textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            PinataButton(tr(R.string.over_try_again), { onEvent(PartyEvent.Replay) })
            PinataButton(tr(R.string.result_party_card), { onEvent(PartyEvent.PartyCard) }, kind = ButtonKind.SECONDARY)
        }
    }
}

/** All parties complete: shown once, after the last party is won. */
@Composable
private fun FinalePanel(state: PartyUiState, onEvent: (PartyEvent) -> Unit) {
    PinataPanel(width = 900.dp, spacing = 24.dp) {
        Image(panelPainter(R.drawable.ic_popper), null, Modifier.size(110.dp))
        StickerText(tr(R.string.finale_title), PinataType.header.copy(fontFamily = PinataType.Display, fontSize = 72.sp), PinataColors.rainbowBrush, PinataColors.Ink, rimWidth = 10f, depth = 5.dp)
        Text(text = tr(R.string.finale_all_complete, PartyCatalog.count), style = PinataType.body, color = PinataColors.Lilac)
        Box(contentAlignment = Alignment.Center) {
            ShelfGrid(
                Shelf.slots(state.bestStars, PartyCatalog.parties.map { it.shape }),
                selected = -1,
                onSelect = {},
                golden = true,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            PinataButton(tr(R.string.finale_replay), { onEvent(PartyEvent.PartyCard) })
            PinataButton(tr(R.string.finale_title_screen), { onEvent(PartyEvent.Title) }, kind = ButtonKind.SECONDARY)
        }
    }
}
