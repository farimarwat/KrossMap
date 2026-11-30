package com.farimarwat.krossmap.utils

import com.farimarwat.krossmap.model.KrossCoordinate
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private const val EARTH_RADIUS_METERS = 6_371_008.8

internal fun Double.toRadians(): Double = this * (PI / 180.0)
internal fun Double.toDegrees(): Double = this * (180.0 / PI)

/** Normalizes any angle in degrees to the range [0, 360). */
internal fun normalizeBearing(degrees: Float): Float {
    val result = degrees % 360f
    return if (result < 0f) result + 360f else result
}

/**
 * Calculates the initial bearing (forward azimuth) from [start] to [end].
 *
 * @return The bearing in degrees clockwise from true north, in the range [0, 360).
 */
public fun calculateBearing(start: KrossCoordinate, end: KrossCoordinate): Float {
    val lat1 = start.latitude.toRadians()
    val lat2 = end.latitude.toRadians()
    val dLon = (end.longitude - start.longitude).toRadians()

    val y = sin(dLon) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
    return normalizeBearing(atan2(y, x).toDegrees().toFloat())
}

/** Great-circle distance between two coordinates, in meters (haversine formula). */
internal fun distanceMeters(start: KrossCoordinate, end: KrossCoordinate): Double {
    val lat1 = start.latitude.toRadians()
    val lat2 = end.latitude.toRadians()
    val dLat = lat2 - lat1
    val dLon = (end.longitude - start.longitude).toRadians()

    val a = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
    return 2 * EARTH_RADIUS_METERS * asin(min(1.0, sqrt(a)))
}

/**
 * Linearly interpolates between two coordinates. Longitude takes the shortest way round,
 * so a marker crossing the 180° meridian does not sweep across the whole map.
 */
internal fun interpolateCoordinate(
    from: KrossCoordinate,
    to: KrossCoordinate,
    fraction: Double
): KrossCoordinate {
    var dLon = to.longitude - from.longitude
    if (dLon > 180) dLon -= 360
    if (dLon < -180) dLon += 360

    var longitude = from.longitude + dLon * fraction
    if (longitude > 180) longitude -= 360
    if (longitude < -180) longitude += 360

    return KrossCoordinate(
        latitude = from.latitude + (to.latitude - from.latitude) * fraction,
        longitude = longitude,
        bearing = to.bearing
    )
}

/**
 * Converts a Google-Maps style zoom level into a camera distance (meters) for MapKit, so the
 * same zoom value shows the same area on both platforms.
 *
 * Uses Web Mercator ground resolution at [latitude] and the camera's vertical field of view.
 */
internal fun zoomToCameraDistance(zoom: Float, latitude: Double, viewHeightPoints: Double): Double {
    val metersPerPoint = 156_543.033_92 * cos(latitude.toRadians()) / 2.0.pow(zoom.toDouble())
    val visibleHeightMeters = metersPerPoint * viewHeightPoints
    return (visibleHeightMeters / 2.0) / tan((MAPKIT_VERTICAL_FOV_DEGREES / 2.0).toRadians())
}

/** Inverse of [zoomToCameraDistance]: the Google-Maps style zoom level for a MapKit camera distance. */
internal fun cameraDistanceToZoom(distance: Double, latitude: Double, viewHeightPoints: Double): Float {
    val visibleHeightMeters = 2.0 * distance * tan((MAPKIT_VERTICAL_FOV_DEGREES / 2.0).toRadians())
    val metersPerPoint = visibleHeightMeters / viewHeightPoints
    return log2(156_543.033_92 * cos(latitude.toRadians()) / metersPerPoint).toFloat()
}

/** Highest zoom [fitBounds] will choose, so a tiny area does not zoom in absurdly far. */
internal const val MAX_FIT_ZOOM = 20f

/**
 * Finds the center and zoom (Google Maps zoom levels, Web Mercator) that fit all [points] in a
 * view of [viewWidth] x [viewHeight] (dp/points) with [padding] on every side, north up.
 *
 * @return The center and zoom, or null if [points] is empty.
 */
internal fun fitBounds(
    points: List<KrossCoordinate>,
    viewWidth: Double,
    viewHeight: Double,
    padding: Double,
): Pair<KrossCoordinate, Float>? {
    if (points.isEmpty()) return null

    // World coordinates at zoom 0: the whole world is 256 x 256 units.
    fun worldX(longitude: Double) = (longitude + 180.0) / 360.0 * 256.0
    fun worldY(latitude: Double): Double {
        val clamped = latitude.coerceIn(-85.05112878, 85.05112878).toRadians()
        return (1.0 - ln(tan(PI / 4 + clamped / 2)) / PI) / 2.0 * 256.0
    }
    fun latitudeAt(worldY: Double): Double =
        (2 * atan(exp(PI * (1.0 - 2.0 * worldY / 256.0))) - PI / 2).toDegrees()

    val minX = points.minOf { worldX(it.longitude) }
    val maxX = points.maxOf { worldX(it.longitude) }
    val minY = points.minOf { worldY(it.latitude) }
    val maxY = points.maxOf { worldY(it.latitude) }

    val usableWidth = max(1.0, viewWidth - 2 * padding)
    val usableHeight = max(1.0, viewHeight - 2 * padding)
    val spanX = maxX - minX
    val spanY = maxY - minY

    val zoom = if (spanX <= 0.0 && spanY <= 0.0) {
        MAX_FIT_ZOOM
    } else {
        val zoomX = if (spanX > 0) log2(usableWidth / spanX) else Double.MAX_VALUE
        val zoomY = if (spanY > 0) log2(usableHeight / spanY) else Double.MAX_VALUE
        min(zoomX, zoomY).toFloat().coerceIn(0f, MAX_FIT_ZOOM)
    }

    val center = KrossCoordinate(
        latitude = latitudeAt((minY + maxY) / 2),
        longitude = ((minX + maxX) / 2) / 256.0 * 360.0 - 180.0
    )
    return center to zoom
}

/** Approximate vertical field of view of the MapKit camera. */
internal const val MAPKIT_VERTICAL_FOV_DEGREES = 30.0

/**
 * Produces a stable heading from a stream of location fixes.
 *
 * Prefers the device's own course when it is moving fast enough for that to be reliable.
 * Otherwise the heading is only recomputed once the device has moved at least
 * [minMovementMeters], so GPS jitter while standing still does not spin the marker.
 */
internal class HeadingTracker(
    private val minMovementMeters: Double = 3.0,
    private val minSpeedForCourse: Double = 1.0
) {
    private var anchor: KrossCoordinate? = null
    private var heading: Float = 0f

    /**
     * @param deviceCourse The platform-reported course in degrees, or null if unavailable.
     * @param speedMetersPerSecond The platform-reported speed, or null if unavailable.
     */
    fun update(
        latitude: Double,
        longitude: Double,
        deviceCourse: Float?,
        speedMetersPerSecond: Double?
    ): Float {
        val current = KrossCoordinate(latitude, longitude)
        val previous = anchor

        if (deviceCourse != null && (speedMetersPerSecond ?: 0.0) >= minSpeedForCourse) {
            heading = normalizeBearing(deviceCourse)
            anchor = current
        } else if (previous == null) {
            anchor = current
        } else if (distanceMeters(previous, current) >= minMovementMeters) {
            heading = calculateBearing(previous, current)
            anchor = current
        }
        return heading
    }

    fun reset() {
        anchor = null
        heading = 0f
    }
}

/**
 * Whether [point] is inside the polygon [ring] (ray casting on latitude/longitude; fine for
 * shapes that do not cross the 180° meridian or a pole).
 */
internal fun pointInPolygon(point: KrossCoordinate, ring: List<KrossCoordinate>): Boolean {
    if (ring.size < 3) return false
    var inside = false
    var j = ring.lastIndex
    for (i in ring.indices) {
        val a = ring[i]
        val b = ring[j]
        val crosses = (a.latitude > point.latitude) != (b.latitude > point.latitude)
        if (crosses) {
            val longitudeAtCrossing =
                (b.longitude - a.longitude) * (point.latitude - a.latitude) / (b.latitude - a.latitude) + a.longitude
            if (point.longitude < longitudeAtCrossing) inside = !inside
        }
        j = i
    }
    return inside
}

/** Distance from point (px, py) to the segment (ax, ay)–(bx, by), in the same units. */
internal fun distanceToSegment(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
    val dx = bx - ax
    val dy = by - ay
    val lengthSquared = dx * dx + dy * dy
    val t = if (lengthSquared == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / lengthSquared).coerceIn(0.0, 1.0)
    val cx = ax + t * dx
    val cy = ay + t * dy
    return sqrt((px - cx) * (px - cx) + (py - cy) * (py - cy))
}
