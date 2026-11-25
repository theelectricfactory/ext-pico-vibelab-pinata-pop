package com.pico.theelectricfactory.vibelab.ui.menu

import com.pico.theelectricfactory.vibelab.ui.components.panelPainter
import com.pico.theelectricfactory.vibelab.ui.i18n.tr
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.game.ModelCatalog
import com.pico.theelectricfactory.vibelab.game.TitleSlot
import com.pico.theelectricfactory.vibelab.state.MenuScreen
import com.pico.theelectricfactory.vibelab.state.MenuUiState
import com.pico.theelectricfactory.vibelab.ui.components.InfoChip
import com.pico.theelectricfactory.vibelab.ui.components.PinataButton
import com.pico.theelectricfactory.vibelab.ui.components.PinataPanel
import com.pico.theelectricfactory.vibelab.ui.components.ShelfGrid
import com.pico.theelectricfactory.vibelab.ui.components.StickerText
import com.pico.theelectricfactory.vibelab.ui.components.VerticalGap
import com.pico.theelectricfactory.vibelab.ui.components.pinataIcon
import com.pico.theelectricfactory.vibelab.ui.theme.PinataColors
import com.pico.theelectricfactory.vibelab.ui.theme.PinataType

/** What the menu panel can ask for. */
sealed interface MenuEvent {
    data object LetsParty : MenuEvent

    data class Select(val party: Int) : MenuEvent

    data object Start : MenuEvent

}

/** The menu at the panel spot between parties, built on [PinataPanel]. */
@Composable
fun MenuPanel(state: MenuUiState, onEvent: (MenuEvent) -> Unit, onTitleSlot: (TitleSlot?) -> Unit = {}) {
    when (state.screen) {
        MenuScreen.TITLE -> TitleScreen(onLetsParty = { onEvent(MenuEvent.LetsParty) }, onTitleSlot = onTitleSlot)
        MenuScreen.CARD -> PartyCard(state, onEvent)
    }
}

/**
 * Title: logo, tagline, what to catch and what to dodge, one button.
 *
 * The logo is the 3D model ([com.pico.theelectricfactory.vibelab.game.TitleLogo]): this screen only
 * leaves room for it and reports where that room is ([onTitleSlot], in dp from the panel's centre),
 * so the model sits exactly there.
 */
@Composable
fun TitleScreen(onLetsParty: () -> Unit, onTitleSlot: (TitleSlot?) -> Unit = {}) {
    val density = LocalDensity.current.density
    DisposableEffect(Unit) { onDispose { onTitleSlot(null) } }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(TITLE_SPACING)) {
        Box(
            Modifier
                .size(TITLE_SLOT_WIDTH, TITLE_SLOT_HEIGHT)
                .onGloballyPositioned { coords ->
                    val root = coords.findRootCoordinates().size
                    val at = coords.positionInRoot()
                    onTitleSlot(
                        TitleSlot(
                            centerX = (at.x + coords.size.width / 2f - root.width / 2f) / density,
                            centerY = (at.y + coords.size.height / 2f - root.height / 2f) / density,
                            width = coords.size.width / density,
                        ),
                    )
                },
        )
        // Air between the logo's base and the panel.
        VerticalGap(TITLE_GAP)
        PinataPanel(width = 760.dp) {
            Text(
                text = tr(R.string.title_tagline),
                style = PinataType.body,
                color = PinataColors.White,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                IconGroup(listOf(R.drawable.ic_candy, R.drawable.ic_coin, R.drawable.ic_golden_candy, R.drawable.ic_rainbow_star))
                IconGroup(listOf(R.drawable.ic_sprout, R.drawable.ic_spider, R.drawable.ic_whoopee))
            }
            PinataButton(tr(R.string.title_lets_party), onLetsParty)
        }
    }
}

@Composable
private fun IconGroup(icons: List<Int>) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(PinataColors.BerryShade).padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        icons.forEach { Image(panelPainter(it), null, Modifier.size(56.dp)) }
    }
}

/**
 * Party card: the selected party, its goal and time, Start, and the shelf of the six
 * piñatas underneath. Any unlocked slot can be picked to replay; the card updates in place.
 */
@Composable
fun PartyCard(state: MenuUiState, onEvent: (MenuEvent) -> Unit) {
    val party = state.selectedParty
    PinataPanel(width = 960.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            Box(
                Modifier.size(280.dp).clip(CircleShape).border(6.dp, PinataColors.rainbowBrush, CircleShape).background(PinataColors.BerryShade),
                contentAlignment = Alignment.Center,
            ) {
                Image(panelPainter(pinataIcon(party.shape)), tr(R.string.party_pinata_desc, party.number), Modifier.size(210.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                StickerText(tr(R.string.party_number, party.number), PinataType.header.copy(fontFamily = PinataType.Display, fontSize = 96.sp), androidx.compose.ui.graphics.SolidColor(PinataColors.White), PinataColors.Ink, rimWidth = 10f, depth = 5.dp)
                InfoChip(R.drawable.ic_candy, tr(R.string.card_goal, party.goal))
                InfoChip(R.drawable.ic_clock, tr(R.string.card_seconds, party.durationSeconds))
                PinataButton(tr(R.string.card_start), { onEvent(MenuEvent.Start) })
            }
        }
        ShelfGrid(state.shelf, selected = party.number, onSelect = { onEvent(MenuEvent.Select(it)) })
        // Breathing room between the shelf and the bottom fringe.
        VerticalGap(16.dp)
    }
}

/**
 * The 3D logo's width on the title screen: about as wide as the panel, without its base
 * overlapping it.
 */
private val TITLE_SLOT_WIDTH = 600.dp
private val TITLE_SLOT_HEIGHT = TITLE_SLOT_WIDTH * (ModelCatalog.TITLE.height / ModelCatalog.TITLE.width)
private val TITLE_SPACING = 8.dp

/** Space between the logo's base and the panel's top fringe. */
private val TITLE_GAP = 36.dp

/**
 * How far below the top of the menu's content its panel starts: on the title screen, past the
 * logo's slot (the Settings and Exit buttons line up with the panel, not with the logo).
 */
fun menuPanelTop(state: MenuUiState): Dp =
    if (state.screen == MenuScreen.TITLE) TITLE_SLOT_HEIGHT + TITLE_SPACING * 2 + TITLE_GAP else 0.dp
