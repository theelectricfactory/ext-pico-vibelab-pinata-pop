package com.pico.theelectricfactory.vibelab.state

import com.pico.theelectricfactory.vibelab.data.SettingsRepository
import com.pico.theelectricfactory.vibelab.domain.model.AppSettings
import com.pico.theelectricfactory.vibelab.domain.model.Language
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Language, sounds and music. Every change is saved at once and published on [settings]: the
 * panels re-read their text from it (no restart), and the sound board checks it on every play.
 */
class SettingsController(private val repository: SettingsRepository) {
    private val _settings = MutableStateFlow(repository.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun setLanguage(language: Language) = change { it.copy(language = language) }

    fun setSounds(on: Boolean) = change { it.copy(sounds = on) }

    fun setMusic(on: Boolean) = change { it.copy(music = on) }

    private fun change(edit: (AppSettings) -> AppSettings) {
        val next = edit(_settings.value)
        if (next == _settings.value) return
        _settings.value = next
        repository.save(next)
    }
}
