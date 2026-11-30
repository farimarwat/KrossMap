package com.farimarwat.krossmap.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.farimarwat.krossmap.model.KrossCoordinate
import com.farimarwat.krossmap.model.randomId
import kotlinx.cinterop.ExperimentalForeignApi
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.UIKit.UIScreen
import kotlin.math.ceil

/** What one Marker asks the map to show. */
internal class MarkerNode(
    val id: String,
    val order: Long,
    val position: KrossCoordinate,
    val rotation: Float,
    val title: String,
    /** Encoded image, or null for MapKit's standard marker. */
    val image: ByteArray?,
    val iconSize: Double,
    val zIndex: Float,
    val animationMillis: Int,
    val onClick: (() -> Boolean)?,
)

/** The look of a shape; equal geometry means the overlay can stay as it is. */
internal sealed class ShapeGeometry {
    data class Line(val points: List<KrossCoordinate>, val color: Color, val width: Double, val dash: Double?) :
        ShapeGeometry()

    data class Area(
        val points: List<KrossCoordinate>,
        val holes: List<List<KrossCoordinate>>,
        val fill: Color,
        val stroke: Color,
        val strokeWidth: Double,
    ) : ShapeGeometry()

    data class Round(
        val center: KrossCoordinate,
        val radiusMeters: Double,
        val fill: Color,
        val stroke: Color,
        val strokeWidth: Double,
    ) : ShapeGeometry()
}

internal class ShapeNode(
    val id: String,
    val order: Long,
    val zIndex: Float,
    val geometry: ShapeGeometry,
    val onClick: (() -> Unit)?,
)

/** Everything the content of one KrossMap currently declares. */
internal class MapContentRegistry {
    val markers = mutableStateMapOf<String, MarkerNode>()
    val shapes = mutableStateMapOf<String, ShapeNode>()
    private var nextOrder = 0L

    /** Declaration order, so equal zIndex keeps the order the content was written in. */
    fun newOrder(): Long = nextOrder++
}

internal val LocalMapRegistry = staticCompositionLocalOf<MapContentRegistry?> { null }

/** Registers a node while it is in the composition; [node] is re-read on every recomposition. */
@Composable
private fun <T> RegisterNode(map: MutableMap<String, T>, node: (id: String, order: Long) -> T) {
    val registry = LocalMapRegistry.current ?: return
    val id = remember { randomId() }
    val order = remember { registry.newOrder() }
    SideEffect { map[id] = node(id, order) }
    DisposableEffect(id) { onDispose { map.remove(id) } }
}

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
    val registry = LocalMapRegistry.current ?: return
    val image = rememberIconBytes(icon, iconSize)
    val position = state.position
    RegisterNode(registry.markers) { id, order ->
        MarkerNode(
            id = id,
            order = order,
            position = position,
            rotation = rotation,
            title = title,
            image = image,
            iconSize = iconSize.value.toDouble(),
            zIndex = zIndex,
            animationMillis = animationMillis,
            onClick = onClick,
        )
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
    val registry = LocalMapRegistry.current ?: return
    RegisterNode(registry.shapes) { id, order ->
        // Dp and UIKit points are the same unit.
        ShapeNode(
            id, order, zIndex,
            ShapeGeometry.Line(points, color, width.value.toDouble(), dashLength?.value?.toDouble()),
            onClick
        )
    }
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
    val registry = LocalMapRegistry.current ?: return
    RegisterNode(registry.shapes) { id, order ->
        ShapeNode(
            id, order, zIndex,
            ShapeGeometry.Area(points, holes, fillColor, strokeColor, strokeWidth.value.toDouble()),
            onClick
        )
    }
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
    val registry = LocalMapRegistry.current ?: return
    RegisterNode(registry.shapes) { id, order ->
        ShapeNode(
            id, order, zIndex,
            ShapeGeometry.Round(center, radiusMeters, fillColor, strokeColor, strokeWidth.value.toDouble()),
            onClick
        )
    }
}

/**
 * The icon as PNG bytes for UIImage. Bitmaps, vectors and painters are drawn at the screen's
 * scale so they stay sharp; the result is remembered until the icon or its size changes.
 */
@OptIn(ExperimentalForeignApi::class)
@Composable
private fun rememberIconBytes(icon: KrossMarkerIcon?, iconSize: Dp): ByteArray? {
    val vectorPainter = (icon as? KrossMarkerIcon.Vector)?.let { rememberVectorPainter(it.image) }
    val key: Any? = when (icon) {
        null -> null
        is KrossMarkerIcon.Bytes -> icon.data
        is KrossMarkerIcon.Bitmap -> icon.image
        is KrossMarkerIcon.Vector -> icon.image to icon.tint
        is KrossMarkerIcon.Image -> icon.painter
    }
    return remember(key, iconSize) {
        when (icon) {
            null -> null
            is KrossMarkerIcon.Bytes -> icon.data
            is KrossMarkerIcon.Bitmap -> icon.image.encodePng()
            is KrossMarkerIcon.Vector -> vectorPainter?.let {
                renderPainter(it, iconSize, icon.tint.takeIf { tint -> tint != Color.Unspecified })
            }
            is KrossMarkerIcon.Image -> renderPainter(icon.painter, iconSize, null)
        }
    }
}

private fun renderPainter(painter: Painter, size: Dp, tint: Color?): ByteArray? {
    val scale = UIScreen.mainScreen.scale.toFloat()
    val pixels = ceil(size.value * scale).toInt().coerceAtLeast(1)
    val bitmap = ImageBitmap(pixels, pixels)
    CanvasDrawScope().draw(
        Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(pixels.toFloat(), pixels.toFloat())
    ) {
        with(painter) { draw(this@draw.size, colorFilter = tint?.let { ColorFilter.tint(it) }) }
    }
    return bitmap.encodePng()
}

private fun ImageBitmap.encodePng(): ByteArray? =
    Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes
