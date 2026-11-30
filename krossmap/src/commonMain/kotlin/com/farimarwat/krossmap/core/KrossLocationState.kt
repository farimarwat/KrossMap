package com.farimarwat.krossmap.core

import androidx.compose.runtime.Composable
import com.farimarwat.krossmap.model.KrossCoordinate

/**
 * The device location, separate from any map: permission, updates, the latest fix with its
 * heading, and errors. All properties are Compose state.
 *
 * Pass it to [KrossMap] to drive camera following, the My Location and Follow controls, and
 * the native location dot ([KrossMapProperties.showMyLocation]).
 *
 * Updates pause while the app is in the background, resume when it returns, and stop when the
 * state leaves composition. Create it with [rememberKrossLocationState].
 */
public expect class KrossLocationState {

    /** The latest location, or null before the first fix. Its bearing is the direction of travel. */
    public val currentLocation: KrossCoordinate?

    /** The last location problem, or null when location is working. Cleared by the next fix. */
    public val locationError: KrossLocationError?

    /** Whether continuous updates are on (between [startUpdates] and [stopUpdates]). */
    public val isUpdating: Boolean

    /**
     * Whether the app has location permission. Refreshed when the app returns to the
     * foreground and whenever updates start. The library does not ask for permission itself.
     */
    public val hasPermission: Boolean

    /** Begins continuous location updates. */
    public fun startUpdates()

    /** Stops all location updates, including a pending [requestCurrentLocation]. */
    public fun stopUpdates()

    /** Gets one fresh location; continuous updates, if running, are not affected. */
    public fun requestCurrentLocation()

    /** Called on every fix, after [currentLocation] is updated (used by the 1.x API). */
    internal var onFix: ((KrossCoordinate) -> Unit)?

    internal fun pauseUpdates()
    internal fun resumeUpdates()
    internal fun refreshPermission()
    internal fun release()
}

/** Creates and remembers a [KrossLocationState] tied to this composition's lifecycle. */
@Composable
public expect fun rememberKrossLocationState(): KrossLocationState
