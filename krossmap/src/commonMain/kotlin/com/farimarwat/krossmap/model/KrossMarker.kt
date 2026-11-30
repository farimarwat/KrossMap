package com.farimarwat.krossmap.model

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Represents a marker on the map with a coordinate, optional title, and custom icon.
 *
 * The marker points in the direction of [KrossCoordinate.bearing] of its [coordinate].
 *
 * @property coordinate The geographical position where the marker is placed.
 * @property title An optional title shown with the marker. Default is an empty string.
 * @property icon An optional image icon for the marker, as encoded image bytes (e.g. PNG). Default is null.
 * @property id A stable identifier for the marker. Markers with the same id are treated as the
 * same marker: [com.farimarwat.krossmap.core.KrossMapState.addOrUpdateMarker] updates it in place
 * and animates it to its new position. Defaults to [title] when that is not empty, otherwise a
 * random id. `copy()` keeps the id.
 */
public data class KrossMarker(
    val coordinate: KrossCoordinate,
    val title: String = "",
    val icon: ByteArray? = null,
    val id: String = title.ifEmpty { randomId() }
) {

    /**
     * Checks equality based on id, coordinate, title, and icon content.
     */
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false

        other as KrossMarker

        if (id != other.id) return false
        if (coordinate != other.coordinate) return false
        if (title != other.title) return false
        if (!icon.contentEquals(other.icon)) return false

        return true
    }

    /**
     * Computes hash code using id, coordinate, title, and icon content.
     */
    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + coordinate.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + (icon?.contentHashCode() ?: 0)
        return result
    }
}

@OptIn(ExperimentalUuidApi::class)
internal fun randomId(): String = Uuid.random().toString()
