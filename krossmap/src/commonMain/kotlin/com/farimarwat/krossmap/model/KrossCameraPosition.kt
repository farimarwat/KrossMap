package com.farimarwat.krossmap.model

/**
 * Where the map camera is and how it looks at the map. The same values mean the same view on
 * Android and iOS.
 *
 * @property target The coordinate at the center of the map.
 * @property zoom Google Maps zoom level (0 = whole world, about 21 = building level).
 * @property bearing Direction the camera faces, in degrees clockwise from north.
 * @property tilt Camera angle from straight down, in degrees (0 = flat 2D view).
 */
public data class KrossCameraPosition(
    val target: KrossCoordinate,
    val zoom: Float,
    val bearing: Float,
    val tilt: Float,
)
