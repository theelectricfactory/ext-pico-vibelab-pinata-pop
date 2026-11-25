package com.pico.theelectricfactory.vibelab.data

import android.content.Context
import com.pico.theelectricfactory.vibelab.domain.model.AppSettings
import com.pico.theelectricfactory.vibelab.domain.model.Language

/** Saved settings: language, sounds, music. */
interface SettingsRepository {
    fun load(): AppSettings

    fun save(settings: AppSettings)
}

/**
 * On-device storage. On the very first launch there is no saved language yet: it follows the
 * device ([deviceLanguageTag]) and is saved straight away, so later launches keep it until the
 * player picks another one in Settings.
 */
class SharedPrefsSettingsRepository(context: Context, private val deviceLanguageTag: () -> String?) : SettingsRepository {
    private val prefs = context.getSharedPreferences("pinata_settings", Context.MODE_PRIVATE)

    override fun load(): AppSettings {
        val saved = Language.fromTag(prefs.getString(LANGUAGE, null))
        val language = saved ?: Language.forDevice(deviceLanguageTag()).also { prefs.edit().putString(LANGUAGE, it.tag).apply() }
        return AppSettings(language = language, sounds = prefs.getBoolean(SOUNDS, true), music = prefs.getBoolean(MUSIC, true))
    }

    override fun save(settings: AppSettings) {
        prefs.edit()
            .putString(LANGUAGE, settings.language.tag)
            .putBoolean(SOUNDS, settings.sounds)
            .putBoolean(MUSIC, settings.music)
            .apply()
    }

    private companion object {
        const val LANGUAGE = "language"
        const val SOUNDS = "sounds"
        const val MUSIC = "music"
    }
}
