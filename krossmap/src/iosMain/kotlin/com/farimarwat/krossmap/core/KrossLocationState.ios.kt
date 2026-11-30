package com.farimarwat.krossmap.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.farimarwat.krossmap.model.KrossCoordinate
import com.farimarwat.krossmap.utils.HeadingTracker
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLErrorDenied
import platform.CoreLocation.kCLErrorLocationUnknown
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSError
import platform.darwin.NSObject

private const val DISTANCE_FILTER_METERS = 3.0

public actual class KrossLocationState internal constructor() {
    private var location: KrossCoordinate? by mutableStateOf(null)
    public actual val currentLocation: KrossCoordinate? get() = location

    private var currentError: KrossLocationError? by mutableStateOf(null)
    public actual val locationError: KrossLocationError? get() = currentError

    private var updating: Boolean by mutableStateOf(false)
    public actual val isUpdating: Boolean get() = updating

    private var permission: Boolean by mutableStateOf(false)
    public actual val hasPermission: Boolean get() = permission

    internal actual var onFix: ((KrossCoordinate) -> Unit)? = null

    private val headingTracker = HeadingTracker()
    private val session = LocationSession(::startPlatformUpdates, ::stopPlatformUpdates)

    private val locationManager = CLLocationManager().apply {
        desiredAccuracy = kCLLocationAccuracyBest
        distanceFilter = DISTANCE_FILTER_METERS
    }

    // CLLocationManager holds its delegate weakly, so the state keeps it alive.
    @OptIn(ExperimentalForeignApi::class)
    private val locationManagerDelegate: CLLocationManagerDelegateProtocol =
        object : NSObject(), CLLocationManagerDelegateProtocol {
            override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
                val location = (didUpdateLocations.lastOrNull() as? CLLocation) ?: return
                onLocation(location)
            }

            override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
                when (didFailWithError.code) {
                    // Temporary: Core Location keeps trying.
                    kCLErrorLocationUnknown -> Unit
                    kCLErrorDenied -> currentError = KrossLocationError.PermissionDenied
                    else -> currentError =
                        KrossLocationError.Failed(didFailWithError.localizedDescription)
                }
            }

            override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
                refreshPermission()
                // Only react if the app actually asked for location.
                if (session.isRunning) startPlatformUpdates()
            }
        }

    init {
        locationManager.delegate = locationManagerDelegate
        refreshPermission()
    }

    public actual fun requestCurrentLocation() {
        session.requestSingle()
    }

    public actual fun startUpdates() {
        updating = true
        session.startContinuous()
    }

    public actual fun stopUpdates() {
        updating = false
        session.stopAll()
    }

    internal actual fun pauseUpdates() {
        session.pause()
    }

    internal actual fun resumeUpdates() {
        session.resume()
    }

    internal actual fun refreshPermission() {
        permission = when (locationManager.authorizationStatus) {
            kCLAuthorizationStatusAuthorizedWhenInUse, kCLAuthorizationStatusAuthorizedAlways -> true
            else -> false
        }
    }

    internal actual fun release() {
        updating = false
        session.stopAll()
        onFix = null
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun onLocation(location: CLLocation) {
        val (latitude, longitude) = location.coordinate.useContents { latitude to longitude }
        val bearing = headingTracker.update(
            latitude = latitude,
            longitude = longitude,
            // Negative course or speed means "unknown".
            deviceCourse = location.course.takeIf { it >= 0.0 }?.toFloat(),
            speedMetersPerSecond = location.speed.takeIf { it >= 0.0 }
        )
        val newCoordinates = KrossCoordinate(latitude, longitude, bearing)
        currentError = null
        this.location = newCoordinates
        onFix?.invoke(newCoordinates)
        session.onFix()
    }

    private fun startPlatformUpdates() {
        refreshPermission()
        when (locationManager.authorizationStatus) {
            kCLAuthorizationStatusAuthorizedWhenInUse, kCLAuthorizationStatusAuthorizedAlways ->
                locationManager.startUpdatingLocation()

            kCLAuthorizationStatusNotDetermined ->
                // Updates start from locationManagerDidChangeAuthorization once the user answers.
                locationManager.requestWhenInUseAuthorization()

            kCLAuthorizationStatusDenied, kCLAuthorizationStatusRestricted ->
                currentError = KrossLocationError.PermissionDenied

            else -> Unit
        }
    }

    private fun stopPlatformUpdates() {
        locationManager.stopUpdatingLocation()
    }
}

@Composable
public actual fun rememberKrossLocationState(): KrossLocationState {
    val state = remember { KrossLocationState() }
    KrossLocationLifecycleEffect(state)
    return state
}
