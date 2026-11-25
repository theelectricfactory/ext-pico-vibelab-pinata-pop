package com.pico.theelectricfactory.vibelab.game

import com.pico.spatial.ui.platform.HandController
import com.pico.spatial.ui.platform.HandControllerHapticType
import com.pico.spatial.ui.platform.SpatialHandControllerHaptic

/**
 * Controller rumble from game code. The SDK only hands out its haptic engine through Compose
 * (`LocalHandControllerHaptic`), so the Stage composable passes it in once and the world calls
 * it from the frame loop (main thread). It does nothing for tracked hands, and nothing at all if
 * the player has turned system vibration off.
 */
class Haptics(private val engine: SpatialHandControllerHaptic) {
    fun sweet(right: Boolean) = buzz(right, SWEET)

    fun golden(right: Boolean) = buzz(right, GOLDEN)

    fun yuck(right: Boolean) = buzz(right, YUCK)

    private fun buzz(right: Boolean, type: HandControllerHapticType) =
        engine.feedback(type, if (right) HandController.Right else HandController.Left)

    private companion object {
        // level 0..255, frequency 40..500 Hz, duration ms.
        val SWEET = HandControllerHapticType.custom(150, 180, 30)
        val GOLDEN = HandControllerHapticType.custom(230, 220, 70)
        val YUCK = HandControllerHapticType.custom(255, 60, 120)
    }
}
