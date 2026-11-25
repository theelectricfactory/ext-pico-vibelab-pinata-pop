package com.pico.theelectricfactory.vibelab.platform

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The runtime permissions the game's tracking needs. From Spatial SDK 6.2.8 the manifest
 * declaration alone is not enough: until the player allows them, hand tracking reports no hands
 * (catching falls back to controllers) and the spatial mesh reports no room (the rope and the
 * burst pieces use the default heights).
 *
 * [LaunchActivity] asks for whatever is missing and refreshes [granted]; the party restarts the
 * matching tracking as soon as a permission arrives, without reopening the Stage.
 */
object TrackingPermissions {
    const val HAND_TRACKING = "com.picovr.permission.HAND_TRACKING"
    const val SPATIAL_DATA = "com.picovr.permission.SPATIAL_DATA"
    val ALL = arrayOf(HAND_TRACKING, SPATIAL_DATA)

    private val state = MutableStateFlow<Set<String>>(emptySet())
    val granted: StateFlow<Set<String>> = state

    fun missing(context: Context): List<String> =
        ALL.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    fun refresh(context: Context) {
        state.value = ALL.toSet() - missing(context).toSet()
    }
}
