package com.pico.theelectricfactory.vibelab.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.systemColorScheme
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.domain.model.Language
import com.pico.theelectricfactory.vibelab.ui.i18n.LocalLanguage

/**
 * A bright party palette on a dark pink panel, so white text stays
 * readable over a sunny passthrough room. Every app colour lives here.
 */
object PinataColors {
    val Berry900 = Color(0xFF4A0626) // extrusion, ink on light
    val Berry700 = Color(0xFF8C0F4A) // panel bottom
    val Berry500 = Color(0xFFC8226A) // panel top
    val Pink = Color(0xFFFF4FA3) // sweetness, accent
    val Orange = Color(0xFFFF8A3D)
    val Yellow = Color(0xFFFFD23F) // primary button
    val Mint = Color(0xFF2ED3A6)
    val Sky = Color(0xFF3FB6FF)
    val Purple = Color(0xFF9B6BFF)
    val Gold = Color(0xFFFFB31F) // goal, stars, coins
    val AlertRed = Color(0xFFE0213A) // timer under 10 s
    val Ink = Color(0xFF4A1250) // text on yellow / gold
    val Lilac = Color(0xFFF1EAFF) // secondary text on panel
    val White = Color(0xFFFFFFFF)
    val SproutGreen = Color(0xFF4CC24A)
    val SpiderViolet = Color(0xFFB79CFF)
    val WhoopeeRed = Color(0xFFFF5A6E)
    val SproutRim = Color(0xFF1E4A12)
    val PinkLight = Color(0xFFFF7CC0)
    val OrangeLight = Color(0xFFFFB067)
    val MintLight = Color(0xFF6FE8C6)
    val GoldLight = Color(0xFFFFE680)
    val Butter = Color(0xFFFFE27A)
    val Blush = Color(0xFFFFB0C8)

    /** Translucent white used for secondary buttons, chips and dividers on the berry panel. */
    val WhiteVeil = Color(0x29FFFFFF)
    val WhiteRim = Color(0xB3FFFFFF)
    val BerryShade = Color(0x664A0626)

    val rainbow = listOf(Pink, Orange, Yellow, Mint, Sky, Purple)

    val panel = Brush.verticalGradient(listOf(Berry500, Berry700))
    val primaryButton = Brush.horizontalGradient(listOf(Yellow, Blush))
    val sweetness = Brush.horizontalGradient(listOf(Pink, Orange, Yellow, Mint, Sky, Purple))
    val goalReached = Brush.horizontalGradient(listOf(Butter, Gold))
    val rainbowBrush = Brush.horizontalGradient(rainbow)

    /** A top sheen over a primary face: light catching the upper half of a glossy candy pill. */
    val gloss = Brush.verticalGradient(0f to Color(0x66FFFFFF), 0.48f to Color(0x14FFFFFF), 0.5f to Color(0x00FFFFFF)) // polish sheen

    /** The same, fainter, for secondary pills, round buttons and chips. */
    val softGloss = Brush.verticalGradient(0f to Color(0x33FFFFFF), 0.5f to Color(0x00FFFFFF)) // polish sheen

    /** A soft light falling on the panel from above, so the card reads as a lit paper object. */
    val panelSheen = Brush.verticalGradient(0f to Color(0x2EFFFFFF), 0.3f to Color(0x00FFFFFF)) // polish sheen
}

@OptIn(ExperimentalTextApi::class)
private fun fredoka(weight: FontWeight) =
    Font(R.font.fredoka, weight = weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/**
 * Fredoka for UI; Lilita One only for big punchy display (title, signs, countdown).
 *
 * In Chinese both give way to ZCOOL KuaiLe, a rounded playful CJK face (SIL OFL), shipped cut down
 * to the characters the app shows (~28 KB). That is why the
 * styles are read in composition: they follow [LocalLanguage].
 */
object PinataType {
    val Fredoka = FontFamily(fredoka(FontWeight.Medium), fredoka(FontWeight.SemiBold), fredoka(FontWeight.Bold))
    val Lilita = FontFamily(Font(R.font.lilita_one))

    /** Has only the characters in `values-zh/strings.xml`, "中文" and ASCII: re-subset it when they change. */
    val Kuaile = FontFamily(Font(R.font.zcool_kuaile))

    /** The big display face for the current language. */
    val Display: FontFamily
        @Composable @ReadOnlyComposable get() = if (LocalLanguage.current == Language.ZH) Kuaile else Lilita

    // Sizes are design px, authored 1:1 as sp (1 px = 1 mm at 1 m).
    private val DISPLAY = TextStyle(fontFamily = Lilita, fontSize = 160.sp, lineHeight = 150.sp)
    private val HEADER = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 72.sp, lineHeight = 80.sp)
    private val SIGN = TextStyle(fontFamily = Lilita, fontSize = 96.sp, lineHeight = 100.sp)
    private val VALUE = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 52.sp)
    private val BODY = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 36.sp, lineHeight = 44.sp)
    private val LABEL = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp)
    private val BUTTON = TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 48.sp)

    val display: TextStyle @Composable @ReadOnlyComposable get() = localized(DISPLAY)
    val header: TextStyle @Composable @ReadOnlyComposable get() = localized(HEADER)
    val sign: TextStyle @Composable @ReadOnlyComposable get() = localized(SIGN)
    val value: TextStyle @Composable @ReadOnlyComposable get() = localized(VALUE)
    val body: TextStyle @Composable @ReadOnlyComposable get() = localized(BODY)
    val label: TextStyle @Composable @ReadOnlyComposable get() = localized(LABEL)
    val button: TextStyle @Composable @ReadOnlyComposable get() = localized(BUTTON)

    /** A style in the Latin faces, whatever the language (the "English" option of the picker). */
    val latinButton = BUTTON

    /** A style in the Chinese face, whatever the language (the "中文" option of the picker). */
    val chineseButton = BUTTON.copy(fontFamily = Kuaile, fontWeight = FontWeight.Normal)

    /**
     * KuaiLe has one weight and is already heavy: a synthesised bold on top of it clogs the
     * strokes, so in Chinese every style is drawn at its natural weight.
     */
    @Composable
    @ReadOnlyComposable
    private fun localized(style: TextStyle): TextStyle =
        if (LocalLanguage.current == Language.ZH) style.copy(fontFamily = Kuaile, fontWeight = FontWeight.Normal) else style
}

/**
 * PicoTheme with the app's palette. All 16 public roles are assigned explicitly: the panel is an
 * opaque berry surface (flat fills and gradients only, no blur or glass), so labels are white
 * and lilac rather than the system's Vibrant values.
 */
@Composable
fun PinataTheme(content: @Composable () -> Unit) {
    val system = systemColorScheme(LocalContext.current)
    val scheme =
        system.copy(
            fillPrimary = PinataColors.Berry500,
            fillSecondary = PinataColors.Berry700,
            fillTertiary = PinataColors.Berry900,
            fillLight = PinataColors.Pink,
            labelPrimaryLight = PinataColors.White,
            labelPrimary = PinataColors.White,
            labelSecondary = PinataColors.Lilac,
            labelTertiary = PinataColors.Lilac.copy(alpha = 0.7f),
            labelQuaternary = PinataColors.Lilac.copy(alpha = 0.5f),
            lightenHover = system.lightenHover,
            // SDK 6.2.8 made the default pressed tint stronger (vibrant level 11); up to 6.1.9 it
            // was the hover tint (level 8), which the panels were designed with.
            lightenPressed = system.lightenHover,
            error = PinataColors.AlertRed,
            alert = PinataColors.Orange,
            passable = PinataColors.Mint,
            interaction = PinataColors.Yellow,
            dividerLine = PinataColors.WhiteVeil,
        )
    PicoTheme(colorScheme = scheme, content = content)
}
