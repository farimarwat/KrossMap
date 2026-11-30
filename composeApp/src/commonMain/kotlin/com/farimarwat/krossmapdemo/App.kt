package com.farimarwat.krossmapdemo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.farimarwat.krossmap.core.Circle
import com.farimarwat.krossmap.core.KrossMap
import com.farimarwat.krossmap.core.KrossMapColorScheme
import com.farimarwat.krossmap.core.KrossMapControl
import com.farimarwat.krossmap.core.KrossMapProperties
import com.farimarwat.krossmap.core.KrossMapType
import com.farimarwat.krossmap.core.KrossMarkerIcon
import com.farimarwat.krossmap.core.Marker
import com.farimarwat.krossmap.core.Polygon
import com.farimarwat.krossmap.core.Polyline
import com.farimarwat.krossmap.core.rememberKrossCameraPositionState
import com.farimarwat.krossmap.core.rememberKrossLocationState
import com.farimarwat.krossmap.core.rememberKrossMarkerState
import com.farimarwat.krossmap.model.KrossCoordinate
import dev.icerock.moko.permissions.DeniedAlwaysException
import dev.icerock.moko.permissions.DeniedException
import dev.icerock.moko.permissions.Permission
import dev.icerock.moko.permissions.RequestCanceledException
import dev.icerock.moko.permissions.compose.BindEffect
import dev.icerock.moko.permissions.compose.rememberPermissionsControllerFactory
import dev.icerock.moko.permissions.location.LOCATION
import kotlinx.coroutines.launch
import krossmapdemo.composeapp.generated.resources.Res
import org.jetbrains.compose.ui.tooling.preview.Preview

private val START = KrossCoordinate(32.60370, 70.92179)

@Composable
@Preview
fun App() {
    MaterialTheme {
        Column(
            modifier = Modifier
                .safeContentPadding()
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            var permissionGranted by remember { mutableStateOf(false) }
            val permissionFactory = rememberPermissionsControllerFactory()
            val permissionController = remember(permissionFactory) {
                permissionFactory.createPermissionsController()
            }
            BindEffect(permissionController)
            LaunchedEffect(Unit) {
                permissionGranted = permissionController.isPermissionGranted(Permission.LOCATION)
                if (!permissionGranted) {
                    try {
                        permissionController.providePermission(Permission.LOCATION)
                        permissionGranted =
                            permissionController.isPermissionGranted(Permission.LOCATION)
                    } catch (ex: DeniedException) {
                        permissionController.openAppSettings()
                    } catch (ex: DeniedAlwaysException) {
                        permissionController.openAppSettings()
                    } catch (ex: RequestCanceledException) {
                        // User dismissed the dialog; the map stays hidden.
                    }
                }
            }

            if (permissionGranted) {
                MapDemo()
            }
        }
    }
}

@Composable
private fun MapDemo() {
    val scope = rememberCoroutineScope()
    val location = rememberKrossLocationState()
    val camera = rememberKrossCameraPositionState(
        latitude = START.latitude,
        longitude = START.longitude,
        zoom = 17f,
    )

    val routePoints = remember {
        Coordinates.coordinates.map { (lon, lat) -> KrossCoordinate(latitude = lat, longitude = lon) }
    }
    val trackerIcon by produceState<ByteArray?>(null) { value = Res.readBytes("drawable/ic_tracker.png") }

    var mapType by remember { mutableStateOf(KrossMapType.Normal) }
    var dark by remember { mutableStateOf(false) }
    val pins = remember { mutableStateListOf<KrossCoordinate>() }
    var lastEvent by remember { mutableStateOf("Tap shapes and markers; long-press to drop a pin") }

    // The player marker follows the device and points where it is heading.
    val player = rememberKrossMarkerState(START)
    LaunchedEffect(location.currentLocation) {
        location.currentLocation?.let { player.position = it }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        KrossMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = camera,
            locationState = location,
            properties = KrossMapProperties(
                mapType = mapType,
                showMyLocation = true,
                colorScheme = if (dark) KrossMapColorScheme.Dark else KrossMapColorScheme.Light,
            ),
            controls = listOf(
                KrossMapControl.Custom(
                    id = "route",
                    iosSymbol = "arrow.up.left.and.arrow.down.right",
                    icon = DemoIcons.FitRoute,
                    contentDescription = "Show whole route",
                    onClick = { scope.launch { camera.animateToBounds(routePoints) } }
                ),
                KrossMapControl.Custom(
                    id = "layers",
                    iosSymbol = "square.3.layers.3d",
                    icon = DemoIcons.Layers,
                    contentDescription = "Change map type",
                    isActive = mapType != KrossMapType.Normal,
                    onClick = {
                        mapType = KrossMapType.entries[(mapType.ordinal + 1) % KrossMapType.entries.size]
                        lastEvent = "Map type: $mapType"
                    }
                ),
                KrossMapControl.Custom(
                    id = "theme",
                    iosSymbol = if (dark) "sun.max.fill" else "moon.fill",
                    icon = DemoIcons.Moon,
                    contentDescription = "Dark map",
                    isActive = dark,
                    onClick = { dark = !dark }
                ),
                KrossMapControl.MyLocation,
                KrossMapControl.Toggle3D,
                KrossMapControl.Follow,
            ),
            onMapClick = { lastEvent = "Map tap ${it.latitude.short()}, ${it.longitude.short()}" },
            onMapLongClick = {
                pins += it
                lastEvent = "Pin dropped (tap it to remove)"
            },
        ) {
            Polygon(
                points = listOf(
                    KrossCoordinate(32.6052, 70.9160), KrossCoordinate(32.6052, 70.9190),
                    KrossCoordinate(32.6030, 70.9190), KrossCoordinate(32.6030, 70.9160),
                ),
                holes = listOf(
                    listOf(
                        KrossCoordinate(32.6045, 70.9170), KrossCoordinate(32.6045, 70.9180),
                        KrossCoordinate(32.6038, 70.9180), KrossCoordinate(32.6038, 70.9170),
                    )
                ),
                fillColor = Color(0x40E53935),
                strokeColor = Color(0xFFE53935),
                onClick = { lastEvent = "Polygon tapped" }
            )
            Circle(
                center = START,
                radiusMeters = 150.0,
                fillColor = Color(0x3343A047),
                strokeColor = Color(0xFF43A047),
                onClick = { lastEvent = "Circle tapped" }
            )
            Polyline(
                points = routePoints,
                color = Color(0xFF1E63E9),
                width = 8.dp,
                onClick = { lastEvent = "Route tapped" }
            )
            Polyline(
                points = listOf(START, KrossCoordinate(32.6060, 70.9220)),
                color = Color(0xFF6D4C41),
                width = 4.dp,
                dashLength = 8.dp,
                onClick = { lastEvent = "Dashed path tapped" }
            )
            Marker(
                state = rememberKrossMarkerState(KrossCoordinate(32.6058, 70.9205)),
                title = "Vector icon",
                icon = KrossMarkerIcon.Vector(DemoIcons.Layers, tint = Color(0xFF6200EE)),
                iconSize = 32.dp,
                onClick = { lastEvent = "Vector marker tapped"; true }
            )
            trackerIcon?.let { bytes ->
                Marker(
                    state = player,
                    title = "Player",
                    icon = KrossMarkerIcon.Bytes(bytes),
                    rotation = location.currentLocation?.bearing ?: 0f,
                    zIndex = 2f,
                    onClick = { lastEvent = "Player tapped"; true }
                )
            }
            pins.forEach { pin ->
                key(pin) {
                    Marker(
                        state = rememberKrossMarkerState(pin),
                        title = "Pin",
                        onClick = {
                            pins -= pin
                            lastEvent = "Pin removed"
                            true
                        }
                    )
                }
            }
        }

        val position = camera.position
        Text(
            text = "$lastEvent\nzoom ${position.zoom.short()} · bearing ${position.bearing.short()}" +
                " · tilt ${position.tilt.short()}${if (camera.isMoving) " · moving" else ""}",
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

private fun Double.short(): String = ((this * 10000).toLong() / 10000.0).toString()
private fun Float.short(): String = ((this * 10).toInt() / 10.0).toString()

/** Icons for the demo's custom controls (24dp, Material Icons geometry). */
private object DemoIcons {
    val Layers = icon(
        "M11.99,18.54l-7.37,-5.73L3,14.07l9,7 9,-7 -1.63,-1.27 -7.38,5.74z" +
            "M12,16l7.36,-5.73L21,9l-9,-7 -9,7 1.63,1.27L12,16z"
    )
    val FitRoute = icon(
        "M15,3l2.3,2.3 -2.89,2.87 1.42,1.42L18.7,6.7 21,9V3h-6z" +
            "M3,9l2.3,-2.3 2.87,2.89 1.42,-1.42L6.7,5.3 9,3H3v6z" +
            "M9,21l-2.3,-2.3 2.89,-2.87 -1.42,-1.42L5.3,17.3 3,15v6h6z" +
            "M21,15l-2.3,2.3 -2.87,-2.89 -1.42,1.42 2.89,2.87L15,21h6v-6z"
    )
    val Moon = icon(
        "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36" +
            " -0.98,1.37 -2.58,2.26 -4.4,2.26 -2.98,0 -5.4,-2.42 -5.4,-5.4 0,-1.81 0.89,-3.42 2.26,-4.4" +
            " -0.44,-0.06 -0.9,-0.1 -1.36,-0.1z"
    )

    private fun icon(path: String): ImageVector =
        ImageVector.Builder(
            defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
        ).addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black)).build()
}

object Coordinates {
    val coordinates = listOf(
        listOf(70.921562, 32.603839),
        listOf(70.921122, 32.60389),
        listOf(70.920083, 32.603916),
        listOf(70.919105, 32.603881),
        listOf(70.918896, 32.60384),
        listOf(70.918499, 32.6037),
        listOf(70.918338, 32.603624),
        listOf(70.91815, 32.603497),
        listOf(70.917946, 32.603217),
        listOf(70.91773, 32.602963),
        listOf(70.91763, 32.603047),
        listOf(70.916821, 32.603646),
        listOf(70.916305, 32.604093),
        listOf(70.915958, 32.603738),
        listOf(70.915245, 32.602931),
        listOf(70.915054, 32.602679),
        listOf(70.914918, 32.60257),
        listOf(70.914758, 32.602518),
        listOf(70.91461, 32.602482),
        listOf(70.914412, 32.602449),
        listOf(70.914097, 32.602449),
        listOf(70.913887, 32.602473),
        listOf(70.913119, 32.602611),
        listOf(70.912232, 32.602819),
        listOf(70.910445, 32.603681),
        listOf(70.908691, 32.604489),
        listOf(70.9084, 32.604641),
        listOf(70.908203, 32.604867),
        listOf(70.907469, 32.606122),
        listOf(70.906835, 32.60689),
        listOf(70.906525, 32.607528),
        listOf(70.90641, 32.607699),
        listOf(70.906166, 32.608026),
        listOf(70.90668, 32.608314),
        listOf(70.906977, 32.608495),
        listOf(70.906483, 32.608583)
    )
}