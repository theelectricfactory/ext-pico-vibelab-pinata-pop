package com.pico.theelectricfactory.vibelab.ui.i18n

import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.pico.theelectricfactory.vibelab.domain.model.Language
import java.util.Locale

/** The language the panels are drawn in. Also picks the fonts (see `PinataType`). */
val LocalLanguage = compositionLocalOf { Language.EN }

/** The app's resources, resolved for [LocalLanguage] rather than the device's locale. */
val LocalAppResources = compositionLocalOf<Resources?> { null }

/**
 * Draws [content] in [language]. The app picks its language itself (Settings), so the text comes
 * from a resources object configured for that locale instead of the system one: switching it
 * recomposes the panels on the spot, with no activity restart (which would close the Stage).
 *
 * Each `AttachmentPanel` is its own ComposeView, so every panel is wrapped in this separately.
 */
@Composable
fun Localized(language: Language, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val resources =
        remember(context, language) {
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language.tag)) }
            context.createConfigurationContext(config).resources
        }
    CompositionLocalProvider(LocalLanguage provides language, LocalAppResources provides resources, content = content)
}

/** A string in the player's language. */
@Composable
@ReadOnlyComposable
fun tr(@StringRes id: Int, vararg args: Any): String {
    val resources = LocalAppResources.current ?: LocalContext.current.resources
    return if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
}
