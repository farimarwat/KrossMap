package com.farimarwat.krossmap.core

import com.farimarwat.krossmap.model.KrossCoordinate
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ObjCAction
import platform.CoreGraphics.CGPoint
import platform.Foundation.NSSelectorFromString
import platform.MapKit.MKAnnotationView
import platform.MapKit.MKMapView
import platform.UIKit.UIControl
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerDelegateProtocol
import platform.UIKit.UIGestureRecognizerStateBegan
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UILongPressGestureRecognizer
import platform.UIKit.UITapGestureRecognizer
import platform.UIKit.UIView
import platform.darwin.NSObject

/**
 * Map tap and long-press recognition for [KrossMap] on iOS. Taps on markers and on the map's
 * buttons are ignored, and a double-tap still zooms the map instead of counting as a tap.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class MapGestures : NSObject(), UIGestureRecognizerDelegateProtocol {

    var onTap: ((KrossCoordinate) -> Unit)? = null
    var onLongPress: ((KrossCoordinate) -> Unit)? = null

    /** Offered every tap first; returns true if a clickable shape took it. */
    var onShapeTap: ((CValue<CGPoint>) -> Boolean)? = null

    private var mapView: MKMapView? = null

    private val tap by lazy {
        UITapGestureRecognizer(target = this, action = NSSelectorFromString("handleTap:")).also {
            it.cancelsTouchesInView = false
            it.delegate = this
        }
    }

    private val longPress by lazy {
        UILongPressGestureRecognizer(target = this, action = NSSelectorFromString("handleLongPress:")).also {
            it.cancelsTouchesInView = false
            it.delegate = this
        }
    }

    fun attach(map: MKMapView) {
        mapView = map
        map.addGestureRecognizer(tap)
        map.addGestureRecognizer(longPress)
        // Let MapKit's own double-tap (zoom in) win over a single tap.
        val mapRecognizers = map.subviews.flatMap { (it as UIView).gestureRecognizers.orEmpty() }
        mapRecognizers
            .filterIsInstance<UITapGestureRecognizer>()
            .filter { it.numberOfTapsRequired > 1uL }
            .forEach { tap.requireGestureRecognizerToFail(it) }
    }

    fun detach() {
        mapView?.removeGestureRecognizer(tap)
        mapView?.removeGestureRecognizer(longPress)
        mapView = null
    }

    @ObjCAction
    fun handleTap(sender: UITapGestureRecognizer) {
        if (sender.state != UIGestureRecognizerStateEnded) return
        val map = mapView ?: return
        val point = sender.locationInView(map)
        if (hitsMarkerOrControl(map.hitTest(point, withEvent = null))) return
        if (onShapeTap?.invoke(point) == true) return
        coordinateFor(sender)?.let { onTap?.invoke(it) }
    }

    @ObjCAction
    fun handleLongPress(sender: UILongPressGestureRecognizer) {
        if (sender.state != UIGestureRecognizerStateBegan) return
        coordinateFor(sender)?.let { onLongPress?.invoke(it) }
    }

    // Recognize alongside MapKit's pan, pinch and rotate.
    override fun gestureRecognizer(
        gestureRecognizer: UIGestureRecognizer,
        shouldRecognizeSimultaneouslyWithGestureRecognizer: UIGestureRecognizer
    ): Boolean = true

    private fun coordinateFor(recognizer: UIGestureRecognizer): KrossCoordinate? {
        val map = mapView ?: return null
        val point = recognizer.locationInView(map)
        if (hitsMarkerOrControl(map.hitTest(point, withEvent = null))) return null
        return map.convertPoint(point, toCoordinateFromView = map).toKross()
    }

    private fun hitsMarkerOrControl(view: UIView?): Boolean {
        var current = view
        while (current != null) {
            if (current is MKAnnotationView || current is UIControl) return true
            current = current.superview
        }
        return false
    }
}
