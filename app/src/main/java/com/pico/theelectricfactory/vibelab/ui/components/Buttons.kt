package com.pico.theelectricfactory.vibelab.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.SpatialHoverEffectGroup
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.hover.spatialHoverEffectGroup
import com.pico.theelectricfactory.vibelab.ui.theme.PinataColors
import com.pico.theelectricfactory.vibelab.ui.theme.PinataType

/**
 * The tap sound, played by every panel control after its action. Provided per panel by the Stage
 * (the sound board lives there, and it honours the Sounds toggle); silent by default. Playing it
 * after the action means switching Sounds on is heard straight away, and switching it off is not.
 */
val LocalUiClick = staticCompositionLocalOf<() -> Unit> { {} }

/** Wraps [action] so the tap sound follows it. */
@Composable
fun withClick(action: () -> Unit): () -> Unit {
    val click = LocalUiClick.current
    return {
        action()
        click()
    }
}

/** Yellow→pink pill for the main action, outlined pill for the rest. */
enum class ButtonKind { PRIMARY, SECONDARY }

private val PillShape = RoundedCornerShape(56.dp)
private val FACE_HEIGHT = 112.dp
private val LIP = 10.dp

/**
 * The game's only button. 112 tall, ≥ 320 wide (poke- and ray-friendly).
 *
 * Hover is the system's `spatialHoverEffect` (ring + glow, composited by PICO OS for any
 * interactor); pressing sinks the face onto its lip; controllers get a haptic tick.
 *
 * The hit area is the whole pill, face and lip, and it never moves: only the face's drawing sinks
 * on press. (When the clickable rode on the sinking face, a press near its top edge left the
 * pointer outside it and the click was cancelled.) Modifier order on that stable pill is the
 * SpatialUI one: clip → hover → clickable → haptics.
 */
@Composable
fun PinataButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PRIMARY,
    minWidth: Int = 320,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier
            .defaultMinSize(minWidth = minWidth.dp)
            .height(FACE_HEIGHT + LIP)
            .clip(PillShape)
            .spatialHoverEffect()
            .clickable(interactionSource = interactionSource, indication = LocalIndication.current, role = Role.Button, onClick = withClick(onClick))
            .controllerHapticFeedback(interactionSource = interactionSource),
    ) {
        // The lip: a darker pill peeking out below the face.
        Box(
            Modifier
                .matchParentSize()
                .padding(top = LIP)
                .clip(PillShape)
                .background(if (kind == ButtonKind.PRIMARY) PinataColors.Orange else PinataColors.Berry900),
        )
        val face =
            Modifier
                .offset(y = if (pressed) LIP - 2.dp else 0.dp)
                .defaultMinSize(minWidth = minWidth.dp)
                .height(FACE_HEIGHT)
                .clip(PillShape)
                .let {
                    if (kind == ButtonKind.PRIMARY) it.background(PinataColors.primaryButton).background(PinataColors.gloss)
                    else it.background(PinataColors.WhiteVeil).background(PinataColors.softGloss).border(4.dp, PinataColors.WhiteRim, PillShape)
                }
                .padding(horizontal = 48.dp)
        Box(face, contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = PinataType.button,
                color = if (kind == ButtonKind.PRIMARY) PinataColors.Ink else PinataColors.White,
            )
        }
    }
}

/** A round icon button (pause on the HUD). */
@Composable
fun RoundIconButton(icon: Int, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Int = 72, hitSize: Int = size) {
    RoundButton(contentDescription, onClick, modifier, size, hitSize) {
        Image(panelPainter(icon), contentDescription, Modifier.size((size * 0.55f).dp))
    }
}

/**
 * The round button with any glyph inside: a [size] dp disc, centred in a still, round tap target of
 * [hitSize] dp. The target can be bigger than the drawing so small buttons stay easy to hit with a
 * hand ray at the panels' distance (PICO asks for at least 56 dmm; see [MIN_TARGET_DMM]).
 */
@Composable
fun RoundButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 72,
    hitSize: Int = size,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hover = rememberHoverGroup()
    Box(
        modifier
            .size(maxOf(size, hitSize).dp)
            .clip(CircleShape)
            .hoverTarget(hover)
            .semantics { this.contentDescription = contentDescription }
            .clickable(interactionSource = interactionSource, indication = LocalIndication.current, role = Role.Button, onClick = withClick(onClick))
            .controllerHapticFeedback(interactionSource = interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size.dp)
                .clip(CircleShape)
                .hoverFace(hover)
                .background(PinataColors.Berry900)
                .background(PinataColors.softGloss)
                .border(3.dp, PinataColors.WhiteRim, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/**
 * Tap targets, in dp, that reach at least [MIN_TARGET_DMM] once the panel is shown: the menu screens
 * show 0.56 dmm per dp (UI_SCALE 0.7 × the menu's 0.8), the HUD, pause and results 0.7 dmm per dp.
 */
const val MIN_TARGET_DMM = 64
const val MENU_TARGET = 114
const val HUD_TARGET = 92

/** A white "play" triangle, drawn (there is only a pause icon among the images). */
@Composable
fun PlayGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            // Nudged right of centre, so it looks centred in the circle.
            moveTo(w * 0.24f, h * 0.08f)
            lineTo(w * 0.94f, h * 0.5f)
            lineTo(w * 0.24f, h * 0.92f)
            close()
        }
        drawPath(path, PinataColors.White)
    }
}

/** Chip: icon + label on a dark translucent pill ("Goal: 200 sweetness", "75 seconds"). */
@Composable
fun InfoChip(icon: Int, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(PillShape).background(PinataColors.BerryShade).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(panelPainter(icon), null, Modifier.size(40.dp))
        Text(text = text, style = PinataType.label, color = PinataColors.White)
    }
}


/**
 * A tap target bigger than its drawing lights only the drawing: the target joins [group] as a
 * trigger with an invisible effect (so looking or pointing anywhere on it counts as hover), and the
 * face inside ([hoverFace]) responds with the system highlight. Without this, the highlight filled
 * the whole target and showed as a ring around the button.
 */
@Composable
fun rememberHoverGroup(): SpatialHoverEffectGroup = remember { SpatialHoverEffectGroup.obtain() }

fun Modifier.hoverTarget(group: SpatialHoverEffectGroup): Modifier =
    spatialHoverEffectGroup(group.behavior(SpatialHoverEffectGroup.Behavior.Trigger)).spatialHoverEffect { alpha(1f) }

fun Modifier.hoverFace(group: SpatialHoverEffectGroup): Modifier =
    spatialHoverEffectGroup(group.behavior(SpatialHoverEffectGroup.Behavior.Responder)).spatialHoverEffect()
