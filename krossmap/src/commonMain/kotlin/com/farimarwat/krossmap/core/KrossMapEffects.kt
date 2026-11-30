package com.farimarwat.krossmap.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Camera behaviour shared by both platforms:
 * - applies [KrossCameraPositionState.tilt] when it changes;
 * - follows [KrossLocationState.currentLocation] (position and bearing) while
 *   [KrossCameraPositionState.cameraFollow] is on.
 */
@Composable
internal fun KrossCameraEffects(
    locationState: KrossLocationState,
    cameraPositionState: KrossCameraPositionState
) {
    LaunchedEffect(cameraPositionState.tilt) {
        cameraPositionState.animateCamera(tilt = cameraPositionState.tilt)
    }

    val location = locationState.currentLocation
    val follow = cameraPositionState.cameraFollow
    LaunchedEffect(location, follow) {
        if (!follow || location == null) return@LaunchedEffect
        cameraPositionState.animateCamera(
            latitude = location.latitude,
            longitude = location.longitude,
            bearing = location.bearing,
            // Carry the requested tilt, so following never freezes a 2D/3D switch halfway.
            tilt = cameraPositionState.tilt,
        )
    }
}

/**
 * Pauses location updates while the app is in the background and stops them when [state]
 * leaves composition.
 */
@Composable
internal fun KrossLocationLifecycleEffect(state: KrossLocationState) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, state) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> state.pauseUpdates()
                Lifecycle.Event.ON_START -> state.resumeUpdates()
                // Permission may have been granted from a system dialog or Settings.
                Lifecycle.Event.ON_RESUME -> state.refreshPermission()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    DisposableEffect(state) {
        onDispose { state.release() }
    }
}
