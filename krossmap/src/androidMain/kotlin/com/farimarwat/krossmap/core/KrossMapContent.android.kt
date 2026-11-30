package com.farimarwat.krossmap.core

import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.farimarwat.krossmap.model.KrossCoordinate
import com.farimarwat.krossmap.utils.interpolateCoordinate
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Circle as GoogleCircle
import com.google.maps.android.compose.Marker as GoogleMarker
import com.google.maps.android.compose.Polygon as GooglePolygon
import com.google.maps.android.compose.Polyline as GooglePolyline

/** The Google camera of the enclosing KrossMap, for marker rotation. */
internal val LocalGoogleCamera = staticCompositionLocalOf<CameraPositionState?> { null }

@Composable
public actual fun KrossMapScope.Marker(
    state: KrossMarkerState,
    title: String,
    icon: KrossMarkerIcon?,
    iconSize: Dp,
    rotation: Float,
    zIndex: Float,
    animationMillis: Int,
    onClick: (() -> Boolean)?,
) {
    val camera = LocalGoogleCamera.current
    val target = state.position
    // The icon and its label are separate map markers, so the label never rotates with the
    // icon. They share one position; one MarkerState each, for the life of the marker.
    val iconState = remember { MarkerState(position = target.toLatLng()) }
    val labelState = remember { MarkerState(position = target.toLatLng()) }

    LaunchedEffect(target.latitude, target.longitude) {
        val start = iconState.position.let { KrossCoordinate(it.latitude, it.longitude) }
        if (start.latitude == target.latitude && start.longitude == target.longitude) {
            return@LaunchedEffect
        }
        if (animationMillis <= 0) {
            iconState.position = target.toLatLng()
            labelState.position = target.toLatLng()
            return@LaunchedEffect
        }
        animate(0f, 1f, animationSpec = tween(animationMillis, easing = LinearEasing)) { value, _ ->
            val position = interpolateCoordinate(start, target, value.toDouble()).toLatLng()
            iconState.position = position
            labelState.position = position
        }
    }

    val handleClick: (com.google.android.gms.maps.model.Marker) -> Boolean =
        { onClick?.invoke() ?: false }

    if (icon != null) {
        // A flat marker rotates relative to north; an upright one relative to the screen,
        // so subtract the camera bearing to keep it pointing the same way on the ground.
        val flat = (camera?.position?.tilt ?: 0f) > 0f
        val screenRotation = if (flat) rotation else rotation - (camera?.position?.bearing ?: 0f)
        MarkerComposable(
            icon, iconSize,
            state = iconState,
            anchor = Offset(0.5f, 0.5f),
            flat = flat,
            rotation = screenRotation,
            zIndex = zIndex,
            onClick = handleClick
        ) {
            MarkerIconImage(icon, title, Modifier.size(iconSize))
        }
    } else {
        // No icon: the standard Google Maps pin, its tip on the coordinate.
        GoogleMarker(state = iconState, zIndex = zIndex, onClick = handleClick)
    }

    if (title.isNotEmpty()) {
        MarkerComposable(
            title, icon != null, iconSize,
            state = labelState,
            // The label's top edge sits on the coordinate; its own spacer clears the icon.
            anchor = Offset(0.5f, 0f),
            zIndex = zIndex + 0.5f,
            onClick = handleClick
        ) {
            MarkerLabel(title = title, iconSize = if (icon != null) iconSize else null)
        }
    }
}

@Composable
private fun MarkerIconImage(icon: KrossMarkerIcon, description: String, modifier: Modifier) {
    when (icon) {
        is KrossMarkerIcon.Bytes -> {
            val bitmap = remember(icon) {
                BitmapFactory.decodeByteArray(icon.data, 0, icon.data.size)?.asImageBitmap()
            }
            bitmap?.let { Image(bitmap = it, contentDescription = description, modifier = modifier) }
        }
        is KrossMarkerIcon.Bitmap ->
            Image(bitmap = icon.image, contentDescription = description, modifier = modifier)
        is KrossMarkerIcon.Vector ->
            Image(
                imageVector = icon.image,
                contentDescription = description,
                modifier = modifier,
                colorFilter = icon.tint.takeIf { it != Color.Unspecified }?.let { ColorFilter.tint(it) }
            )
        is KrossMarkerIcon.Image ->
            Image(painter = icon.painter, contentDescription = description, modifier = modifier)
    }
}

@Composable
public actual fun KrossMapScope.Polyline(
    points: List<KrossCoordinate>,
    color: Color,
    width: Dp,
    dashLength: Dp?,
    zIndex: Float,
    onClick: (() -> Unit)?,
) {
    val density = LocalDensity.current
    val pattern = dashLength?.let {
        val length = with(density) { it.toPx() }
        listOf(Dash(length), Gap(length))
    }
    GooglePolyline(
        points = points.map { it.toLatLng() },
        color = color,
        width = with(density) { width.toPx() },
        pattern = pattern,
        startCap = RoundCap(),
        endCap = RoundCap(),
        jointType = JointType.ROUND,
        zIndex = zIndex,
        clickable = onClick != null,
        onClick = { onClick?.invoke() }
    )
}

@Composable
public actual fun KrossMapScope.Polygon(
    points: List<KrossCoordinate>,
    fillColor: Color,
    strokeColor: Color,
    strokeWidth: Dp,
    holes: List<List<KrossCoordinate>>,
    zIndex: Float,
    onClick: (() -> Unit)?,
) {
    if (points.size < 3) return
    val density = LocalDensity.current
    GooglePolygon(
        points = points.map { it.toLatLng() },
        holes = holes.map { hole -> hole.map { it.toLatLng() } },
        fillColor = fillColor,
        strokeColor = strokeColor,
        strokeWidth = with(density) { strokeWidth.toPx() },
        strokeJointType = JointType.ROUND,
        zIndex = zIndex,
        clickable = onClick != null,
        onClick = { onClick?.invoke() }
    )
}

@Composable
public actual fun KrossMapScope.Circle(
    center: KrossCoordinate,
    radiusMeters: Double,
    fillColor: Color,
    strokeColor: Color,
    strokeWidth: Dp,
    zIndex: Float,
    onClick: (() -> Unit)?,
) {
    val density = LocalDensity.current
    GoogleCircle(
        center = center.toLatLng(),
        radius = radiusMeters,
        fillColor = fillColor,
        strokeColor = strokeColor,
        strokeWidth = with(density) { strokeWidth.toPx() },
        zIndex = zIndex,
        clickable = onClick != null,
        onClick = { onClick?.invoke() }
    )
}

internal fun KrossCoordinate.toLatLng(): LatLng = LatLng(latitude, longitude)
