package com.farimarwat.krossmap.model

import androidx.compose.ui.graphics.Color

/**
 * Represents a polyline on the map, made up of multiple connected coordinates.
 *
 * @property points A list of [KrossCoordinate] representing the path of the polyline.
 * @property title An optional title or label associated with the polyline. Default is an empty string.
 * @property color The color of the polyline used for rendering on the map.
 * @property width The width (thickness) of the polyline in **dp**. It looks the same on Android and iOS.
 * @property id A stable identifier for the polyline. Adding a polyline with an id that is already
 * on the map replaces it. Defaults to [title] when that is not empty, otherwise a random id.
 */
public data class KrossPolyLine(
    val points: List<KrossCoordinate>,
    val title: String = "",
    val color: Color,
    val width: Float,
    val id: String = title.ifEmpty { randomId() }
)
