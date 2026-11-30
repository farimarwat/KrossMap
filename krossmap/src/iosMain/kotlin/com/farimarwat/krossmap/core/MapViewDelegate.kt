package com.farimarwat.krossmap.core

import androidx.compose.runtime.withFrameMillis
import com.farimarwat.krossmap.model.KrossCameraPosition
import com.farimarwat.krossmap.model.KrossCoordinate
import com.farimarwat.krossmap.utils.distanceMeters
import com.farimarwat.krossmap.utils.distanceToSegment
import com.farimarwat.krossmap.utils.interpolateCoordinate
import com.farimarwat.krossmap.utils.pointInPolygon
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import platform.CoreGraphics.CGPoint
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreLocation.CLLocationCoordinate2D
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.Foundation.NSData
import platform.Foundation.NSNumber
import platform.Foundation.create
import platform.MapKit.MKAnnotationProtocol
import platform.MapKit.MKAnnotationView
import platform.MapKit.MKCircle
import platform.MapKit.MKCircleRenderer
import platform.MapKit.MKMapView
import platform.MapKit.MKMapViewDelegateProtocol
import platform.MapKit.MKOverlayProtocol
import platform.MapKit.MKOverlayRenderer
import platform.MapKit.MKPointAnnotation
import platform.MapKit.MKPolygon
import platform.MapKit.MKPolygonRenderer
import platform.MapKit.MKPolyline
import platform.MapKit.MKPolylineRenderer
import platform.MapKit.addOverlay
import platform.MapKit.removeOverlay
import platform.QuartzCore.CATransform3DConcat
import platform.QuartzCore.CATransform3DMakeRotation
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIColor
import platform.UIKit.UIFont
import platform.UIKit.UIFontWeightSemibold
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerStateBegan
import platform.UIKit.UIGestureRecognizerStateChanged
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UIImage
import platform.UIKit.UIImageView
import platform.UIKit.UILabel
import platform.UIKit.UIView
import platform.UIKit.UIViewContentMode
import platform.darwin.NSObject
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

private const val LABEL_GAP = 2.0
private const val LABEL_MAX_WIDTH = 160.0
private const val LABEL_PADDING_H = 6.0
private const val LABEL_PADDING_V = 2.0

/** Minimum distance, in points, within which a tap counts as hitting a thin line. */
private const val LINE_TAP_TOLERANCE = 12.0

/**
 * Owns everything KrossMap puts on the MKMapView: keeps annotations and overlays in step with
 * the declared content (matched by id), animates moving markers, renders them, and reports
 * camera, marker and shape events.
 */
@OptIn(ExperimentalForeignApi::class)
internal class MapViewDelegate : NSObject(), MKMapViewDelegateProtocol {

    private var mapView: MKMapView? = null
    private var cameraState: KrossCameraPositionState? = null
    var onCameraIdle: ((KrossCameraPosition) -> Unit)? = null

    private val markers = mutableMapOf<String, MarkerNode>()
    private val annotations = mutableMapOf<String, MKPointAnnotation>()
    private val images = mutableMapOf<String, UIImage>()
    private val iconViews = mutableMapOf<String, UIImageView>()
    private val animations = mutableMapOf<String, Job>()

    private val shapes = mutableMapOf<String, ShapeNode>()
    private val overlays = mutableMapOf<String, MKOverlayProtocol>()
    private var overlayOrder: List<String> = emptyList()

    fun attach(map: MKMapView, camera: KrossCameraPositionState) {
        mapView = map
        cameraState = camera
    }

    fun detach() {
        animations.values.forEach { it.cancel() }
        animations.clear()
        mapView?.let { map ->
            annotations.values.forEach { map.removeAnnotation(it) }
            overlays.values.forEach { map.removeOverlay(it) }
        }
        markers.clear(); annotations.clear(); images.clear(); iconViews.clear()
        shapes.clear(); overlays.clear(); overlayOrder = emptyList()
        mapView = null
        cameraState = null
    }

    // region Camera

    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, regionWillChangeAnimated: Boolean) {
        val camera = cameraState ?: return
        camera.setMoving(true)
        // Panning, pinching or rotating the map by hand ends following.
        if (isUserGesture(mapView)) camera.cameraFollow = false
    }

    override fun mapViewDidChangeVisibleRegion(mapView: MKMapView) {
        cameraState?.updateFromMap(mapView)
        // Heading or pitch may have changed: keep markers pointing the right way on the ground.
        iconViews.forEach { (id, iconView) ->
            markers[id]?.let { applyTransform(iconView, it.rotation, mapView) }
        }
    }

    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, regionDidChangeAnimated: Boolean) {
        val camera = cameraState ?: return
        camera.updateFromMap(mapView)
        camera.setMoving(false)
        onCameraIdle?.invoke(camera.position)
    }

    private fun isUserGesture(map: MKMapView): Boolean {
        val content = map.subviews.firstOrNull() as? UIView ?: return false
        return content.gestureRecognizers.orEmpty().any { recognizer ->
            val state = (recognizer as UIGestureRecognizer).state
            state == UIGestureRecognizerStateBegan ||
                state == UIGestureRecognizerStateChanged ||
                state == UIGestureRecognizerStateEnded
        }
    }

    // endregion

    // region Markers

    /** [scope] must carry a frame clock (a LaunchedEffect scope does) for the animations. */
    fun syncMarkers(newMarkers: Collection<MarkerNode>, scope: CoroutineScope) {
        val map = mapView ?: return
        val newIds = newMarkers.mapTo(HashSet()) { it.id }

        (markers.keys - newIds).forEach { id ->
            animations.remove(id)?.cancel()
            annotations.remove(id)?.let { map.removeAnnotation(it) }
            markers.remove(id)
            images.remove(id)
            iconViews.remove(id)
        }

        newMarkers.forEach { marker ->
            val previous = markers[marker.id]
            markers[marker.id] = marker

            if (previous == null) {
                val annotation = MKPointAnnotation().apply {
                    setCoordinate(marker.position.toCL())
                    setTitle(marker.title.ifEmpty { null })
                }
                annotations[marker.id] = annotation
                map.addAnnotation(annotation)
                return@forEach
            }

            val annotation = annotations[marker.id] ?: return@forEach

            if (previous.title != marker.title ||
                !previous.image.contentEquals(marker.image) ||
                previous.iconSize != marker.iconSize
            ) {
                // The look changed: rebuild the view (re-adding asks MapKit for a new one).
                images.remove(marker.id)
                iconViews.remove(marker.id)
                annotation.setTitle(marker.title.ifEmpty { null })
                map.removeAnnotation(annotation)
                map.addAnnotation(annotation)
            }
            if (previous.position.latitude != marker.position.latitude ||
                previous.position.longitude != marker.position.longitude
            ) {
                moveMarker(marker, annotation, scope)
            }
            map.viewForAnnotation(annotation)?.zPriority = marker.zIndex
            iconViews[marker.id]?.let { applyTransform(it, marker.rotation, map) }
        }
    }

    private fun moveMarker(marker: MarkerNode, annotation: MKPointAnnotation, scope: CoroutineScope) {
        // A new target replaces the running animation, starting from where the marker is now.
        animations.remove(marker.id)?.cancel()
        val target = marker.position
        if (marker.animationMillis <= 0) {
            annotation.setCoordinate(target.toCL())
            return
        }
        val duration = marker.animationMillis.toDouble()
        animations[marker.id] = scope.launch {
            val start = annotation.coordinate().toKross()
            val startTime = withFrameMillis { it }
            while (true) {
                val elapsed = withFrameMillis { it } - startTime
                val fraction = min(1.0, elapsed / duration)
                annotation.setCoordinate(interpolateCoordinate(start, target, fraction).toCL())
                if (fraction >= 1.0) break
            }
            animations.remove(marker.id)
        }
    }

    override fun mapView(mapView: MKMapView, viewForAnnotation: MKAnnotationProtocol): MKAnnotationView? {
        val id = idFor(viewForAnnotation) ?: return null
        val marker = markers[id] ?: return null
        // No icon: MapKit's standard marker, which shows the title under itself natively.
        val image = imageFor(marker) ?: return null
        return markerView(viewForAnnotation, marker, image, mapView).also { it.zPriority = marker.zIndex }
    }

    /**
     * The icon, centered on the coordinate and rotated to the marker's rotation, with the title
     * in a pill underneath that never rotates. Same layout as on Android.
     */
    private fun markerView(
        annotation: MKAnnotationProtocol,
        marker: MarkerNode,
        image: UIImage,
        map: MKMapView,
    ): MKAnnotationView {
        val iconSize = marker.iconSize
        val label = marker.title.takeIf { it.isNotEmpty() }?.let { titleLabel(it) }
        val labelSize = label?.bounds?.useContents { size.width to size.height } ?: (0.0 to 0.0)

        val width = max(iconSize, labelSize.first)
        val height = iconSize + if (label != null) LABEL_GAP + labelSize.second else 0.0

        val view = MKAnnotationView(annotation, reuseIdentifier = null)
        view.setFrame(CGRectMake(0.0, 0.0, width, height))
        view.canShowCallout = false
        // Put the icon's center, not the view's, on the coordinate.
        view.centerOffset = CGPointMake(0.0, height / 2 - iconSize / 2)

        val iconView = UIImageView(image).apply {
            setFrame(CGRectMake((width - iconSize) / 2, 0.0, iconSize, iconSize))
            contentMode = UIViewContentMode.UIViewContentModeScaleAspectFit
        }
        view.addSubview(iconView)
        iconViews[marker.id] = iconView
        applyTransform(iconView, marker.rotation, map)

        label?.let {
            it.setFrame(CGRectMake((width - labelSize.first) / 2, iconSize + LABEL_GAP, labelSize.first, labelSize.second))
            view.addSubview(it)
        }
        return view
    }

    private fun titleLabel(title: String): UILabel = UILabel().apply {
        text = title
        font = UIFont.systemFontOfSize(12.0, weight = UIFontWeightSemibold)
        textColor = UIColor.colorWithRed(0.11, green = 0.11, blue = 0.12, alpha = 1.0)
        textAlignment = NSTextAlignmentCenter
        backgroundColor = UIColor.whiteColor.colorWithAlphaComponent(0.92)
        layer.cornerRadius = 6.0
        layer.masksToBounds = true
        val fitted = sizeThatFits(CGSizeMake(LABEL_MAX_WIDTH, 100.0))
        val (textWidth, textHeight) = fitted.useContents { width to height }
        setFrame(
            CGRectMake(
                0.0, 0.0,
                min(LABEL_MAX_WIDTH, textWidth + 2 * LABEL_PADDING_H),
                textHeight + 2 * LABEL_PADDING_V
            )
        )
    }

    override fun mapView(mapView: MKMapView, didSelectAnnotationView: MKAnnotationView) {
        val annotation = didSelectAnnotationView.annotation ?: return
        val marker = idFor(annotation)?.let { markers[it] } ?: return
        marker.onClick?.invoke()
        // Markers show their titles already; don't leave them selected (it blocks the next tap).
        mapView.deselectAnnotation(annotation, animated = false)
    }

    private fun applyTransform(iconView: UIView, rotation: Float, map: MKMapView) {
        // Annotation views are drawn in screen space, so subtract the map's own heading.
        val rotationDegrees = rotation - map.camera.heading
        val spin = CATransform3DMakeRotation(rotationDegrees * PI / 180.0, 0.0, 0.0, 1.0)
        val pitch = CATransform3DMakeRotation(-map.camera.pitch * 1.5 * PI / 180.0, 1.0, 0.0, 0.0)
        iconView.layer.transform = CATransform3DConcat(spin, pitch)
    }

    private fun idFor(annotation: MKAnnotationProtocol): String? =
        annotations.entries.firstOrNull { it.value == annotation }?.key

    @OptIn(BetaInteropApi::class)
    private fun imageFor(marker: MarkerNode): UIImage? {
        images[marker.id]?.let { return it }
        val data = marker.image ?: return null
        if (data.isEmpty()) return null
        val nsData = data.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = data.size.toULong())
        }
        return UIImage.imageWithData(nsData)?.also { images[marker.id] = it }
    }

    // endregion

    // region Shapes

    fun syncShapes(newShapes: Collection<ShapeNode>) {
        val map = mapView ?: return
        val newIds = newShapes.mapTo(HashSet()) { it.id }

        (shapes.keys - newIds).forEach { id ->
            overlays.remove(id)?.let { map.removeOverlay(it) }
            shapes.remove(id)
        }

        var orderChanged = false
        newShapes.forEach { shape ->
            val previous = shapes[shape.id]
            shapes[shape.id] = shape
            if (previous != null && previous.geometry == shape.geometry) {
                if (previous.zIndex != shape.zIndex) orderChanged = true
                return@forEach
            }
            // New or changed: (re)create the overlay, since MapKit overlays are immutable.
            overlays.remove(shape.id)?.let { map.removeOverlay(it) }
            overlays[shape.id] = shape.geometry.toOverlay()
            orderChanged = true
        }

        // MapKit draws overlays in the order they were added: re-add when the order changes.
        val desired = shapes.values.sortedWith(compareBy({ it.zIndex }, { it.order })).map { it.id }
        if (orderChanged || desired != overlayOrder) {
            desired.forEach { id -> overlays[id]?.let { map.removeOverlay(it) } }
            desired.forEach { id -> overlays[id]?.let { map.addOverlay(it) } }
            overlayOrder = desired
        }
    }

    override fun mapView(mapView: MKMapView, rendererForOverlay: MKOverlayProtocol): MKOverlayRenderer {
        val id = overlays.entries.firstOrNull { it.value == rendererForOverlay }?.key
        val geometry = id?.let { shapes[it] }?.geometry ?: return MKOverlayRenderer(rendererForOverlay)
        // Dp and UIKit points are the same unit, so widths pass straight through.
        return when {
            geometry is ShapeGeometry.Line && rendererForOverlay is MKPolyline ->
                MKPolylineRenderer(rendererForOverlay).apply {
                    strokeColor = geometry.color.toUIColor()
                    lineWidth = geometry.width
                    geometry.dash?.let { lineDashPattern = listOf(NSNumber(it), NSNumber(it)) }
                }

            geometry is ShapeGeometry.Area && rendererForOverlay is MKPolygon ->
                MKPolygonRenderer(rendererForOverlay).apply {
                    fillColor = geometry.fill.toUIColor()
                    strokeColor = geometry.stroke.toUIColor()
                    lineWidth = geometry.strokeWidth
                }

            geometry is ShapeGeometry.Round && rendererForOverlay is MKCircle ->
                MKCircleRenderer(rendererForOverlay).apply {
                    fillColor = geometry.fill.toUIColor()
                    strokeColor = geometry.stroke.toUIColor()
                    lineWidth = geometry.strokeWidth
                }

            else -> MKOverlayRenderer(rendererForOverlay)
        }
    }

    /**
     * Handles a map tap at [point] if it lands on a clickable shape (topmost first).
     * MapKit overlays don't report taps, so this tests the geometry directly.
     */
    fun handleShapeTap(point: CValue<CGPoint>): Boolean {
        val map = mapView ?: return false
        val coordinate = map.convertPoint(point, toCoordinateFromView = map).toKross()
        val (tapX, tapY) = point.useContents { x to y }
        val hit = shapes.values
            .filter { it.onClick != null }
            .sortedWith(compareByDescending<ShapeNode> { it.zIndex }.thenByDescending { it.order })
            .firstOrNull { shape ->
                when (val g = shape.geometry) {
                    is ShapeGeometry.Round -> distanceMeters(g.center, coordinate) <= g.radiusMeters
                    is ShapeGeometry.Area ->
                        pointInPolygon(coordinate, g.points) && g.holes.none { pointInPolygon(coordinate, it) }
                    is ShapeGeometry.Line -> {
                        val tolerance = max(g.width / 2, LINE_TAP_TOLERANCE)
                        val screen = g.points.map { p ->
                            map.convertCoordinate(p.toCL(), toPointToView = map).useContents { x to y }
                        }
                        screen.zipWithNext().any { (a, b) ->
                            distanceToSegment(tapX, tapY, a.first, a.second, b.first, b.second) <= tolerance
                        }
                    }
                }
            } ?: return false
        hit.onClick?.invoke()
        return true
    }

    // endregion
}

@OptIn(ExperimentalForeignApi::class)
private fun ShapeGeometry.toOverlay(): MKOverlayProtocol = when (this) {
    is ShapeGeometry.Line -> withCoordinates(points) { coords, count ->
        MKPolyline.polylineWithCoordinates(coords, count)
    }
    is ShapeGeometry.Area -> {
        val interiors = holes.filter { it.size >= 3 }.map { hole ->
            withCoordinates(hole) { coords, count -> MKPolygon.polygonWithCoordinates(coords, count) }
        }
        withCoordinates(points) { coords, count ->
            MKPolygon.polygonWithCoordinates(coords, count, interiorPolygons = interiors)
        }
    }
    is ShapeGeometry.Round -> MKCircle.circleWithCenterCoordinate(center.toCL(), radius = radiusMeters)
}

@OptIn(ExperimentalForeignApi::class)
private fun <T> withCoordinates(
    points: List<KrossCoordinate>,
    block: (kotlinx.cinterop.CPointer<CLLocationCoordinate2D>, ULong) -> T
): T = memScoped {
    val coords = allocArray<CLLocationCoordinate2D>(points.size.coerceAtLeast(1))
    points.forEachIndexed { index, point ->
        coords[index].latitude = point.latitude
        coords[index].longitude = point.longitude
    }
    block(coords, points.size.toULong())
}

@OptIn(ExperimentalForeignApi::class)
internal fun KrossCoordinate.toCL(): CValue<CLLocationCoordinate2D> =
    CLLocationCoordinate2DMake(latitude, longitude)

@OptIn(ExperimentalForeignApi::class)
internal fun CValue<CLLocationCoordinate2D>.toKross(): KrossCoordinate =
    useContents { KrossCoordinate(latitude, longitude) }
