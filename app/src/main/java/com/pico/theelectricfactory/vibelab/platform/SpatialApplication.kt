package com.pico.theelectricfactory.vibelab.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.pico.theelectricfactory.vibelab.data.SharedPrefsProgressRepository
import com.pico.theelectricfactory.vibelab.data.SharedPrefsSettingsRepository
import com.pico.theelectricfactory.vibelab.state.SettingsController
import java.util.Locale
import com.pico.theelectricfactory.vibelab.ui.components.PanelImages
import com.pico.theelectricfactory.vibelab.domain.model.PartyCatalog
import com.pico.theelectricfactory.vibelab.mainApp
import com.pico.theelectricfactory.vibelab.state.GameController

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        controller = GameController(SharedPrefsProgressRepository(this, PartyCatalog.count))
        settings = SettingsController(SharedPrefsSettingsRepository(this) { Locale.getDefault().toLanguageTag() })
        PanelImages.preload(this)
        launch(::mainApp)
    }

    companion object {
        /**
         * The one game state. It lives at app scope, outside the Stage's composition, so it survives
         * the Stage being closed and reopened.
         */
        lateinit var controller: GameController
            private set

        /** Language, sounds and music, read by every panel and by the sound board. */
        lateinit var settings: SettingsController
            private set
    }
}
