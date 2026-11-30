package com.farimarwat.krossmap.core

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.farimarwat.krossmap.model.KrossCameraPosition
import com.farimarwat.krossmap.model.KrossCoordinate
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings

@Composable
public actual fun KrossMap(
    modifier: Modifier,
    cameraPositionState: KrossCameraPositionState,
    properties: KrossMapProperties,
    locationState: KrossLocationState?,
    controls: List<KrossMapControl>,
    contentPadding: PaddingValues,
    onMapClick: ((KrossCoordinate) -> Unit)?,
    onMapLongClick: ((KrossCoordinate) -> Unit)?,
    onCameraIdle: ((KrossCameraPosition) -> Unit)?,
    content: @Composable KrossMapScope.() -> Unit,
) {
    val location = locationState ?: rememberKrossLocationState()
    KrossCameraEffects(location, cameraPositionState)
    val controlSpecs = rememberControlSpecs(controls, location, cameraPositionState)

    val googleCamera = cameraPositionState.googleCameraPositionState
    val density = LocalDensity.current
    val currentOnCameraIdle by rememberUpdatedState(onCameraIdle)

    // Dragging the map ends following. Keyed on the reason too: a drag that interrupts a
    // running follow animation changes the reason without the camera ever stopping.
    val moving = googleCamera.isMoving
    val moveReason = googleCamera.cameraMoveStartedReason
    LaunchedEffect(moving, moveReason) {
        if (moving && moveReason == CameraMoveStartedReason.GESTURE) {
            cameraPositionState.cameraFollow = false
        }
    }
    LaunchedEffect(moving) {
        if (!moving) currentOnCameraIdle?.invoke(cameraPositionState.position)
    }

    val dark = when (properties.colorScheme) {
        KrossMapColorScheme.System -> isSystemInDarkTheme()
        KrossMapColorScheme.Light -> false
        KrossMapColorScheme.Dark -> true
    }
    val mapStyle = remember(properties.androidMapStyleJson, dark, properties.showPointOfInterest) {
        mapStyle(properties.androidMapStyleJson, dark, properties.showPointOfInterest)
    }

    Box(
        modifier = modifier.onSizeChanged { size ->
            cameraPositionState.viewSize = with(density) {
                DpSize(size.width.toDp(), size.height.toDp())
            }
        }
    ) {
        GoogleMap(
            modifier = Modifier.matchParentSize(),
            cameraPositionState = googleCamera,
            contentPadding = contentPadding,
            properties = MapProperties(
                isTrafficEnabled = properties.showTraffic,
                isBuildingEnabled = properties.showBuildings,
                // Enabling the location layer without permission throws.
                isMyLocationEnabled = properties.showMyLocation && location.hasPermission,
                mapType = properties.mapType.toGoogle(),
                mapStyleOptions = mapStyle,
                minZoomPreference = properties.minZoom ?: 3f,
                maxZoomPreference = properties.maxZoom ?: 21f,
            ),
            uiSettings = MapUiSettings(
                zoomControlsEnabled = false,
                myLocationButtonEnabled = false,
                compassEnabled = properties.showCompass,
                rotationGesturesEnabled = properties.enableRotationGesture,
                tiltGesturesEnabled = properties.enableTiltGesture,
                scrollGesturesEnabled = properties.enableScrollGesture
            ),
            onMapClick = onMapClick?.let { callback -> { latLng -> callback(latLng.toKross()) } },
            onMapLongClick = onMapLongClick?.let { callback -> { latLng -> callback(latLng.toKross()) } },
        ) {
            CompositionLocalProvider(LocalGoogleCamera provides googleCamera) {
                KrossMapScopeInstance.content()
            }
        }

        KrossMapControls(
            controlSpecs,
            Modifier
                .align(Alignment.BottomEnd)
                .padding(contentPadding)
                .padding(16.dp)
        )
    }
}

/** Combines the custom style, or the built-in dark and no-POI styles, into one Google style. */
private fun mapStyle(customJson: String?, dark: Boolean, showPointOfInterest: Boolean): MapStyleOptions? {
    if (customJson != null) return MapStyleOptions(customJson)
    val rules = buildList {
        if (dark) add(DARK_STYLE_RULES)
        if (!showPointOfInterest) add(HIDE_POI_STYLE_RULES)
    }
    return if (rules.isEmpty()) null else MapStyleOptions(rules.joinToString(",", "[", "]"))
}

private fun KrossMapType.toGoogle(): MapType = when (this) {
    KrossMapType.Normal -> MapType.NORMAL
    KrossMapType.Satellite -> MapType.SATELLITE
    KrossMapType.Hybrid -> MapType.HYBRID
    KrossMapType.Terrain -> MapType.TERRAIN
}

private fun LatLng.toKross(): KrossCoordinate = KrossCoordinate(latitude, longitude)

/** Hides points of interest; Google Maps has no simpler switch for it. */
private const val HIDE_POI_STYLE_RULES =
    """{"featureType":"poi","stylers":[{"visibility":"off"}]},""" +
        """{"featureType":"transit","elementType":"labels.icon","stylers":[{"visibility":"off"}]}"""

/** A dark map in the style of Google's "Night" theme. */
private const val DARK_STYLE_RULES =
    """{"elementType":"geometry","stylers":[{"color":"#242f3e"}]},""" +
        """{"elementType":"labels.text.stroke","stylers":[{"color":"#242f3e"}]},""" +
        """{"elementType":"labels.text.fill","stylers":[{"color":"#746855"}]},""" +
        """{"featureType":"administrative.locality","elementType":"labels.text.fill","stylers":[{"color":"#d59563"}]},""" +
        """{"featureType":"poi","elementType":"labels.text.fill","stylers":[{"color":"#d59563"}]},""" +
        """{"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#263c3f"}]},""" +
        """{"featureType":"poi.park","elementType":"labels.text.fill","stylers":[{"color":"#6b9a76"}]},""" +
        """{"featureType":"road","elementType":"geometry","stylers":[{"color":"#38414e"}]},""" +
        """{"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#212a37"}]},""" +
        """{"featureType":"road","elementType":"labels.text.fill","stylers":[{"color":"#9ca5b3"}]},""" +
        """{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#746855"}]},""" +
        """{"featureType":"road.highway","elementType":"geometry.stroke","stylers":[{"color":"#1f2835"}]},""" +
        """{"featureType":"road.highway","elementType":"labels.text.fill","stylers":[{"color":"#f3d19c"}]},""" +
        """{"featureType":"transit","elementType":"geometry","stylers":[{"color":"#2f3948"}]},""" +
        """{"featureType":"transit.station","elementType":"labels.text.fill","stylers":[{"color":"#d59563"}]},""" +
        """{"featureType":"water","elementType":"geometry","stylers":[{"color":"#17263c"}]},""" +
        """{"featureType":"water","elementType":"labels.text.fill","stylers":[{"color":"#515c6d"}]},""" +
        """{"featureType":"water","elementType":"labels.text.stroke","stylers":[{"color":"#17263c"}]}"""
