package com.pico.theelectricfactory.vibelab

import com.pico.spatial.ui.foundation.dsl.DefaultStage
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.theelectricfactory.vibelab.platform.SpatialApplication
import com.pico.theelectricfactory.vibelab.ui.party.PartyStage
import com.pico.theelectricfactory.vibelab.ui.theme.PinataTheme

/**
 * One container: the app opens straight into its Stage (Full Space, mixed), so the whole game —
 * title, party card, countdown, play, results — happens in the player's own room, one panel at a
 * time at the "panel spot". The Stage's id and style live in the manifest.
 */
fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultStage { PinataTheme { PartyStage(SpatialApplication.controller, SpatialApplication.settings) } }
    }
