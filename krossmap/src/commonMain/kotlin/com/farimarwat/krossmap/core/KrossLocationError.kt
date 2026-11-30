package com.farimarwat.krossmap.core

/**
 * A problem that stops [KrossMapState] from delivering locations.
 */
public sealed class KrossLocationError {

    /** Location permission was not granted (on iOS this also covers Location Services being off). */
    public data object PermissionDenied : KrossLocationError()

    /** Location is turned off in the device settings (Android). */
    public data object ServicesDisabled : KrossLocationError()

    /** The platform reported another failure. */
    public data class Failed(val message: String) : KrossLocationError()
}
