package com.pico.theelectricfactory.vibelab.ui.components

import com.pico.theelectricfactory.vibelab.ui.i18n.tr
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.domain.model.PinataShape
import com.pico.theelectricfactory.vibelab.domain.rules.ShelfSlot
import com.pico.theelectricfactory.vibelab.domain.rules.SlotState
import com.pico.theelectricfactory.vibelab.ui.theme.PinataColors
import com.pico.theelectricfactory.vibelab.ui.theme.PinataType

/** The piñata icons, in party order. */
fun pinataIcon(shape: PinataShape): Int =
    when (shape) {
        PinataShape.STAR -> R.drawable.pinata_star
        PinataShape.DONKEY -> R.drawable.pinata_donkey
        PinataShape.DONUT -> R.drawable.pinata_donut
        PinataShape.CUPCAKE -> R.drawable.pinata_cupcake
        PinataShape.HEART -> R.drawable.pinata_heart
        PinataShape.CROWN -> R.drawable.pinata_crown
    }

private val SlotShape = RoundedCornerShape(32.dp)

/**
 * Shelf slot: played parties show their stars, the next one glows and pulses
 * (1.0 → 1.06, 1.2 s loop), locked ones are dimmed with a lock and cannot be picked. [golden] is the
 * finale variant where every slot turns gold.
 */
@Composable
fun ShelfSlotView(slot: ShelfSlot, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, golden: Boolean = false) {
    val pulse by rememberInfiniteTransition(label = "next").animateFloat(
        initialValue = 1f,
        targetValue = if (slot.state == SlotState.NEXT) 1.06f else 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "pulse",
    )
    val interactionSource = remember { MutableInteractionSource() }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            // The hit area is the slot's own square and stays put; only the drawing pulses (a
            // scaling hit area cancels presses near its edge).
            Box(
                Modifier
                    .size(150.dp)
                    .clip(SlotShape)
                    .let {
                        if (slot.selectable) {
                            it.spatialHoverEffect()
                                .clickable(interactionSource = interactionSource, indication = LocalIndication.current, role = Role.Button, onClick = withClick(onClick))
                                .controllerHapticFeedback(interactionSource = interactionSource)
                        } else {
                            it
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
            Box(
                Modifier
                    .scale(pulse)
                    .size(150.dp)
                    .clip(SlotShape)
                    .background(
                        when {
                            golden -> PinataColors.goalReached
                            slot.state == SlotState.NEXT -> PinataColors.primaryButton
                            else -> PinataColors.panel
                        },
                    )
                    .border(
                        width = if (selected) 6.dp else 3.dp,
                        color = if (selected) PinataColors.White else PinataColors.WhiteVeil,
                        shape = SlotShape,
                    )
                    .alpha(if (slot.state == SlotState.LOCKED) 0.45f else 1f),
                contentAlignment = Alignment.Center,
            ) {
                Image(panelPainter(pinataIcon(slot.shape)), tr(R.string.party_number, slot.partyNumber), Modifier.size(112.dp))
            }
            }
            if (slot.state == SlotState.LOCKED) {
                Box(
                    Modifier.align(Alignment.BottomEnd).offset(x = 8.dp, y = 8.dp).size(52.dp).clip(CircleShape).background(PinataColors.Berry900),
                    contentAlignment = Alignment.Center,
                ) { Image(panelPainter(R.drawable.ic_lock), tr(R.string.shelf_locked), Modifier.size(30.dp)) }
            }
        }
        when (slot.state) {
            SlotState.DONE -> StarRow(slot.stars, size = 30.dp)
            SlotState.NEXT ->
                Text(
                    text = tr(R.string.shelf_next),
                    style = PinataType.label,
                    color = PinataColors.Ink,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(PinataColors.Yellow).padding(horizontal = 16.dp, vertical = 2.dp),
                )
            SlotState.LOCKED -> Box(Modifier.size(30.dp))
        }
    }
}

/** The shelf: 2 rows of 3. */
@Composable
fun ShelfGrid(slots: List<ShelfSlot>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, golden: Boolean = false) {
    Column(
        modifier.clip(RoundedCornerShape(40.dp)).background(PinataColors.BerryShade).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        slots.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                row.forEach { slot ->
                    ShelfSlotView(slot, selected = slot.partyNumber == selected, onClick = { onSelect(slot.partyNumber) }, golden = golden)
                }
            }
        }
    }
}
