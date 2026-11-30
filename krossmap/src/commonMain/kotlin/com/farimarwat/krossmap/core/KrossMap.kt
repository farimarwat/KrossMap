package com.farimarwat.krossmap.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.farimarwat.krossmap.model.KrossCameraPosition
import com.farimarwat.krossmap.model.KrossCoordinate
import com.farimarwat.krossmap.model.KrossMarker

/**
 * A map: Google Maps on Android, Apple MapKit on iOS, with one API.
 *
 * Declare what is on the map in [content]:
 * ```
 * KrossMap(cameraPositionState = camera, locationState = location) {
 *     Marker(state = rememberKrossMarkerState(position), title = "Car", icon = carIcon, rotation = heading)
 *     Polyline(points = route, color = Color.Blue)
 *     Circle(center = start, radiusMeters = 200.0, fillColor = Color.Blue.copy(alpha = 0.2f))
 * }
 * ```
 *
 * @param modifier The [Modifier] to be applied to the map layout.
 * @param cameraPositionState Controls and observes the camera; see [rememberKrossCameraPositionState].
 * @param properties Map display and gesture settings; see [KrossMapProperties].
 * @param locationState The device location, used for camera following, the My Location and
 * Follow controls, and [KrossMapProperties.showMyLocation]. If null, the map keeps its own.
 * @param controls Buttons drawn natively in the bottom-end corner of the map, top to bottom.
 * See [KrossMapControl].
 * @param contentPadding Space your own UI covers at the map's edges (for example a bottom sheet).
 * The controls, the map logo and legal text, and the compass stay clear of it; on Android the
 * camera center moves into the uncovered area too.
 * @param onMapClick Called with the coordinate when the user taps the map (not a marker, shape or button).
 * @param onMapLongClick Called with the coordinate when the user long-presses the map.
 * @param onCameraIdle Called with the final position each time the camera stops moving.
 * @param content The markers and shapes on the map.
 */
@Composable
public expect fun KrossMap(
    modifier: Modifier = Modifier,
    cameraPositionState: KrossCameraPositionState,
    properties: KrossMapProperties = KrossMapProperties(),
    locationState: KrossLocationState? = null,
    controls: List<KrossMapControl> = emptyList(),
    contentPadding: PaddingValues = PaddingValues(),
    onMapClick: ((KrossCoordinate) -> Unit)? = null,
    onMapLongClick: ((KrossCoordinate) -> Unit)? = null,
    onCameraIdle: ((KrossCameraPosition) -> Unit)? = null,
    content: @Composable KrossMapScope.() -> Unit = {},
)

/**
 * The 1.x map, driven by a [KrossMapState]. It is now a thin wrapper over the 2.0 [KrossMap]:
 * declare markers and shapes inside `KrossMap { }` instead.
 */
@Suppress("DEPRECATION")
@Deprecated(
    "Declare markers and shapes inside KrossMap { Marker(...); Polyline(...) } and pass a " +
        "KrossLocationState. See the README migration guide."
)
@Composable
public fun KrossMap(
    modifier: Modifier = Modifier,
    mapState: KrossMapState,
    cameraPositionState: KrossCameraPositionState,
    properties: KrossMapProperties = KrossMapPropertiesDefaults.defaults(),
    controls: List<KrossMapControl> = emptyList(),
    contentPadding: PaddingValues = PaddingValues(),
    onMapClick: ((KrossCoordinate) -> Unit)? = null,
    onMapLongClick: ((KrossCoordinate) -> Unit)? = null,
    onMarkerClick: ((KrossMarker) -> Boolean)? = null,
    onCameraIdle: ((KrossCameraPosition) -> Unit)? = null,
    mapSettings: @Composable () -> Unit = {}
) {
    Box(modifier = modifier) {
        KrossMap(
            modifier = Modifier.matchParentSize(),
            cameraPositionState = cameraPositionState,
            properties = properties,
            locationState = mapState.locationState,
            controls = controls,
            contentPadding = contentPadding,
            onMapClick = onMapClick,
            onMapLongClick = onMapLongClick,
            onCameraIdle = onCameraIdle,
        ) {
            mapState.markers.forEach { marker ->
                key(marker.id) {
                    val markerState = rememberKrossMarkerState(marker.coordinate)
                    LaunchedEffect(marker.coordinate) { markerState.position = marker.coordinate }
                    Marker(
                        state = markerState,
                        title = marker.title,
                        icon = marker.icon?.let { KrossMarkerIcon.Bytes(it) },
                        rotation = marker.coordinate.bearing,
                        onClick = onMarkerClick?.let { callback -> { callback(marker) } },
                    )
                }
            }
            mapState.polylines.forEach { polyline ->
                key(polyline.id) {
                    Polyline(points = polyline.points, color = polyline.color, width = polyline.width.dp)
                }
            }
        }
        Box(modifier = Modifier.align(Alignment.BottomEnd)) {
            mapSettings()
        }
    }
}
