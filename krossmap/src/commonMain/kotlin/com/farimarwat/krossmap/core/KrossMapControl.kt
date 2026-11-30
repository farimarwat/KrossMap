package com.farimarwat.krossmap.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.launch

/**
 * A button shown on the map, in the bottom-end corner.
 *
 * Buttons are drawn natively on each platform: on iOS they are UIKit buttons with SF Symbols
 * (Liquid Glass on iOS 26 and later, system blur material before that); on Android they are
 * Material buttons.
 *
 * Pass a list of them to [KrossMap]'s `controls` parameter; they appear top to bottom in that order.
 */
public sealed class KrossMapControl {

    /**
     * Centers the camera on the device location, requesting a fresh fix.
     * Needs location permission.
     */
    public data object MyLocation : KrossMapControl()

    /** Switches between the flat (2D) view and a tilted (3D) view. */
    public data object Toggle3D : KrossMapControl()

    /**
     * Turns navigation-style following on and off: when on, location updates run and the camera
     * follows the device position and heading ([KrossCameraPositionState.cameraFollow]).
     * Shown highlighted while on. Needs location permission.
     */
    public data object Follow : KrossMapControl()

    /**
     * A button with your own icon and action.
     *
     * @property id Stable identifier, used to keep the button between updates.
     * @property iosSymbol The SF Symbol name used on iOS, e.g. "square.3.layers.3d".
     * @property icon The icon used on Android.
     * @property contentDescription Accessibility label on both platforms.
     * @property isActive Shows the button highlighted (for example while a mode is on).
     * @property onClick Called when the button is tapped.
     */
    public class Custom(
        public val id: String,
        public val iosSymbol: String,
        public val icon: ImageVector,
        public val contentDescription: String,
        public val isActive: Boolean = false,
        public val onClick: () -> Unit,
    ) : KrossMapControl()
}

/** What a platform needs to draw one control. */
internal data class ControlSpec(
    val key: String,
    val iosSymbol: String,
    val icon: ControlIcon,
    val contentDescription: String,
    val isActive: Boolean,
    val onClick: () -> Unit,
)

internal sealed class ControlIcon {
    data class Vector(val imageVector: ImageVector) : ControlIcon()
    data class Label(val text: String) : ControlIcon()
}

private const val TILT_3D = 45f

/**
 * Turns [controls] into platform-neutral [ControlSpec]s wired to the map and camera state.
 * Recomposes when the state a control reflects changes (tilt, following, location updates).
 */
@Composable
internal fun rememberControlSpecs(
    controls: List<KrossMapControl>,
    locationState: KrossLocationState,
    cameraPositionState: KrossCameraPositionState,
): List<ControlSpec> {
    val scope = rememberCoroutineScope()
    var recenterOnNextFix by remember { mutableStateOf(false) }

    // After a MyLocation tap without a known location, center as soon as a fix arrives.
    val location = locationState.currentLocation
    LaunchedEffect(location, recenterOnNextFix) {
        if (recenterOnNextFix && location != null) {
            recenterOnNextFix = false
            cameraPositionState.animateCamera(latitude = location.latitude, longitude = location.longitude)
        }
    }

    val is3D = cameraPositionState.tilt > 0f
    val isFollowing = cameraPositionState.cameraFollow && locationState.isUpdating

    return controls.map { control ->
        when (control) {
            KrossMapControl.MyLocation -> ControlSpec(
                key = "kross.myLocation",
                iosSymbol = "location",
                icon = ControlIcon.Vector(KrossMapIcons.MyLocation),
                contentDescription = "My location",
                isActive = false,
                onClick = {
                    locationState.currentLocation?.let { current ->
                        scope.launch {
                            cameraPositionState.animateCamera(
                                latitude = current.latitude,
                                longitude = current.longitude
                            )
                        }
                    } ?: run { recenterOnNextFix = true }
                    locationState.requestCurrentLocation()
                }
            )

            KrossMapControl.Toggle3D -> ControlSpec(
                key = "kross.toggle3d",
                // Like Apple Maps: the button names the view it switches to.
                iosSymbol = if (is3D) "view.2d" else "view.3d",
                icon = ControlIcon.Label(if (is3D) "2D" else "3D"),
                contentDescription = if (is3D) "Switch to 2D" else "Switch to 3D",
                isActive = false,
                onClick = {
                    cameraPositionState.tilt = if (cameraPositionState.tilt > 0f) 0f else TILT_3D
                }
            )

            KrossMapControl.Follow -> ControlSpec(
                key = "kross.follow",
                iosSymbol = if (isFollowing) "location.north.line.fill" else "location.north.line",
                icon = ControlIcon.Vector(KrossMapIcons.Navigation),
                contentDescription = if (isFollowing) "Stop following" else "Follow location",
                isActive = isFollowing,
                onClick = {
                    if (cameraPositionState.cameraFollow && locationState.isUpdating) {
                        cameraPositionState.cameraFollow = false
                        locationState.stopUpdates()
                    } else {
                        cameraPositionState.cameraFollow = true
                        locationState.startUpdates()
                    }
                }
            )

            is KrossMapControl.Custom -> ControlSpec(
                key = "custom.${control.id}",
                iosSymbol = control.iosSymbol,
                icon = ControlIcon.Vector(control.icon),
                contentDescription = control.contentDescription,
                isActive = control.isActive,
                onClick = control.onClick
            )
        }
    }
}
