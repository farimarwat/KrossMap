package com.farimarwat.krossmap.core

import androidx.compose.runtime.Composable
import com.farimarwat.krossmap.model.KrossCameraPosition
import com.farimarwat.krossmap.model.KrossCoordinate

/**
 * A multiplatform representation of a map camera controller and its state.
 *
 * Read [position] and [isMoving] to observe the camera (both are Compose state, so reading them
 * recomposes when they change), and use [animateCamera], [moveCamera] or [animateToBounds]
 * to move it.
 *
 * This is an `expect` class and should have platform-specific implementations.
 */
public expect class KrossCameraPositionState {

    /**
     * The tilt the camera is asked to use, in degrees. Changing it animates the camera.
     * A tilt of 0 is directly overhead, while higher values represent angled views.
     */
    public var tilt: Float

    /**
     * Whether the camera should follow [KrossLocationState.currentLocation] automatically, moving to
     * each new position and turning to its bearing. Dragging the map turns it off, as in
     * Google Maps and Apple Maps.
     */
    public var cameraFollow: Boolean

    /**
     * The camera's current position, updated continuously while it moves
     * (by animation or by the user).
     */
    public val position: KrossCameraPosition

    /** Whether the camera is moving right now, by animation or by a user gesture. */
    public val isMoving: Boolean

    /**
     * Animates the camera to the specified location and orientation.
     *
     * @param latitude The target latitude to move to. If null, the latitude remains unchanged.
     * @param longitude The target longitude to move to. If null, the longitude remains unchanged.
     * @param bearing The new direction (in degrees) the camera should face. If null, bearing is unchanged.
     * @param tilt The desired tilt angle for the camera. If null, tilt remains unchanged.
     * @param zoom The zoom level to apply, using Google Maps zoom levels on both platforms
     * (iOS converts it to an equivalent MapKit camera distance). If null, the current zoom remains unchanged.
     * @param durationMillis The duration of the animation in milliseconds. Default is 1000ms.
     * 0 or less moves the camera without animation.
     *
     * Suspends until the animation finishes.
     */
    public suspend fun animateCamera(
        latitude: Double? = null,
        longitude: Double? = null,
        bearing: Float? = null,
        tilt: Float? = null,
        zoom: Float? = null,
        durationMillis: Int = 1000
    )

    /**
     * Moves the camera at once, without animation. Null values keep the current value.
     */
    public fun moveCamera(
        latitude: Double? = null,
        longitude: Double? = null,
        bearing: Float? = null,
        tilt: Float? = null,
        zoom: Float? = null,
    )

    /**
     * Animates the camera so all [points] are visible, north up and flat (2D), with [paddingDp]
     * of space on every side. Turns [cameraFollow] off, since following would move away again.
     * Does nothing if [points] is empty.
     *
     * Suspends until the animation finishes.
     */
    public suspend fun animateToBounds(
        points: List<KrossCoordinate>,
        paddingDp: Float = 48f,
        durationMillis: Int = 1000,
    )
}


/**
 * Creates and remembers a [KrossCameraPositionState] to manage camera movement and tracking
 * within a Compose environment.
 *
 * This state object persists across recompositions and can be used to programmatically
 * control the map camera (e.g., animate or track movements).
 *
 * @param latitude The initial latitude for the camera.
 * @param longitude The initial longitude for the camera.
 * @param zoom The initial zoom level. Default is 0f.
 * @param tilt The initial tilt of the camera in degrees. Default is 0f.
 * @param bearing The initial bearing or orientation the camera should face. Default is 0f.
 * @param cameraFollow Whether the camera should automatically follow movement. Default is true.
 * @return A remembered [KrossCameraPositionState] instance tied to the composition lifecycle.
 */
@Composable
public expect fun rememberKrossCameraPositionState(
    latitude: Double,
    longitude: Double,
    zoom: Float = 0f,
    tilt: Float = 0f,
    bearing: Float = 0f,
    cameraFollow: Boolean = true
): KrossCameraPositionState
