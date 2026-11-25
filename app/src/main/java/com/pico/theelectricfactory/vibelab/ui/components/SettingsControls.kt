package com.pico.theelectricfactory.vibelab.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.theelectricfactory.vibelab.ui.theme.PinataColors
import com.pico.theelectricfactory.vibelab.ui.theme.PinataType

private val Pill = RoundedCornerShape(50)

/** A white gear (Settings), drawn: there is no image for it. */
@Composable
fun GearGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f
        val tooth = Size(r * 0.42f, r * 0.5f)
        for (i in 0 until 8) {
            rotate(i * 45f, c) {
                drawRoundRect(
                    PinataColors.White,
                    topLeft = Offset(c.x - tooth.width / 2f, c.y - r),
                    size = tooth,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(tooth.width * 0.3f),
                )
            }
        }
        drawCircle(PinataColors.White, r * 0.72f, c)
        drawCircle(PinataColors.Berry900, r * 0.3f, c)
    }
}

/** A white power symbol (Exit), drawn: there is no image for it. */
@Composable
fun PowerGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = size.minDimension * 0.14f
        val r = size.minDimension / 2f - stroke
        val c = Offset(size.width / 2f, size.height / 2f + stroke * 0.3f)
        drawArc(
            PinataColors.White,
            startAngle = -60f,
            sweepAngle = 300f,
            useCenter = false,
            topLeft = Offset(c.x - r, c.y - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        drawLine(PinataColors.White, Offset(c.x, c.y - r - stroke * 0.6f), Offset(c.x, c.y - r * 0.15f), stroke, StrokeCap.Round)
    }
}

/** The round Settings button. */
@Composable
fun SettingsButton(contentDescription: String, onClick: () -> Unit, size: Int = 96, hitSize: Int = MENU_TARGET) =
    RoundButton(contentDescription, onClick, size = size, hitSize = hitSize) { GearGlyph(Modifier.size((size * 0.55f).dp)) }

/** The round Exit button. */
@Composable
fun ExitButton(contentDescription: String, onClick: () -> Unit, size: Int = 96, hitSize: Int = MENU_TARGET) =
    RoundButton(contentDescription, onClick, size = size, hitSize = hitSize) { PowerGlyph(Modifier.size((size * 0.5f).dp)) }

/**
 * The panel spot's content with the Settings and Exit buttons beside it, at its upper right. The
 * same width is left empty on the left, so the panel itself stays centred on the spot (the 3D
 * title logo is placed from that centre).
 */
@Composable
fun WithPanelTools(
    showTools: Boolean,
    settingsLabel: String,
    exitLabel: String,
    onSettings: () -> Unit,
    onExit: () -> Unit,
    toolsTop: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    if (!showTools) return content()
    // Aligned to the top: at the panel's lower edge the Exit button did not take eye-gaze hover.
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(TOOLS_GAP)) {
        Spacer(Modifier.width(TOOLS_WIDTH))
        content()
        // The two targets touch edge to edge at most; their discs stay well apart.
        Column(Modifier.width(TOOLS_WIDTH).padding(top = toolsTop), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SettingsButton(settingsLabel, onSettings)
            ExitButton(exitLabel, onExit)
        }
    }
}

private val TOOLS_WIDTH = MENU_TARGET.dp
private val TOOLS_GAP = 24.dp

/**
 * An on/off switch in the panel's style: a pill track (gold when on, dark berry when off) with a
 * white knob on the matching side. The hit area is the still track; only the knob moves. Modifier
 * order is the SpatialUI one: clip → background → hover → clickable → haptics.
 */
@Composable
fun PinataToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit, label: String, stateLabel: String) {
    val interactionSource = remember { MutableInteractionSource() }
    val toggle = withClick { onCheckedChange(!checked) }
    // No slide animation: in the Stage, a panel's animation frames can lag well behind its redraws
    // (a track already gold with the knob still on the left), so the knob moves in the same redraw
    // as the colour.
    val knobX = if (checked) TOGGLE_W - KNOB - KNOB_INSET * 2 else 0.dp
    val hover = rememberHoverGroup()
    // A still tap target ([TOGGLE_HIT_H] tall) around the drawn track, which keeps its size.
    Box(
        Modifier
            .size(TOGGLE_W + TOGGLE_HIT_PAD * 2, TOGGLE_HIT_H)
            .clip(Pill)
            .hoverTarget(hover)
            .semantics {
                contentDescription = label
                stateDescription = stateLabel
            }
            .clickable(interactionSource = interactionSource, indication = LocalIndication.current, role = Role.Switch, onClick = toggle)
            .controllerHapticFeedback(interactionSource = interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(TOGGLE_W, TOGGLE_H)
                .clip(Pill)
                .hoverFace(hover)
                .let { if (checked) it.background(PinataColors.goalReached) else it.background(PinataColors.Berry900) }
                .background(PinataColors.softGloss)
                .border(3.dp, PinataColors.WhiteRim, Pill)
                .padding(KNOB_INSET),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.offset(x = knobX).size(KNOB).clip(CircleShape).background(PinataColors.White))
        }
    }
}

private val TOGGLE_W = 156.dp
private val TOGGLE_H = 84.dp
private val KNOB_INSET = 10.dp
private val KNOB = TOGGLE_H - KNOB_INSET * 2

/** The toggle's tap target: [MENU_TARGET] tall (Settings is a menu screen), a little wider than the track. */
private val TOGGLE_HIT_H = MENU_TARGET.dp
private val TOGGLE_HIT_PAD = 14.dp

/** One row of the Settings panel: its name on the left, the control on the right. */
@Composable
fun SettingRow(label: String, control: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(36.dp))
            .background(PinataColors.BerryShade)
            .padding(start = 36.dp, end = 6.dp)
            .defaultMinSize(minWidth = 760.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = PinataType.value, color = PinataColors.White)
        Spacer(Modifier.weight(1f).defaultMinSize(minWidth = 32.dp))
        control()
    }
}

/**
 * One option of a segmented picker: yellow and dark-inked when selected, a veiled outline otherwise.
 * The face never moves, so presses near its edge are not dropped.
 */
@Composable
fun SegmentOption(text: String, style: TextStyle, selected: Boolean, onClick: () -> Unit, minWidth: Dp = 200.dp) {
    val interactionSource = remember { MutableInteractionSource() }
    val hover = rememberHoverGroup()
    // A still tap target [MENU_TARGET] tall around the drawn 84 dp pill (Settings is a menu screen).
    Box(
        Modifier
            .height(MENU_TARGET.dp)
            .clip(Pill)
            .hoverTarget(hover)
            .semantics { this.selected = selected }
            .clickable(interactionSource = interactionSource, indication = LocalIndication.current, role = Role.RadioButton, onClick = withClick(onClick))
            .controllerHapticFeedback(interactionSource = interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .defaultMinSize(minWidth = minWidth)
                .height(84.dp)
                .clip(Pill)
                .hoverFace(hover)
                .let {
                    if (selected) it.background(PinataColors.primaryButton).background(PinataColors.gloss)
                    else it.background(PinataColors.WhiteVeil).border(3.dp, PinataColors.WhiteRim, Pill)
                }
                .padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = text, style = style.copy(fontSize = style.fontSize * 0.82f), color = if (selected) PinataColors.Ink else PinataColors.White)
        }
    }
}
