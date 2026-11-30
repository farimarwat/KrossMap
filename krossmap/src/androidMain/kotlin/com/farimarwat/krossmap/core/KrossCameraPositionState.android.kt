package com.farimarwat.krossmap.core

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.farimarwat.krossmap.model.KrossCameraPosition
import com.farimarwat.krossmap.model.KrossCoordinate
import com.farimarwat.krossmap.utils.fitBounds
import com.google.android.gms.maps.CameraUpdate
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.rememberCameraPositionState

public actual class KrossCameraPositionState internal constructor(
    internal val googleCameraPositionState: CameraPositionState
) {

    public actual var tilt: Float by mutableStateOf(0f)
    public actual var cameraFollow: Boolean by mutableStateOf(true)

    public actual val position: KrossCameraPosition
        get() = googleCameraPositionState.position.let { p ->
            KrossCameraPosition(
                target = KrossCoordinate(p.target.latitude, p.target.longitude),
                zoom = p.zoom,
                bearing = p.bearing,
                tilt = p.tilt
            )
        }

    public actual val isMoving: Boolean
        get() = googleCameraPositionState.isMoving

    /** Size of the map on screen, set by KrossMap; used to fit bounds. */
    internal var viewSize: DpSize by mutableStateOf(DpSize.Zero)

    public actual suspend fun animateCamera(
        latitude: Double?,
        longitude: Double?,
        bearing: Float?,
        tilt: Float?,
        zoom: Float?,
        durationMillis: Int
    ) {
        val update = cameraUpdate(latitude, longitude, bearing, tilt, zoom)
        if (durationMillis > 0) {
            googleCameraPositionState.animate(update, durationMillis)
        } else {
            googleCameraPositionState.move(update)
        }
    }

    public actual fun moveCamera(
        latitude: Double?,
        longitude: Double?,
        bearing: Float?,
        tilt: Float?,
        zoom: Float?,
    ) {
        googleCameraPositionState.move(cameraUpdate(latitude, longitude, bearing, tilt, zoom))
    }

    public actual suspend fun animateToBounds(
        points: List<KrossCoordinate>,
        paddingDp: Float,
        durationMillis: Int,
    ) {
        val size = viewSize.takeIf { it.width > 0.dp && it.height > 0.dp } ?: screenSize()
        val (center, zoom) = fitBounds(
            points = points,
            viewWidth = size.width.value.toDouble(),
            viewHeight = size.height.value.toDouble(),
            padding = paddingDp.toDouble()
        ) ?: return
        cameraFollow = false
        this.tilt = 0f
        animateCamera(center.latitude, center.longitude, 0f, 0f, zoom, durationMillis)
    }

    private fun cameraUpdate(
        latitude: Double?,
        longitude: Double?,
        bearing: Float?,
        tilt: Float?,
        zoom: Float?,
    ): CameraUpdate {
        val current = googleCameraPositionState.position
        return CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(
                    LatLng(
                        latitude ?: current.target.latitude,
                        longitude ?: current.target.longitude
                    )
                )
                .zoom(zoom ?: current.zoom)
                .bearing(bearing ?: current.bearing)
                .tilt(tilt ?: current.tilt)
                .build()
        )
    }

    private fun screenSize(): DpSize {
        val metrics = Resources.getSystem().displayMetrics
        return DpSize((metrics.widthPixels / metrics.density).dp, (metrics.heightPixels / metrics.density).dp)
    }
}

@Composable
public actual fun rememberKrossCameraPositionState(
    latitude: Double,
    longitude: Double,
    zoom: Float,
    tilt: Float,
    bearing: Float,
    cameraFollow: Boolean
): KrossCameraPositionState {
    val googleCameraPositionState = rememberCameraPositionState {
        position = CameraPosition.builder()
            .target(LatLng(latitude, longitude))
            .zoom(zoom)
            .tilt(tilt)
            .bearing(bearing)
            .build()
    }
    return remember {
        KrossCameraPositionState(googleCameraPositionState).apply {
            this.tilt = tilt
            this.cameraFollow = cameraFollow
        }
    }
}
