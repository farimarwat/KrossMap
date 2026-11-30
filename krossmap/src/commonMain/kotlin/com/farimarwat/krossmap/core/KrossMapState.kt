package com.farimarwat.krossmap.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.farimarwat.krossmap.model.KrossCoordinate
import com.farimarwat.krossmap.model.KrossMarker
import com.farimarwat.krossmap.model.KrossPolyLine

private const val MIGRATION =
    "Declare markers and shapes inside KrossMap { Marker(...); Polyline(...) }, " +
        "and use rememberKrossLocationState() for location. See the README migration guide."

/**
 * The 1.x state holder: a list of markers and polylines plus the device location.
 *
 * In 2.0, put [Marker] and [Polyline] directly inside `KrossMap { }` and use
 * [KrossLocationState] for location. This class keeps working as a thin wrapper.
 */
@Deprecated(MIGRATION)
public class KrossMapState internal constructor(
    /** The location this state wraps; pass it to the 2.0 API while migrating. */
    public val locationState: KrossLocationState
) {
    /**
     * The current location of the user/device, if available.
     * Its [KrossCoordinate.bearing] is the direction of travel.
     */
    public val currentLocation: KrossCoordinate? get() = locationState.currentLocation

    /** The last location problem, or null when location is working. */
    public val locationError: KrossLocationError? get() = locationState.locationError

    /** Whether continuous location updates are on. */
    public val isLocationUpdating: Boolean get() = locationState.isUpdating

    internal val markers: SnapshotStateList<KrossMarker> = mutableStateListOf()
    internal val polylines: SnapshotStateList<KrossPolyLine> = mutableStateListOf()

    /** Called on every location update. */
    public var onUpdateLocation: (KrossCoordinate) -> Unit = { }

    init {
        locationState.onFix = { onUpdateLocation(it) }
    }

    /** Adds a marker, or updates the marker with the same [KrossMarker.id] (animated). */
    public fun addOrUpdateMarker(marker: KrossMarker) {
        val index = markers.indexOfFirst { it.id == marker.id }
        if (index != -1) markers[index] = marker else markers.add(marker)
    }

    /** Removes the marker with the same [KrossMarker.id]. */
    public fun removeMarker(marker: KrossMarker) {
        markers.removeAll { it.id == marker.id }
    }

    /** Adds a polyline; one with the same [KrossPolyLine.id] is replaced. */
    public fun addPolyLine(polyLine: KrossPolyLine) {
        val index = polylines.indexOfFirst { it.id == polyLine.id }
        if (index != -1) polylines[index] = polyLine else polylines.add(polyLine)
    }

    /** Removes the polyline with the same [KrossPolyLine.id]. */
    public fun removePolyLine(polyline: KrossPolyLine) {
        polylines.removeAll { it.id == polyline.id }
    }

    /** See [KrossLocationState.requestCurrentLocation]. */
    public fun requestCurrentLocation(): Unit = locationState.requestCurrentLocation()

    /** See [KrossLocationState.startUpdates]. */
    public fun startLocationUpdate(): Unit = locationState.startUpdates()

    /** See [KrossLocationState.stopUpdates]. */
    public fun stopLocationUpdate(): Unit = locationState.stopUpdates()
}

/** Remembers a 1.x [KrossMapState]. */
@Suppress("DEPRECATION")
@Deprecated(MIGRATION, ReplaceWith("rememberKrossLocationState()"))
@Composable
public fun rememberKrossMapState(): KrossMapState {
    val location = rememberKrossLocationState()
    return remember(location) { KrossMapState(location) }
}
