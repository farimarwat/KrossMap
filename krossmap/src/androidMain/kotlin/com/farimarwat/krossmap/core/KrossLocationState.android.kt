package com.farimarwat.krossmap.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.location.LocationManagerCompat
import com.farimarwat.krossmap.model.KrossCoordinate
import com.farimarwat.krossmap.utils.HeadingTracker
import com.farimarwat.krossmap.utils.hasPermission
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

private const val UPDATE_INTERVAL_MILLIS = 2000L
private const val FASTEST_INTERVAL_MILLIS = 1000L

public actual class KrossLocationState internal constructor(
    context: Context
) {
    // Application context only: the state may outlive the Activity that created it.
    private val appContext: Context = context.applicationContext

    private var location: KrossCoordinate? by mutableStateOf(null)
    public actual val currentLocation: KrossCoordinate? get() = location

    private var error: KrossLocationError? by mutableStateOf(null)
    public actual val locationError: KrossLocationError? get() = error

    private var updating: Boolean by mutableStateOf(false)
    public actual val isUpdating: Boolean get() = updating

    private var permission: Boolean by mutableStateOf(checkPermission())
    public actual val hasPermission: Boolean get() = permission

    internal actual var onFix: ((KrossCoordinate) -> Unit)? = null

    private val headingTracker = HeadingTracker()
    private val session = LocationSession(::startPlatformUpdates, ::stopPlatformUpdates)

    private val fusedLocationProviderClient: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(appContext)
    }

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(locationResult: LocationResult) {
            val fix = locationResult.lastLocation ?: return
            val bearing = headingTracker.update(
                latitude = fix.latitude,
                longitude = fix.longitude,
                deviceCourse = if (fix.hasBearing()) fix.bearing else null,
                speedMetersPerSecond = if (fix.hasSpeed()) fix.speed.toDouble() else null
            )
            val newLocation = KrossCoordinate(fix.latitude, fix.longitude, bearing)
            error = null
            location = newLocation
            onFix?.invoke(newLocation)
            session.onFix()
        }
    }

    public actual fun startUpdates() {
        updating = true
        session.startContinuous()
    }

    public actual fun stopUpdates() {
        updating = false
        session.stopAll()
    }

    public actual fun requestCurrentLocation() {
        session.requestSingle()
    }

    internal actual fun pauseUpdates() {
        session.pause()
    }

    internal actual fun resumeUpdates() {
        session.resume()
    }

    internal actual fun refreshPermission() {
        permission = checkPermission()
    }

    internal actual fun release() {
        updating = false
        session.stopAll()
        onFix = null
    }

    private fun checkPermission(): Boolean =
        appContext.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) ||
            appContext.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)

    @SuppressLint("MissingPermission") // Checked below.
    private fun startPlatformUpdates() {
        refreshPermission()
        if (!permission) {
            error = KrossLocationError.PermissionDenied
            return
        }

        val locationManager =
            appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (locationManager != null && !LocationManagerCompat.isLocationEnabled(locationManager)) {
            // Keep the request: fused location delivers fixes once location is turned on.
            error = KrossLocationError.ServicesDisabled
        }

        val fine = appContext.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        val priority = if (fine) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val request = LocationRequest.Builder(priority, UPDATE_INTERVAL_MILLIS)
            .setMinUpdateIntervalMillis(FASTEST_INTERVAL_MILLIS)
            .build()

        try {
            fusedLocationProviderClient
                .requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
                .addOnFailureListener { exception ->
                    error = KrossLocationError.Failed(exception.message ?: exception.toString())
                }
        } catch (exception: SecurityException) {
            error = KrossLocationError.PermissionDenied
        }
    }

    private fun stopPlatformUpdates() {
        fusedLocationProviderClient.removeLocationUpdates(locationCallback)
    }
}

@Composable
public actual fun rememberKrossLocationState(): KrossLocationState {
    val context = LocalContext.current
    val state = remember { KrossLocationState(context) }
    KrossLocationLifecycleEffect(state)
    return state
}
