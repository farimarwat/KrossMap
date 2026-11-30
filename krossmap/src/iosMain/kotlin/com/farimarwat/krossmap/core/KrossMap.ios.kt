package com.farimarwat.krossmap.core

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.viewinterop.UIKitView
import com.farimarwat.krossmap.model.KrossCameraPosition
import com.farimarwat.krossmap.model.KrossCoordinate
import com.farimarwat.krossmap.utils.zoomToCameraDistance
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.launch
import platform.MapKit.MKMapCameraZoomDefault
import platform.MapKit.MKMapCameraZoomRange
import platform.MapKit.MKMapTypeHybrid
import platform.MapKit.MKMapTypeSatellite
import platform.MapKit.MKMapTypeStandard
import platform.MapKit.MKMapView
import platform.MapKit.MKPointOfInterestFilter
import platform.UIKit.UIColor
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.UIUserInterfaceStyle

/** MapKit's own inset for its logo, legal link and compass. */
private const val BASE_MARGIN = 8.0

@OptIn(ExperimentalForeignApi::class)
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
    val registry = remember { MapContentRegistry() }
    val mapDelegate = remember { MapViewDelegate() }
    val nativeControls = remember { NativeMapControls() }
    val gestures = remember { MapGestures() }
    val mapView = remember { MKMapView().apply { delegate = mapDelegate } }

    DisposableEffect(mapView) {
        mapDelegate.attach(mapView, cameraPositionState)
        cameraPositionState.attach(mapView)
        nativeControls.attach(mapView)
        gestures.attach(mapView)
        gestures.onShapeTap = mapDelegate::handleShapeTap
        onDispose {
            gestures.detach()
            nativeControls.detach()
            mapDelegate.detach()
            cameraPositionState.detach()
        }
    }

    // Event callbacks always call the latest lambdas.
    SideEffect {
        mapDelegate.onCameraIdle = onCameraIdle
        gestures.onTap = onMapClick
        gestures.onLongPress = onMapLongClick
    }

    val dark = when (properties.colorScheme) {
        KrossMapColorScheme.System -> isSystemInDarkTheme()
        KrossMapColorScheme.Light -> false
        KrossMapColorScheme.Dark -> true
    }
    val showMyLocation = properties.showMyLocation && location.hasPermission

    LaunchedEffect(mapView, properties, dark, showMyLocation) {
        mapView.apply {
            showsTraffic = properties.showTraffic
            showsBuildings = properties.showBuildings
            showsCompass = properties.showCompass
            showsUserLocation = showMyLocation
            rotateEnabled = properties.enableRotationGesture
            pitchEnabled = properties.enableTiltGesture
            scrollEnabled = properties.enableScrollGesture
            mapType = when (properties.mapType) {
                KrossMapType.Satellite -> MKMapTypeSatellite
                KrossMapType.Hybrid -> MKMapTypeHybrid
                KrossMapType.Normal, KrossMapType.Terrain -> MKMapTypeStandard
            }
            overrideUserInterfaceStyle = if (properties.colorScheme == KrossMapColorScheme.System) {
                UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
            } else if (dark) {
                UIUserInterfaceStyle.UIUserInterfaceStyleDark
            } else {
                UIUserInterfaceStyle.UIUserInterfaceStyleLight
            }
            val categories = properties.iosPointOfInterestCategories
            pointOfInterestFilter = when {
                !properties.showPointOfInterest -> MKPointOfInterestFilter.filterExcludingAllCategories
                categories != null -> MKPointOfInterestFilter(includingCategories = categories.toList())
                else -> null
            }
        }
        // MapKit limits zoom by camera distance; convert at the current latitude.
        val latitude = cameraPositionState.position.target.latitude
        val height = viewHeight(mapView)
        mapView.setCameraZoomRange(
            MKMapCameraZoomRange(
                minCenterCoordinateDistance = properties.maxZoom
                    ?.let { zoomToCameraDistance(it, latitude, height) } ?: MKMapCameraZoomDefault,
                maxCenterCoordinateDistance = properties.minZoom
                    ?.let { zoomToCameraDistance(it, latitude, height) } ?: MKMapCameraZoomDefault,
            ),
            animated = false
        )
    }

    // contentPadding moves MapKit's logo, legal link and compass, and the native controls.
    val layoutDirection = LocalLayoutDirection.current
    LaunchedEffect(mapView, contentPadding, layoutDirection) {
        val ltr = layoutDirection == LayoutDirection.Ltr
        val start = contentPadding.calculateStartPadding(layoutDirection)
        val end = contentPadding.calculateEndPadding(layoutDirection)
        mapView.layoutMargins = UIEdgeInsetsMake(
            top = BASE_MARGIN + contentPadding.calculateTopPadding().value,
            left = BASE_MARGIN + (if (ltr) start else end).value,
            bottom = BASE_MARGIN + contentPadding.calculateBottomPadding().value,
            right = BASE_MARGIN + (if (ltr) end else start).value,
        )
    }

    // Keep MapKit in step with the declared content: add, update, animate and remove.
    LaunchedEffect(mapView, registry) {
        launch {
            snapshotFlow { registry.markers.values.toList() }
                .collect { markers -> mapDelegate.syncMarkers(markers, this@LaunchedEffect) }
        }
        launch {
            snapshotFlow { registry.shapes.values.toList() }
                .collect { shapes -> mapDelegate.syncShapes(shapes) }
        }
    }

    KrossCameraEffects(location, cameraPositionState)

    val controlSpecs = rememberControlSpecs(controls, location, cameraPositionState)
    SideEffect { nativeControls.update(controlSpecs) }

    Box(modifier = modifier) {
        UIKitView(
            factory = { mapView },
            modifier = Modifier.matchParentSize()
        )
        // Content draws nothing in Compose: each item registers itself for the map.
        CompositionLocalProvider(LocalMapRegistry provides registry) {
            KrossMapScopeInstance.content()
        }
    }
}

internal fun Color.toUIColor(): UIColor =
    UIColor.colorWithRed(red.toDouble(), green.toDouble(), blue.toDouble(), alpha.toDouble())
