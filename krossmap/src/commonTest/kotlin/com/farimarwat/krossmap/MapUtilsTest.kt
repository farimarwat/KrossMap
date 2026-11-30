package com.farimarwat.krossmap

import com.farimarwat.krossmap.core.LocationSession
import com.farimarwat.krossmap.model.KrossCoordinate
import com.farimarwat.krossmap.model.KrossMarker
import com.farimarwat.krossmap.utils.HeadingTracker
import com.farimarwat.krossmap.utils.MAX_FIT_ZOOM
import com.farimarwat.krossmap.utils.calculateBearing
import com.farimarwat.krossmap.utils.cameraDistanceToZoom
import com.farimarwat.krossmap.utils.fitBounds
import com.farimarwat.krossmap.utils.distanceMeters
import com.farimarwat.krossmap.utils.distanceToSegment
import com.farimarwat.krossmap.utils.pointInPolygon
import com.farimarwat.krossmap.utils.interpolateCoordinate
import com.farimarwat.krossmap.utils.normalizeBearing
import com.farimarwat.krossmap.utils.zoomToCameraDistance
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapUtilsTest {

    private fun assertNear(expected: Double, actual: Double, tolerance: Double) =
        assertTrue(abs(expected - actual) <= tolerance, "expected $expected ± $tolerance, was $actual")

    @Test
    fun bearingPointsToCompassDirections() {
        val origin = KrossCoordinate(0.0, 0.0)
        assertNear(0.0, calculateBearing(origin, KrossCoordinate(1.0, 0.0)).toDouble(), 0.01)
        assertNear(90.0, calculateBearing(origin, KrossCoordinate(0.0, 1.0)).toDouble(), 0.01)
        assertNear(180.0, calculateBearing(origin, KrossCoordinate(-1.0, 0.0)).toDouble(), 0.01)
        assertNear(270.0, calculateBearing(origin, KrossCoordinate(0.0, -1.0)).toDouble(), 0.01)
    }

    @Test
    fun bearingIsNormalized() {
        assertEquals(350f, normalizeBearing(-10f))
        assertEquals(10f, normalizeBearing(370f))
    }

    @Test
    fun distanceMatchesKnownValue() {
        // One degree of latitude is about 111.2 km.
        assertNear(111_195.0, distanceMeters(KrossCoordinate(0.0, 0.0), KrossCoordinate(1.0, 0.0)), 50.0)
    }

    @Test
    fun interpolationTakesShortestWayAcrossAntimeridian() {
        val mid = interpolateCoordinate(KrossCoordinate(0.0, 179.0), KrossCoordinate(0.0, -179.0), 0.5)
        assertNear(180.0, abs(mid.longitude), 1e-9)
        val quarter = interpolateCoordinate(KrossCoordinate(0.0, 179.0), KrossCoordinate(0.0, -179.0), 0.25)
        assertNear(179.5, quarter.longitude, 1e-9)
    }

    @Test
    fun zoomDistanceHalvesPerZoomLevel() {
        val z15 = zoomToCameraDistance(15f, 32.6, 800.0)
        val z16 = zoomToCameraDistance(16f, 32.6, 800.0)
        assertNear(2.0, z15 / z16, 1e-9)
        // Same scale as the hand-tuned table it replaces (zoom 17 ≈ 1440 m on a phone).
        assertNear(1440.0, zoomToCameraDistance(17f, 32.6, 760.0), 100.0)
    }

    @Test
    fun headingIgnoresJitterWhileStandingStill() {
        val tracker = HeadingTracker()
        tracker.update(32.0, 70.0, null, null)
        val moved = tracker.update(32.001, 70.0, null, null) // ~111 m north
        assertNear(0.0, moved.toDouble(), 0.5)
        // ~1 m east: too small to trust, heading stays north.
        val jitter = tracker.update(32.001, 70.00001, null, null)
        assertNear(0.0, jitter.toDouble(), 0.5)
    }

    @Test
    fun headingUsesDeviceCourseWhenMoving() {
        val tracker = HeadingTracker()
        assertEquals(123f, tracker.update(32.0, 70.0, 123f, 5.0))
        // Course reported while almost stationary is ignored.
        assertEquals(123f, tracker.update(32.0, 70.0, 300f, 0.1))
    }

    @Test
    fun singleRequestDoesNotStopContinuousUpdates() {
        var running = false
        val session = LocationSession({ running = true }, { running = false })
        session.startContinuous()
        session.requestSingle()
        session.onFix()
        assertTrue(running)
        session.stopAll()
        assertFalse(running)
    }

    @Test
    fun singleRequestStopsAfterFirstFix() {
        var running = false
        val session = LocationSession({ running = true }, { running = false })
        session.requestSingle()
        assertTrue(running)
        session.onFix()
        assertFalse(running)
    }

    @Test
    fun pauseAndResumeRestoreUpdates() {
        var starts = 0
        var running = false
        val session = LocationSession({ starts++; running = true }, { running = false })
        session.pause()
        session.startContinuous()
        assertFalse(running) // asked for while paused: starts on resume
        session.resume()
        assertTrue(running)
        session.pause()
        assertFalse(running)
        session.resume()
        assertTrue(running)
        assertEquals(2, starts)
    }

    @Test
    fun markerIdDefaultsToTitleAndSurvivesCopy() {
        val titled = KrossMarker(KrossCoordinate(1.0, 2.0), title = "Player")
        assertEquals("Player", titled.id)
        assertEquals("Player", titled.copy(coordinate = KrossCoordinate(3.0, 4.0)).id)

        val a = KrossMarker(KrossCoordinate(1.0, 2.0))
        val b = KrossMarker(KrossCoordinate(1.0, 2.0))
        assertNotEquals(a.id, b.id)
        assertEquals(a.id, a.copy(coordinate = KrossCoordinate(5.0, 6.0)).id)
    }

    @Test
    fun zoomAndDistanceAreInverses() {
        for (zoom in listOf(3f, 10f, 15.5f, 19f)) {
            val distance = zoomToCameraDistance(zoom, 32.6, 760.0)
            assertNear(zoom.toDouble(), cameraDistanceToZoom(distance, 32.6, 760.0).toDouble(), 1e-4)
        }
    }

    @Test
    fun fitBoundsCentersAndFitsPoints() {
        // 1° x 1° box at the equator in a 400 x 800 view, 0 padding.
        val (center, zoom) = fitBounds(
            listOf(KrossCoordinate(-0.5, -0.5), KrossCoordinate(0.5, 0.5)),
            viewWidth = 400.0, viewHeight = 800.0, padding = 0.0
        )!!
        assertNear(0.0, center.latitude, 1e-6)
        assertNear(0.0, center.longitude, 1e-6)
        // Width limits: 1° is 256/360 world units at zoom 0, so 400 / (256/360) = 2^zoom.
        assertNear(kotlin.math.log2(400.0 / (256.0 / 360.0)), zoom.toDouble(), 0.01)
    }

    @Test
    fun fitBoundsPaddingZoomsOut() {
        val points = listOf(KrossCoordinate(32.60, 70.90), KrossCoordinate(32.61, 70.93))
        val tight = fitBounds(points, 400.0, 800.0, 0.0)!!.second
        val padded = fitBounds(points, 400.0, 800.0, 48.0)!!.second
        assertTrue(padded < tight)
    }

    @Test
    fun fitBoundsHandlesEdgeCases() {
        assertNull(fitBounds(emptyList(), 400.0, 800.0, 48.0))
        val single = fitBounds(listOf(KrossCoordinate(10.0, 20.0)), 400.0, 800.0, 48.0)!!
        assertEquals(MAX_FIT_ZOOM, single.second)
        assertNear(10.0, single.first.latitude, 1e-6)
        assertNear(20.0, single.first.longitude, 1e-6)
    }

    @Test
    fun pointInPolygonFindsInsideAndOutside() {
        val square = listOf(
            KrossCoordinate(0.0, 0.0), KrossCoordinate(0.0, 1.0),
            KrossCoordinate(1.0, 1.0), KrossCoordinate(1.0, 0.0)
        )
        assertTrue(pointInPolygon(KrossCoordinate(0.5, 0.5), square))
        assertFalse(pointInPolygon(KrossCoordinate(1.5, 0.5), square))
        assertFalse(pointInPolygon(KrossCoordinate(0.5, -0.1), square))
        assertFalse(pointInPolygon(KrossCoordinate(0.5, 0.5), square.take(2)))
    }

    @Test
    fun distanceToSegmentClampsToEnds() {
        assertNear(1.0, distanceToSegment(5.0, 1.0, 0.0, 0.0, 10.0, 0.0), 1e-9) // above the middle
        assertNear(5.0, distanceToSegment(-3.0, 4.0, 0.0, 0.0, 10.0, 0.0), 1e-9) // past the start
        assertNear(5.0, distanceToSegment(3.0, 4.0, 0.0, 0.0, 0.0, 0.0), 1e-9) // zero-length segment
    }
}
