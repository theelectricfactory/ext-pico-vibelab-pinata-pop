package com.pico.theelectricfactory.vibelab.ui.components

import com.pico.theelectricfactory.vibelab.ui.i18n.tr
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Text
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.domain.rules.SessionSnapshot
import com.pico.theelectricfactory.vibelab.ui.theme.PinataColors
import com.pico.theelectricfactory.vibelab.ui.theme.PinataType

private val Pill = RoundedCornerShape(50)

/** "0:42" */
fun clock(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/**
 * Stars: filled gold stars for what was earned, empty ones for the rest. In the
 * [large] (Party complete) variant the middle star is bigger.
 */
@Composable
fun StarRow(stars: Int, modifier: Modifier = Modifier, size: Dp = 40.dp, large: Boolean = false, shown: Int = 3) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(size / 6)) {
        for (i in 0 until 3) {
            val filled = i < stars && i < shown
            val s = if (large && i == 1) size * 1.3f else size
            Image(
                panelPainter(if (filled) R.drawable.ic_star_filled else R.drawable.ic_star_empty),
                contentDescription = if (filled) tr(R.string.star_desc) else null,
                modifier = Modifier.size(s),
            )
        }
    }
}

/**
 * Sweetness bar: rainbow fill towards the goal; gold once the goal is reached. The
 * track grows to fit [width]; the bar overfills visually up to the 3-star mark.
 */
@Composable
fun SweetnessBar(sweetness: Int, goal: Int, modifier: Modifier = Modifier, width: Dp = 360.dp, height: Dp = 28.dp, showValue: Boolean = true) {
    val reached = sweetness >= goal
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Image(panelPainter(if (reached) R.drawable.ic_golden_candy else R.drawable.ic_candy), null, Modifier.size(height * 1.7f))
        Box(Modifier.width(width).height(height).clip(Pill).background(PinataColors.Berry900)) {
            val fraction = (sweetness.toFloat() / goal).coerceIn(0f, 1f)
            if (fraction > 0f) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .clip(Pill)
                        .background(if (reached) PinataColors.goalReached else PinataColors.sweetness),
                )
            }
        }
        if (showValue) {
            // Reserve the widest the value can get, so the bar (and the HUD around it) never
            // changes size while the score climbs.
            val digits = maxOf(sweetness.toString().length, goal.toString().length)
            SteadyText("$sweetness / $goal", widest = "8".repeat(digits) + " / " + "8".repeat(goal.toString().length))
        }
    }
}

/** Timer: counts down; the last 10 s turn into a red pill with a white rim. */
@Composable
fun TimerPill(seconds: Int, hurry: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(Pill)
            .background(if (hurry) PinataColors.AlertRed else PinataColors.Berry900)
            .let { if (hurry) it.border(4.dp, PinataColors.White, Pill) else it }
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(panelPainter(R.drawable.ic_clock), null, Modifier.size(36.dp))
        SteadyText(clock(seconds), widest = "8:88")
    }
}

/**
 * A value that changes every second or every catch, laid out at the width of [widest] (which is
 * drawn invisibly underneath). The HUD is a wrap-content panel: if its text changed width, the
 * whole panel would resize and shift under the player's pointer each tick, cancelling a press on
 * the pause button.
 */
@Composable
private fun SteadyText(text: String, widest: String) {
    Box(contentAlignment = Alignment.Center) {
        Text(text = widest, style = PinataType.value, color = PinataColors.White, modifier = Modifier.alpha(0f))
        Text(text = text, style = PinataType.value, color = PinataColors.White)
    }
}

/**
 * HUD: only three facts — party, sweetness, time — on one small pill, plus a pause
 * button (the controller's menu button is reserved by the system) and the exit button, so the app
 * can always be left, mid-party too.
 */
@Composable
fun HudBar(hud: SessionSnapshot, paused: Boolean, onPauseToggle: () -> Unit, onExit: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        Box(Modifier.matchParentSize().padding(top = 10.dp).clip(Pill).background(PinataColors.Berry900))
        Row(
            Modifier
                .clip(Pill)
                .background(PinataColors.panel)
                .border(4.dp, if (hud.sugarRush) PinataColors.rainbowBrush else PinataColors.goalReached, Pill)
                .padding(start = 36.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Text(text = tr(R.string.party_number, hud.partyNumber), style = PinataType.value, color = PinataColors.White)
            Box(Modifier.width(3.dp).height(44.dp).background(PinataColors.WhiteVeil))
            SweetnessBar(hud.sweetness, hud.goal, width = 220.dp, height = 24.dp)
            TimerPill(hud.secondsLeft, hud.hurry)
            // Pauses, and while paused shows play and resumes.
            if (paused) {
                RoundButton(tr(R.string.hud_resume), onPauseToggle, size = 84, hitSize = HUD_TARGET) { PlayGlyph(Modifier.size(40.dp)) }
            } else {
                RoundIconButton(R.drawable.ic_pause, tr(R.string.hud_pause), onPauseToggle, size = 84, hitSize = HUD_TARGET)
            }
            ExitButton(tr(R.string.exit_open), onExit, size = 84, hitSize = HUD_TARGET)
        }
    }
}

/** The small "x of y" summary tiles on Party complete. */
@Composable
fun StatTile(icon: Int, value: String, label: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Column(
        modifier.clip(RoundedCornerShape(28.dp)).background(PinataColors.BerryShade).padding(vertical = 18.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Image(panelPainter(icon), null, Modifier.size(44.dp))
        Text(text = value, style = PinataType.value, color = PinataColors.White)
        Text(text = label, style = PinataType.label, color = PinataColors.Lilac)
    }
}

@Composable
fun VerticalGap(height: Dp) = Spacer(Modifier.height(height))
