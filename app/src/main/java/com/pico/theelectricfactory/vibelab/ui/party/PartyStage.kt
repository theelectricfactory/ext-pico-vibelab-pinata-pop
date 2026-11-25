package com.pico.theelectricfactory.vibelab.ui.party

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.theelectricfactory.vibelab.state.SettingsController
import com.pico.theelectricfactory.vibelab.ui.i18n.Localized
import com.pico.theelectricfactory.vibelab.ui.menu.SettingsEvent
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.pico.theelectricfactory.vibelab.game.TitleSlot
import android.view.View
import androidx.compose.ui.platform.LocalView
import com.pico.theelectricfactory.vibelab.ui.components.LocalUiClick
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.dsl.registerSystem
import com.pico.spatial.ui.foundation.dsl.unregisterSystem
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalHandControllerHaptic
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.theelectricfactory.vibelab.game.GameSystem
import com.pico.theelectricfactory.vibelab.game.HandInput
import com.pico.theelectricfactory.vibelab.game.Haptics
import com.pico.theelectricfactory.vibelab.game.ModelCatalog
import com.pico.theelectricfactory.vibelab.game.ModelLibrary
import com.pico.theelectricfactory.vibelab.game.PartyWorld
import com.pico.theelectricfactory.vibelab.game.MENU_DENSITY
import com.pico.theelectricfactory.vibelab.game.RoomColliders
import com.pico.theelectricfactory.vibelab.game.SoundBoard
import com.pico.theelectricfactory.vibelab.game.StageFx
import com.pico.theelectricfactory.vibelab.game.StagePanels
import com.pico.theelectricfactory.vibelab.platform.TrackingPermissions
import com.pico.theelectricfactory.vibelab.state.GameController
import com.pico.theelectricfactory.vibelab.ui.menu.MenuEvent

/** Everything a Stage visit creates, so it can all be released when the Stage closes. */
private class StageSession {
    var world: PartyWorld? = null
    var sound: SoundBoard? = null
    var input: HandInput? = null
    var room: RoomColliders? = null
    var library: ModelLibrary? = null

    fun release() {
        GameSystem.active = null
        world?.release()
        sound?.release()
        input?.stop()
        room?.stop()
        library?.release()
        world = null
    }
}

/**
 * The whole app, in the player's own room (the DefaultStage, mixed: passthrough stays on).
 *
 * The 3D content strategy is ECS runtime entities: models and sounds loaded from `assets/`, the
 * world driven by [GameSystem] each frame. Every 2D element is an [AttachmentPanel] whose entity
 * the world places in meters (HUD, countdown, hint, two sign slots, the result/pause panel spot).
 *
 * Each panel collects only the state it shows, inside its own attachment, and every callback is
 * created once: a score change recomposes the HUD alone, not the whole Stage and all six panels.
 */
@Composable
fun PartyStage(controller: GameController, settingsController: SettingsController) {
    val navigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    val fx = remember { StageFx() }
    // The panel spot never shows the HUD's facts: without them, a score or clock change leaves it alone.
    val menuParty = remember(controller) { controller.party.map { it.copy(hud = null) }.distinctUntilChanged() }
    val metersPerDp = LocalPhysicalLengthConverter.current.dpToLength(1.dp, LengthUnit.Meters)
    // Every attachment is capped at the Stage's height (1440 px = 720 dp), explicit size or not, and
    // the menu's screens are taller. So the menu is drawn at fewer px per dp, and PartyWorld scales
    // its entity back up by the same factor.
    val stageDensity = LocalDensity.current
    val menuDensity = remember(stageDensity) { Density(stageDensity.density * MENU_DENSITY, stageDensity.fontScale) }
    val hapticEngine = LocalHandControllerHaptic.current
    val appContext = LocalContext.current.applicationContext
    val session = remember { StageSession() }
    val lifecycleOwner = LocalLifecycleOwner.current

    val onEvent: (PartyEvent) -> Unit = remember(controller) { { event ->
        when (event) {
            PartyEvent.Pause -> controller.pause()
            PartyEvent.Resume -> controller.resume()
            PartyEvent.Replay -> controller.replay()
            PartyEvent.Next -> controller.nextParty()
            PartyEvent.PartyCard -> controller.backToCard()
            PartyEvent.Title -> controller.backToTitle()
            PartyEvent.Settings -> controller.openSettings()
            PartyEvent.Exit -> controller.requestExit()
            PartyEvent.CloseOverlay -> controller.closeOverlay()
        }
    } }
    val onSettingsEvent: (SettingsEvent) -> Unit = remember(controller, settingsController) { { event ->
        when (event) {
            is SettingsEvent.SetLanguage -> settingsController.setLanguage(event.language)
            is SettingsEvent.SetSounds -> settingsController.setSounds(event.on)
            is SettingsEvent.SetMusic -> settingsController.setMusic(event.on)
            SettingsEvent.Done -> controller.closeOverlay()
        }
    } }
    // The Stage is the app's only container: closing it leaves the app. The ON_DESTROY observer
    // below and the DisposableEffect release the round, the world and every resource.
    val onExitConfirmed: () -> Unit = remember(controller, navigator, scope) { {
        controller.closeOverlay()
        scope.launch { navigator.closeStage() }
    } }
    // The tap sound goes through this visit's sound board, which honours the Sounds toggle.
    val uiClick: () -> Unit = remember(session) { { session.sound?.click() } }
    val onMenuEvent: (MenuEvent) -> Unit = remember(controller) { { event ->
        when (event) {
            MenuEvent.LetsParty -> controller.showCard()
            is MenuEvent.Select -> controller.select(event.party)
            MenuEvent.Start -> controller.startSelected()
        }
    } }
    val onTitleSlot: (TitleSlot?) -> Unit = remember(fx) { { fx.setTitleSlot(it) } }

    DisposableEffect(Unit) {
        registerSystem<GameSystem>()
        onDispose {
            session.release()
            unregisterSystem<GameSystem>()
        }
    }

    // The system menu (or taking the headset off) pauses the party; a closed Stage ends it.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_PAUSE -> controller.pause()
                Lifecycle.Event.ON_DESTROY -> controller.onStageClosed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // A tracking permission granted while the Stage is open: start that tracking again so it
    // picks the data up (both report nothing until allowed).
    LaunchedEffect(session) {
        var seen = TrackingPermissions.granted.value
        TrackingPermissions.granted.collect { now ->
            val added = now - seen
            seen = now
            if (TrackingPermissions.HAND_TRACKING in added) session.input?.restartHands()
            if (TrackingPermissions.SPATIAL_DATA in added) session.room?.restartTracking()
        }
    }

    SpatialView(
        initial = { content, attachments ->
            val root = Entity().apply { setName("party_root") }
            content.addEntity(root)
            fun panel(id: String) = (attachments.entity(id) ?: Entity()).also { root.addChild(it) }
            val panels =
                StagePanels(
                    hud = panel(HUD),
                    countdown = panel(COUNTDOWN),
                    hint = panel(HINT),
                    menu = panel(MENU),
                    signs = listOf(panel(SIGN_0), panel(SIGN_1)),
                    metersPerDp = metersPerDp,
                )
            try {
                val library = ModelLibrary.load(ModelCatalog.files).also { session.library = it }
                val sound = SoundBoard(root, settingsController.settings, appContext).also { session.sound = it }
                val input = HandInput().also { it.space = root; it.start(); session.input = it }
                val room = RoomColliders(root).also { it.start(); session.room = it }
                val world = PartyWorld(root, controller, library, sound, Haptics(hapticEngine), input, room, panels, fx)
                session.world = world
                GameSystem.active = world
            } catch (e: Exception) {
                Log.e(TAG, "Could not set up the party", e)
                controller.backToCard()
            }
        },
        attachments = {
            // Each attachment is its own ComposeView: each one gets the player's language and the
            // tap sound separately, and collects only its own state.
            AttachmentPanel(HUD) {
                PanelContent(settingsController, uiClick) {
                    val party by controller.party.collectAsStateWithLifecycle()
                    HudPanel(party, onEvent)
                }
            }
            AttachmentPanel(COUNTDOWN) {
                PanelContent(settingsController, uiClick) {
                    val countdown by fx.countdown.collectAsStateWithLifecycle()
                    CountdownPanel(countdown)
                }
            }
            AttachmentPanel(HINT) {
                PanelContent(settingsController, uiClick) {
                    HintPanel()
                }
            }
            AttachmentPanel(MENU) {
                CompositionLocalProvider(LocalDensity provides menuDensity) {
                    PanelContent(settingsController, uiClick) {
                        val party by menuParty.collectAsStateWithLifecycle(controller.party.value.copy(hud = null))
                        val menu by controller.menu.collectAsStateWithLifecycle()
                        val overlay by controller.overlay.collectAsStateWithLifecycle()
                        val settings by settingsController.settings.collectAsStateWithLifecycle()
                        StageMenuPanel(party, menu, overlay, settings, onMenuEvent, onEvent, onSettingsEvent, onExitConfirmed, onTitleSlot = onTitleSlot)
                    }
                }
            }
            AttachmentPanel(SIGN_0) {
                PanelContent(settingsController, uiClick) {
                    val sign by fx.signs[0].collectAsStateWithLifecycle()
                    SignPanel(sign)
                }
            }
            AttachmentPanel(SIGN_1) {
                PanelContent(settingsController, uiClick) {
                    val sign by fx.signs[1].collectAsStateWithLifecycle()
                    SignPanel(sign)
                }
            }
        },
    )
}

/**
 * What every panel shares: the player's language and the tap sound of its controls.
 *
 * It also turns off Android's own touch sound for the panel's views. With the system's "touch
 * sounds" on, every tap on a panel also played the system click (from system_server, so the app's
 * Sounds toggle could not silence it); the app's own tap sound replaces it and follows the toggle.
 */
@Composable
private fun PanelContent(settingsController: SettingsController, uiClick: () -> Unit, content: @Composable () -> Unit) {
    val language by remember(settingsController) { settingsController.settings.map { it.language }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(settingsController.settings.value.language)
    val view = LocalView.current
    DisposableEffect(view) {
        var v: View? = view
        while (v != null) {
            v.isSoundEffectsEnabled = false
            v = v.parent as? View
        }
        onDispose {}
    }
    Localized(language) { CompositionLocalProvider(LocalUiClick provides uiClick, content = content) }
}

private const val TAG = "PartyStage"
private const val HUD = "hud"
private const val COUNTDOWN = "countdown"
private const val HINT = "hint"
private const val MENU = "menu"
private const val SIGN_0 = "sign_0"
private const val SIGN_1 = "sign_1"
