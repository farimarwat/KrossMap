package com.farimarwat.krossmap.model

/**
 * Represents a geographical coordinate with optional bearing (direction).
 *
 * @property latitude The latitude component of the coordinate, in degrees.
 * @property longitude The longitude component of the coordinate, in degrees.
 * @property bearing The direction the object at this coordinate is facing, in degrees clockwise
 * from north. Markers rotate to this direction. Default is 0f.
 */
public data class KrossCoordinate(
    val latitude: Double,
    val longitude: Double,
    val bearing: Float = 0f
)
