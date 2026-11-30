package com.farimarwat.krossmap.core

/** The kind of map to show. */
public enum class KrossMapType {
    /** Roads, labels and points of interest. */
    Normal,

    /** Satellite imagery without labels. */
    Satellite,

    /** Satellite imagery with roads and labels. */
    Hybrid,

    /** Terrain and elevation (Android). iOS has no terrain map and shows [Normal]. */
    Terrain,
}
