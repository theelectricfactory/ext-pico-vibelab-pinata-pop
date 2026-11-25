package com.pico.theelectricfactory.vibelab.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.domain.model.AppSettings
import com.pico.theelectricfactory.vibelab.domain.model.Language
import com.pico.theelectricfactory.vibelab.ui.components.ButtonKind
import com.pico.theelectricfactory.vibelab.ui.components.GearGlyph
import com.pico.theelectricfactory.vibelab.ui.components.PinataButton
import com.pico.theelectricfactory.vibelab.ui.components.PinataPanel
import com.pico.theelectricfactory.vibelab.ui.components.PinataToggle
import com.pico.theelectricfactory.vibelab.ui.components.PowerGlyph
import com.pico.theelectricfactory.vibelab.ui.components.SegmentOption
import com.pico.theelectricfactory.vibelab.ui.components.SettingRow
import com.pico.theelectricfactory.vibelab.ui.components.StickerText
import com.pico.theelectricfactory.vibelab.ui.i18n.tr
import com.pico.theelectricfactory.vibelab.ui.theme.PinataColors
import com.pico.theelectricfactory.vibelab.ui.theme.PinataType

/** What the Settings panel can change. */
sealed interface SettingsEvent {
    data class SetLanguage(val language: Language) : SettingsEvent

    data class SetSounds(val on: Boolean) : SettingsEvent

    data class SetMusic(val on: Boolean) : SettingsEvent

    data object Done : SettingsEvent
}

/**
 * Settings, at the panel spot: language, sounds, music. Every change applies at once (the panel
 * redraws in the new language while it is open) and is saved; "Done" goes back to what was there.
 *
 * Each language is named in itself, in its own font, so a player who cannot read the current
 * language still finds theirs.
 */
@Composable
fun SettingsPanel(settings: AppSettings, onEvent: (SettingsEvent) -> Unit) {
    PinataPanel(width = 900.dp, spacing = 24.dp) {
        GearGlyph(Modifier.size(72.dp))
        StickerText(tr(R.string.settings_title), PinataType.header.copy(fontFamily = PinataType.Display, fontSize = 84.sp), SolidColor(PinataColors.White), PinataColors.Ink, rimWidth = 10f, depth = 5.dp)
        SettingRow(tr(R.string.settings_language)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SegmentOption("English", PinataType.latinButton, settings.language == Language.EN, { onEvent(SettingsEvent.SetLanguage(Language.EN)) })
                SegmentOption("中文", PinataType.chineseButton, settings.language == Language.ZH, { onEvent(SettingsEvent.SetLanguage(Language.ZH)) })
            }
        }
        val on = tr(R.string.settings_on)
        val off = tr(R.string.settings_off)
        SettingRow(tr(R.string.settings_sounds)) {
            PinataToggle(settings.sounds, { onEvent(SettingsEvent.SetSounds(it)) }, tr(R.string.settings_sounds), if (settings.sounds) on else off)
        }
        SettingRow(tr(R.string.settings_music)) {
            PinataToggle(settings.music, { onEvent(SettingsEvent.SetMusic(it)) }, tr(R.string.settings_music), if (settings.music) on else off)
        }
        PinataButton(tr(R.string.settings_done), { onEvent(SettingsEvent.Done) }, minWidth = 480)
    }
}

/**
 * "Leave the party?": asked before the app closes, from any exit button. Staying is the primary
 * (yellow) action, so a stray tap never throws the player out.
 */
@Composable
fun ExitConfirmPanel(onExit: () -> Unit, onStay: () -> Unit) {
    PinataPanel(width = 820.dp, spacing = 26.dp) {
        PowerGlyph(Modifier.size(72.dp))
        StickerText(tr(R.string.exit_title), PinataType.header.copy(fontFamily = PinataType.Display, fontSize = 80.sp), SolidColor(PinataColors.White), PinataColors.Ink, rimWidth = 10f, depth = 5.dp)
        Text(text = tr(R.string.exit_body), style = PinataType.body, color = PinataColors.Lilac, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            PinataButton(tr(R.string.exit_cancel), onStay)
            PinataButton(tr(R.string.exit_confirm), onExit, kind = ButtonKind.SECONDARY)
        }
    }
}
