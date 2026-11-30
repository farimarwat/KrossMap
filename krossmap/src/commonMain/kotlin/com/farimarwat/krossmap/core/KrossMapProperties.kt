package com.farimarwat.krossmap.core


/**
 * Represents customizable map display and interaction properties.
 *
 * Changes take effect immediately on both platforms.
 *
 * @property showTraffic Whether to display real-time traffic data. Default is false.
 * @property showCompass Whether to show the compass on the map UI.
 * @property showBuildings Whether to render 3D buildings on the map (if supported).
 * @property showPointOfInterest Whether to show points of interest (shops, schools, ...).
 * @property enableRotationGesture Whether map rotation via gestures is allowed.
 * @property enableTiltGesture Whether tilt gestures are enabled.
 * @property enableScrollGesture Whether scroll/pan gestures are enabled.
 * @property mapType The kind of map to show. Default is [KrossMapType.Normal].
 * @property minZoom The lowest zoom level the user can reach (Google Maps zoom levels), or null for no limit.
 * @property maxZoom The highest zoom level the user can reach (Google Maps zoom levels), or null for no limit.
 * @property showMyLocation Show the platform's own location dot (Google's blue dot on Android,
 * MapKit's on iOS). Needs location permission; it appears once permission is granted.
 * @property colorScheme Light or dark map. Default follows the system.
 * @property androidMapStyleJson A Google Maps style (JSON from the Maps styling wizard). Replaces
 * the built-in dark style and the [showPointOfInterest] style on Android. Ignored on iOS.
 * @property iosPointOfInterestCategories On iOS, show only these point-of-interest categories,
 * given as MapKit category names such as "MKPOICategoryRestaurant". Null shows all
 * (subject to [showPointOfInterest]). Ignored on Android.
 */
public data class KrossMapProperties(
    val showTraffic: Boolean = false,
    val showCompass: Boolean = true,
    val showBuildings: Boolean = true,
    val showPointOfInterest: Boolean = true,
    val enableRotationGesture: Boolean = true,
    val enableTiltGesture: Boolean = true,
    val enableScrollGesture: Boolean = true,
    val mapType: KrossMapType = KrossMapType.Normal,
    val minZoom: Float? = null,
    val maxZoom: Float? = null,
    val showMyLocation: Boolean = false,
    val colorScheme: KrossMapColorScheme = KrossMapColorScheme.System,
    val androidMapStyleJson: String? = null,
    val iosPointOfInterestCategories: Set<String>? = null,
)
