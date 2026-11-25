package com.pico.theelectricfactory.vibelab.ui.components

import com.pico.theelectricfactory.vibelab.domain.rules.ScoreBoard
import com.pico.theelectricfactory.vibelab.ui.i18n.tr
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.domain.rules.Sign
import com.pico.theelectricfactory.vibelab.domain.rules.SignStyle
import com.pico.theelectricfactory.vibelab.ui.theme.PinataColors
import com.pico.theelectricfactory.vibelab.ui.theme.PinataType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Display text that stays readable over bright and dark rooms: a dark
 * rim touching the letters, a darker extrusion underneath, and the coloured fill on top.
 */
@Composable
fun StickerText(
    text: String,
    style: TextStyle,
    fill: Brush,
    rim: Color,
    modifier: Modifier = Modifier,
    extrusion: Color = rim,
    rimWidth: Float = 14f,
    depth: Dp = 7.dp,
) {
    val stroke = Stroke(width = rimWidth, join = StrokeJoin.Round)
    Box(modifier) {
        // The sticker layers use the signs' own colours, not theme roles.
        Text(text = text, style = style.copy(drawStyle = stroke), color = extrusion, modifier = Modifier.offset(y = depth))
        Text(text = text, style = style.copy(drawStyle = stroke), color = rim)
        Text(text = text, style = style.copy(brush = fill), color = Color.Unspecified)
    }
}

private data class SignLook(val icon: Int, val fill: Brush, val rim: Color)

private fun look(style: SignStyle): SignLook =
    when (style) {
        SignStyle.SWEET -> SignLook(R.drawable.ic_candy, SolidColor(PinataColors.Pink), PinataColors.Ink)
        SignStyle.STREAK -> SignLook(R.drawable.ic_flame, Brush.verticalGradient(listOf(PinataColors.Orange, PinataColors.AlertRed)), PinataColors.Berry900)
        SignStyle.COIN -> SignLook(R.drawable.ic_coin, SolidColor(PinataColors.Gold), PinataColors.Berry900)
        SignStyle.GOLDEN -> SignLook(R.drawable.ic_golden_candy, PinataColors.goalReached, PinataColors.Berry900)
        SignStyle.SUGAR_RUSH -> SignLook(R.drawable.ic_rainbow_star, PinataColors.rainbowBrush, PinataColors.Ink)
        SignStyle.SPROUT -> SignLook(R.drawable.ic_sprout, SolidColor(PinataColors.SproutGreen), PinataColors.SproutRim)
        SignStyle.SPIDER -> SignLook(R.drawable.ic_spider, SolidColor(PinataColors.SpiderViolet), PinataColors.Ink)
        SignStyle.WHOOPEE -> SignLook(R.drawable.ic_whoopee, SolidColor(PinataColors.WhoopeeRed), PinataColors.Berry900)
        SignStyle.GOAL -> SignLook(R.drawable.ic_popper, PinataColors.rainbowBrush, PinataColors.Ink)
        SignStyle.HURRY -> SignLook(R.drawable.ic_clock, SolidColor(PinataColors.White), PinataColors.AlertRed)
    }

/** A sign: icon + sticker text, popped near the action by the 3D world. */
@Composable
fun SignView(sign: Sign, modifier: Modifier = Modifier) {
    val l = look(sign.style)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(panelPainter(l.icon), null, Modifier.size(84.dp))
        StickerText(signText(sign), PinataType.sign, l.fill, l.rim)
    }
}

/** The sign's words in the player's language. */
@Composable
private fun signText(sign: Sign): String =
    when (sign.style) {
        SignStyle.SWEET, SignStyle.COIN -> tr(R.string.sign_points, sign.amount)
        SignStyle.GOLDEN -> tr(R.string.sign_golden, sign.amount)
        SignStyle.SUGAR_RUSH -> tr(R.string.sign_sugar_rush)
        SignStyle.SPROUT -> tr(R.string.sign_sprout, sign.amount)
        SignStyle.SPIDER -> tr(R.string.sign_spider, sign.amount)
        SignStyle.WHOOPEE -> tr(R.string.sign_whoopee, sign.amount)
        SignStyle.STREAK -> tr(R.string.sign_streak, sign.amount, ScoreBoard.STREAK_BONUS)
        SignStyle.GOAL -> tr(R.string.sign_goal)
        SignStyle.HURRY -> tr(R.string.sign_hurry, sign.amount)
    }

/** A 16-point starburst (the countdown badge). */
private val Starburst =
    GenericShape { size, _ ->
        val cx = size.width / 2f
        val cy = size.height / 2f
        val points = 16
        for (i in 0 until points * 2) {
            val r = (if (i % 2 == 0) 0.5f else 0.4f) * size.minDimension
            val a = -PI / 2 + i * PI / points
            val x = cx + (r * cos(a)).toFloat()
            val y = cy + (r * sin(a)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

/**
 * The countdown: 3 · 2 · 1 · Go! on a coloured starburst. [value] 0 means "Go!".
 * The 3D world adds the pop (scale 1.4 → 1) on each beat.
 */
@Composable
fun CountdownBadge(value: Int, modifier: Modifier = Modifier) {
    val fill =
        when (value) {
            3 -> Brush.verticalGradient(listOf(PinataColors.PinkLight, PinataColors.Pink))
            2 -> Brush.verticalGradient(listOf(PinataColors.OrangeLight, PinataColors.Orange))
            1 -> Brush.verticalGradient(listOf(PinataColors.MintLight, PinataColors.Mint))
            else -> Brush.verticalGradient(listOf(PinataColors.GoldLight, PinataColors.Gold))
        }
    Box(
        modifier.size(420.dp).clip(Starburst).background(fill).border(10.dp, PinataColors.rainbowBrush, Starburst),
        contentAlignment = Alignment.Center,
    ) {
        if (value == 0) {
            StickerText(tr(R.string.countdown_go), PinataType.display.copy(fontSize = 150.sp), PinataColors.rainbowBrush, PinataColors.Ink)
        } else {
            StickerText(value.toString(), PinataType.display.copy(fontSize = 220.sp, lineHeight = 220.sp), SolidColor(PinataColors.White), PinataColors.Ink)
        }
    }
}
