package com.pico.theelectricfactory.vibelab.platform

import android.os.Bundle
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity

/**
 * The whole activity. [SpatialLaunchActivity] opens the DefaultStage described by the
 * `pico.spatial.stage.*` meta-data in the manifest, and routes PICO OS controller/hand ray hits
 * into the Stage's panels as ordinary Android pointer events — which is what makes tapping panels
 * work without any extra input plumbing.
 *
 * It also asks for the tracking permissions ([TrackingPermissions]) the first time, and rechecks
 * them on resume, in case the player changed them in the system settings.
 */
class LaunchActivity : SpatialLaunchActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TrackingPermissions.refresh(this)
        val missing = TrackingPermissions.missing(this)
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQUEST_TRACKING)
    }

    override fun onResume() {
        super.onResume()
        TrackingPermissions.refresh(this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_TRACKING) TrackingPermissions.refresh(this)
    }

    private companion object {
        const val REQUEST_TRACKING = 1
    }
}
