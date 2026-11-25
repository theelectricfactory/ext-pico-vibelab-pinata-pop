package com.pico.theelectricfactory.vibelab.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.theelectricfactory.vibelab.ui.theme.PinataColors

/** Panel radius and rainbow rim width. */
private val PANEL_RADIUS = 56.dp
private val PANEL_RIM = 5.dp
val PanelShape = RoundedCornerShape(PANEL_RADIUS)

/** Air between the fringe and the rim (rim included), along the edge and around the corners. */
private val FRINGE_INSET = PANEL_RIM + 5.dp

/** Extra air between the fringe's ends and where the corner curve begins. */
private val FRINGE_END_GAP = 6.dp

/**
 * The one panel look: a berry gradient card with crepe-paper fringe flush inside
 * its top and bottom edge, a thin rainbow rim, and a dark extrusion lip underneath so it reads as a
 * thick paper object over any room. Flat fills and gradients only — no glass, cheap on standalone.
 *
 * Every panel in the app — title, party card, pause, results — is one of these.
 */
@Composable
fun PinataPanel(
    width: Dp,
    modifier: Modifier = Modifier,
    contentPadding: Dp = 56.dp,
    spacing: Dp = 28.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.width(width)) {
        // Extrusion lip, peeking out below the card. Inset from the sides: a full-width copy shifted
        // down showed its own corner curve beside the card's as a dark sliver at both bottom corners.
        Box(
            Modifier
                .matchParentSize()
                .padding(horizontal = 14.dp)
                .offset(y = 12.dp)
                .clip(PanelShape)
                .background(PinataColors.Berry900),
        )
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    // Opaque berry, never glass.
                    .clip(PanelShape)
                    .background(PinataColors.panel)
                    .background(PinataColors.panelSheen)
                    .border(PANEL_RIM, PinataColors.rainbowBrush, PanelShape),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Fringe(Modifier.fillMaxWidth())
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = contentPadding, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing),
                content = content,
            )
            Fringe(Modifier.fillMaxWidth(), flipped = true)
        }
    }
}

/**
 * Fringe: two staggered rows of rounded paper tongues in the crepe rainbow.
 * [flipped] hangs them upwards for the bottom edge.
 *
 * The tongues run only along the straight stretch of the edge, between the two rounded corners,
 * centred, so both ends stop at the same distance from the curve (rows that ran into the corner
 * looked jammed against it however they were trimmed). They also stand [FRINGE_INSET] off the
 * edge, clear of the rim.
 */
@Composable
fun Fringe(modifier: Modifier = Modifier, flipped: Boolean = false) {
    Canvas(modifier.height(44.dp + FRINGE_INSET)) {
        val tongue = 26.dp.toPx()
        val gap = 2.dp.toPx()
        val rowHeight = 22.dp.toPx()
        val inset = FRINGE_INSET.toPx()
        // The straight stretch: the corner radius in from each side, plus a little air.
        val from = PANEL_RADIUS.toPx() + FRINGE_END_GAP.toPx()
        val span = (size.width - 2f * from).coerceAtLeast(0f)
        val count = (span / tongue).toInt()
        if (count == 0) return@Canvas
        val start = (size.width - count * tongue) / 2f

        for (row in 0..1) {
            val step = row * (rowHeight - 6.dp.toPx())
            val y = if (!flipped) inset + step else size.height - inset - rowHeight - step
            // The back row sits half a tongue over, one tongue fewer, so it stays inside too.
            val n = if (row == 0) count else count - 1
            val x0 = if (row == 0) start else start + tongue / 2f
            for (k in 0 until n) {
                val x = x0 + k * tongue
                drawRoundRect(
                    color = PinataColors.rainbow[(k + row * 3) % PinataColors.rainbow.size].copy(alpha = if (row == 0) 1f else 0.85f),
                    topLeft = Offset(x + gap / 2f, y),
                    size = Size(tongue - gap, rowHeight),
                    cornerRadius = CornerRadius(tongue / 2f, tongue / 2f),
                )
            }
        }
    }
}
