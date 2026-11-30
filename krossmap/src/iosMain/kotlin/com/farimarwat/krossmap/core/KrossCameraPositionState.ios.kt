package com.farimarwat.krossmap.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.farimarwat.krossmap.model.KrossCameraPosition
import com.farimarwat.krossmap.model.KrossCoordinate
import com.farimarwat.krossmap.utils.cameraDistanceToZoom
import com.farimarwat.krossmap.utils.fitBounds
import com.farimarwat.krossmap.utils.normalizeBearing
import com.farimarwat.krossmap.utils.zoomToCameraDistance
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.MapKit.MKMapCamera
import platform.MapKit.MKMapView
import platform.UIKit.UIScreen
import platform.UIKit.UIView
import kotlin.coroutines.resume

public actual class KrossCameraPositionState internal constructor(
    initialLatitude: Double,
    initialLongitude: Double,
    initialZoom: Float,
    initialBearing: Float,
    initialTilt: Float,
) {

    public actual var tilt: Float by mutableStateOf(initialTilt)
    public actual var cameraFollow: Boolean by mutableStateOf(true)

    private var currentPosition: KrossCameraPosition by mutableStateOf(
        KrossCameraPosition(
            target = KrossCoordinate(initialLatitude, initialLongitude),
            zoom = initialZoom,
            bearing = initialBearing,
            tilt = initialTilt
        )
    )
    public actual val position: KrossCameraPosition get() = currentPosition

    private var moving: Boolean by mutableStateOf(false)
    public actual val isMoving: Boolean get() = moving

    private var mapView: MKMapView? = null

    /** The starting camera, until it has been applied at the map's real size. */
    private var pendingStart: KrossCameraPosition? = null

    @OptIn(ExperimentalForeignApi::class)
    public actual suspend fun animateCamera(
        latitude: Double?,
        longitude: Double?,
        bearing: Float?,
        tilt: Float?,
        zoom: Float?,
        durationMillis: Int
    ) {
        val map = mapView ?: return
        val newCamera = cameraFor(map, latitude, longitude, bearing, tilt, zoom)

        if (durationMillis <= 0) {
            map.setCamera(newCamera, animated = false)
            return
        }

        // A camera change inside a UIView animation block uses that block's duration.
        suspendCancellableCoroutine { continuation ->
            UIView.animateWithDuration(
                duration = durationMillis / 1000.0,
                animations = { map.setCamera(newCamera, animated = false) },
                completion = { _ -> if (continuation.isActive) continuation.resume(Unit) }
            )
        }
    }

    public actual fun moveCamera(
        latitude: Double?,
        longitude: Double?,
        bearing: Float?,
        tilt: Float?,
        zoom: Float?,
    ) {
        val map = mapView
        if (map == null) {
            // Not on screen yet: remember it as the starting position.
            val current = currentPosition
            currentPosition = current.copy(
                target = KrossCoordinate(
                    latitude ?: current.target.latitude,
                    longitude ?: current.target.longitude
                ),
                zoom = zoom ?: current.zoom,
                bearing = bearing ?: current.bearing,
                tilt = tilt ?: current.tilt
            )
            return
        }
        map.setCamera(cameraFor(map, latitude, longitude, bearing, tilt, zoom), animated = false)
    }

    @OptIn(ExperimentalForeignApi::class)
    public actual suspend fun animateToBounds(
        points: List<KrossCoordinate>,
        paddingDp: Float,
        durationMillis: Int,
    ) {
        val map = mapView ?: return
        val (width, height) = map.bounds.useContents { size.width to size.height }
        val screen = UIScreen.mainScreen.bounds.useContents { size.width to size.height }
        val (center, zoom) = fitBounds(
            points = points,
            viewWidth = width.takeIf { it > 0.0 } ?: screen.first,
            viewHeight = height.takeIf { it > 0.0 } ?: screen.second,
            padding = paddingDp.toDouble()
        ) ?: return
        cameraFollow = false
        this.tilt = 0f
        animateCamera(center.latitude, center.longitude, 0f, 0f, zoom, durationMillis)
    }

    internal fun attach(map: MKMapView) {
        mapView = map
        applyStart(map, position)
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun applyStart(map: MKMapView, start: KrossCameraPosition) {
        // Zoom depends on the map's height; before the first layout it is only estimated.
        pendingStart = if (map.bounds.useContents { size.height } > 0.0) null else start
        map.setCamera(
            cameraFor(
                map,
                start.target.latitude,
                start.target.longitude,
                start.bearing,
                start.tilt,
                start.zoom
            ),
            animated = false
        )
    }

    internal fun detach() {
        pendingStart = null
        mapView = null
    }

    /** Called by the map delegate whenever the visible region changes. */
    @OptIn(ExperimentalForeignApi::class)
    internal fun updateFromMap(map: MKMapView) {
        pendingStart?.let { start ->
            if (map.bounds.useContents { size.height } > 0.0) {
                applyStart(map, start)
                return
            }
        }
        val camera = map.camera
        val (latitude, longitude) = camera.centerCoordinate.useContents { latitude to longitude }
        currentPosition = KrossCameraPosition(
            target = KrossCoordinate(latitude, longitude),
            zoom = cameraDistanceToZoom(camera.centerCoordinateDistance, latitude, viewHeight(map)),
            bearing = normalizeBearing(camera.heading.toFloat()),
            tilt = camera.pitch.toFloat()
        )
    }

    internal fun setMoving(moving: Boolean) {
        this.moving = moving
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun cameraFor(
        map: MKMapView,
        latitude: Double?,
        longitude: Double?,
        bearing: Float?,
        tilt: Float?,
        zoom: Float?,
    ): MKMapCamera {
        val current = map.camera
        val (currentLat, currentLng) =
            current.centerCoordinate.useContents { this.latitude to this.longitude }
        val targetLat = latitude ?: currentLat
        val targetLng = longitude ?: currentLng
        return MKMapCamera.cameraLookingAtCenterCoordinate(
            centerCoordinate = CLLocationCoordinate2DMake(targetLat, targetLng),
            fromDistance = zoom?.let { zoomToCameraDistance(it, targetLat, viewHeight(map)) }
                ?: current.centerCoordinateDistance,
            pitch = tilt?.toDouble() ?: current.pitch,
            heading = bearing?.toDouble() ?: current.heading
        )
    }
}

/** Map height in points; before the first layout, the screen height is a close stand-in. */
@OptIn(ExperimentalForeignApi::class)
internal fun viewHeight(map: MKMapView): Double =
    map.bounds.useContents { size.height }.takeIf { it > 0.0 }
        ?: UIScreen.mainScreen.bounds.useContents { size.height }

@Composable
public actual fun rememberKrossCameraPositionState(
    latitude: Double,
    longitude: Double,
    zoom: Float,
    tilt: Float,
    bearing: Float,
    cameraFollow: Boolean
): KrossCameraPositionState = remember {
    KrossCameraPositionState(
        initialLatitude = latitude,
        initialLongitude = longitude,
        initialZoom = zoom,
        initialBearing = bearing,
        initialTilt = tilt,
    ).apply {
        this.cameraFollow = cameraFollow
    }
}
