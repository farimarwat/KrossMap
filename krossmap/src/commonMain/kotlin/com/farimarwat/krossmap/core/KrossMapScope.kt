package com.farimarwat.krossmap.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.farimarwat.krossmap.model.KrossCoordinate

/**
 * The receiver of [KrossMap]'s content. Map content ([Marker], [Polyline], [Polygon], [Circle])
 * can only be declared here: what is in the composition is on the map, and it leaves the map
 * when it leaves the composition.
 */
public interface KrossMapScope

internal object KrossMapScopeInstance : KrossMapScope

/**
 * The position of a [Marker]. Set [position] to move the marker; the move is animated
 * (see the marker's `animationMillis`).
 */
@Stable
public class KrossMarkerState(position: KrossCoordinate) {
    /** Where the marker is. Its bearing is ignored; use the marker's `rotation`. */
    public var position: KrossCoordinate by mutableStateOf(position)
}

/** Remembers a [KrossMarkerState] that starts at [position]. */
@Composable
public fun rememberKrossMarkerState(position: KrossCoordinate): KrossMarkerState =
    remember { KrossMarkerState(position) }

/** The image of a [Marker]. */
public sealed class KrossMarkerIcon {
    /** Encoded image bytes, for example a PNG read from resources. */
    public class Bytes(public val data: ByteArray) : KrossMarkerIcon()

    /** A bitmap. */
    public class Bitmap(public val image: ImageBitmap) : KrossMarkerIcon()

    /** A vector, optionally tinted. */
    public class Vector(
        public val image: ImageVector,
        public val tint: Color = Color.Unspecified,
    ) : KrossMarkerIcon()

    /** Any painter, for example from `painterResource`. */
    public class Image(public val painter: Painter) : KrossMarkerIcon()
}

/**
 * A marker: an icon centered on [state]'s position, with [title] in a label underneath.
 * Without an icon the platform's standard pin is shown.
 *
 * @param state Where the marker is; see [rememberKrossMarkerState].
 * @param title Shown under the marker. Empty for no label.
 * @param icon The marker image, or null for the standard pin.
 * @param iconSize The size of [icon] on screen.
 * @param rotation Direction the icon points, in degrees clockwise from north. It stays correct
 * when the map is rotated or tilted. The label never rotates.
 * @param zIndex Markers with a higher zIndex are drawn on top.
 * @param animationMillis How long a change of position animates. 0 jumps.
 * @param onClick Called when the marker is tapped. Return true if handled, to skip the
 * platform's default reaction (Android centers the camera on the marker).
 */
@Composable
public expect fun KrossMapScope.Marker(
    state: KrossMarkerState,
    title: String = "",
    icon: KrossMarkerIcon? = null,
    iconSize: Dp = 40.dp,
    rotation: Float = 0f,
    zIndex: Float = 0f,
    animationMillis: Int = 1000,
    onClick: (() -> Boolean)? = null,
)

/**
 * A line through [points].
 *
 * @param width Line thickness; looks the same on Android and iOS.
 * @param dashLength If set, the line is dashed with dashes and gaps of this length.
 * @param zIndex Shapes with a higher zIndex are drawn on top.
 * @param onClick Called when the line is tapped.
 */
@Composable
public expect fun KrossMapScope.Polyline(
    points: List<KrossCoordinate>,
    color: Color,
    width: Dp = 6.dp,
    dashLength: Dp? = null,
    zIndex: Float = 0f,
    onClick: (() -> Unit)? = null,
)

/**
 * A filled area bounded by [points], optionally with [holes] cut out of it.
 *
 * @param zIndex Shapes with a higher zIndex are drawn on top.
 * @param onClick Called when the area is tapped.
 */
@Composable
public expect fun KrossMapScope.Polygon(
    points: List<KrossCoordinate>,
    fillColor: Color,
    strokeColor: Color = Color.Transparent,
    strokeWidth: Dp = 2.dp,
    holes: List<List<KrossCoordinate>> = emptyList(),
    zIndex: Float = 0f,
    onClick: (() -> Unit)? = null,
)

/**
 * A circle of [radiusMeters] around [center], measured on the ground.
 *
 * @param zIndex Shapes with a higher zIndex are drawn on top.
 * @param onClick Called when the circle is tapped.
 */
@Composable
public expect fun KrossMapScope.Circle(
    center: KrossCoordinate,
    radiusMeters: Double,
    fillColor: Color,
    strokeColor: Color = Color.Transparent,
    strokeWidth: Dp = 2.dp,
    zIndex: Float = 0f,
    onClick: (() -> Unit)? = null,
)
