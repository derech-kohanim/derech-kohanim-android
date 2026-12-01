package com.abaye.derechkohanim.ui.components

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abaye.derechkohanim.core.ZoneFilter
import com.abaye.derechkohanim.data.model.DangerZoneFeature
import com.abaye.derechkohanim.data.model.DangerZoneProperties
import com.abaye.derechkohanim.data.model.LatLng
import com.abaye.derechkohanim.data.model.MapProvider
import com.abaye.derechkohanim.data.model.RouteEvent
import com.abaye.derechkohanim.data.model.Stringency
import com.abaye.derechkohanim.data.model.TrafficLevel
import com.abaye.derechkohanim.data.model.TrafficSegment
import com.abaye.derechkohanim.data.model.ZoneFeature
import com.abaye.derechkohanim.data.model.ZoneProperties
import com.abaye.derechkohanim.service.MapLookState
import com.abaye.derechkohanim.service.MapProviderState
import com.abaye.derechkohanim.ui.theme.DkColors
import com.abaye.derechkohanim.ui.theme.DkTheme
import com.abaye.derechkohanim.ui.theme.dkDarkColors
import com.abaye.derechkohanim.ui.theme.dkLightColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/**
 * Supplies the effective map provider to [DkMap], set once at the app root (MainActivity) from
 * the Hilt [MapProviderState]. Null in a @Preview or any tree that did not provide it, in which
 * case [DkMap] falls back to Google.
 */
val LocalMapProviderState = staticCompositionLocalOf<MapProviderState?> { null }

/**
 * Supplies the day/night map look to [DkMap], set once at the app root (MainActivity) from the Hilt
 * [MapLookState]. Null in a @Preview or any tree that did not provide it, in which case the map
 * stays in its day look.
 */
val LocalMapLookState = staticCompositionLocalOf<MapLookState?> { null }

/**
 * The colours of everything the app draws on top of the map, per map look. They follow the map's
 * day/night look, not the app theme: a night map under a light app theme still needs the bright
 * night overlays. [zones] is the token palette used for zones, traffic and event colours.
 */
@Immutable
internal data class MapOverlayPalette(
    val night: Boolean,
    val zones: DkColors,
    val routeCasing: Color,
    val routeActive: Color,
    val routeCasingDanger: Color,
    val routeActiveDanger: Color,
    val routeAlt: Color,
    val traveled: Color,
    val locationDot: Color,
    val markerStroke: Color,
    val zoneFillAlpha: Float,
)

/** Day overlays: the Waze blue route over a darker casing, grey for the stretch already driven. */
internal val DayOverlayPalette = MapOverlayPalette(
    night = false,
    zones = dkLightColors,
    routeCasing = Color(0xFF1565C0),
    routeActive = Color(0xFF2D8CFF),
    routeCasingDanger = Color(0xFF7F1D1D),
    routeActiveDanger = dkLightColors.danger,
    routeAlt = Color(0xFF9AA5B1),
    traveled = Color(0xFF9AA0A6),
    locationDot = Color(0xFF2196F3),
    markerStroke = Color.White,
    zoneFillAlpha = 0.28f,
)

/**
 * Night overlays: a lighter, brighter route (a sky-blue line over a mid-blue casing) so it glows on
 * the navy map, the brighter dark-theme zone tokens, and a driven stretch that is visible but sits
 * well below the route ahead.
 */
internal val NightOverlayPalette = MapOverlayPalette(
    night = true,
    zones = dkDarkColors,
    routeCasing = Color(0xFF1E6FD9),
    routeActive = Color(0xFF5CB8FF),
    routeCasingDanger = Color(0xFFA12A22),
    routeActiveDanger = dkDarkColors.danger,
    routeAlt = Color(0xFF6B7A8F),
    traveled = Color(0xFFA3ACB9),
    locationDot = Color(0xFF4DA3FF),
    markerStroke = Color(0xFFE8EEF6),
    zoneFillAlpha = 0.32f,
)

/**
 * The detail a tapped zone or danger polygon reports, so the surrounding screen can show a
 * card. `stringency` is null for a danger zone (Area A), which is not a halachic layer.
 */
data class ZoneTapInfo(
    val name: String,
    val city: String?,
    val street: String?,
    val description: String?,
    val stringency: Stringency?,
    val danger: Boolean,
    /** The zone's id, for a report about it; null for a danger zone. */
    val zoneId: Int? = null,
    /** A point inside the zone (the centre of its outline), for a report about it. */
    val location: LatLng? = null,
)

/** The average of a polygon ring's vertices, as a stand-in for its centre. */
fun ringCentre(ring: List<List<Double>>): LatLng? {
    if (ring.isEmpty()) return null
    return LatLng(ring.sumOf { it[1] } / ring.size, ring.sumOf { it[0] } / ring.size)
}

fun ZoneFeature.toTapInfo() = properties.toTapInfo().copy(location = ringCentre(geometry.coordinates.firstOrNull().orEmpty()))

fun DangerZoneFeature.toTapInfo() = properties.toTapInfo().copy(location = ringCentre(geometry.coordinates.firstOrNull().orEmpty()))

fun ZoneProperties.toTapInfo() = ZoneTapInfo(
    name = nameHe,
    city = city,
    street = street,
    description = description,
    stringency = stringency,
    danger = false,
    zoneId = id,
)

fun DangerZoneProperties.toTapInfo() = ZoneTapInfo(
    name = name,
    city = city,
    street = null,
    description = description,
    stringency = null,
    danger = true,
)

/** An immutable camera pose, provider-agnostic, so the same intent drives either backend. */
data class CameraSnapshot(
    val target: LatLng,
    val zoom: Float,
    val bearing: Float,
    val tilt: Float,
)

/**
 * The actual map's camera, implemented once per provider (Google maps-compose, MapLibre). The
 * [DkMapController] talks only to this, so it never depends on which renderer is live and a
 * provider switch is transparent.
 */
interface MapCameraBackend {
    /** The camera right now, or null before the map has a valid position. */
    fun snapshot(): CameraSnapshot?

    /** Jump the camera to this pose (instant move, no animation), guarded against early calls. */
    fun move(target: LatLng, zoom: Float, bearing: Float, tilt: Float)

    /** Frame the whole set of points with padding, Waze's route overview. */
    fun overview(points: List<LatLng>, paddingPx: Int)
}

/**
 * Owns the map camera so the surrounding screen can drive it: follow the driver, toggle
 * heading-up, zoom, or pull back to an overview - exactly the same API regardless of provider.
 *
 * The controller is provider-agnostic: it holds the shared UI state (heading-up, auto-zoom) and
 * the last camera intent, and forwards moves to whichever [MapCameraBackend] is currently
 * attached. When the effective provider switches, the new backend attaches and the last intent
 * is replayed, so the map stays put across the swap.
 */
class DkMapController {

    /** Heading-up rotates the map with the drive; north-up keeps north at the top. */
    var headingUp by mutableStateOf(true)

    /**
     * While on, the driving camera picks its own zoom from the current speed instead of sitting
     * at the overview zoom the screen opened with. The zoom buttons turn it off so a deliberate
     * zoom sticks; recentring turns it back on.
     */
    var autoZoom by mutableStateOf(true)
        private set

    private var backend: MapCameraBackend? = null

    /** The last requested pose, replayed when a backend attaches (first bind or provider swap). */
    private var lastCamera: CameraSnapshot? = null

    /** Called by the active renderer when its map is ready. */
    internal fun attach(backend: MapCameraBackend) {
        this.backend = backend
        lastCamera?.let { backend.move(it.target, it.zoom, it.bearing, it.tilt) }
    }

    /** Called by a renderer as it leaves composition, so a stale backend is never driven. */
    internal fun detach(backend: MapCameraBackend) {
        if (this.backend === backend) this.backend = null
    }

    /** Seeds the opening camera once, so the map opens zoomed in on `center` like Waze. */
    internal fun seedIfUnset(location: LatLng, zoom: Float) {
        if (lastCamera == null) moveTo(location, zoom, 0f, 0f)
    }

    /**
     * Follows the driver. The camera does not jump to each fix: it glides from where it is to the
     * new pose over about one fix interval, frame by frame (see [onFrame]), so a 1 Hz GPS still
     * gives continuous motion, and the location marker rides the same glide ([displayedLocation]).
     */
    fun follow(location: LatLng, bearingDegrees: Float, speedMps: Double = 0.0) {
        val bearing = if (headingUp) bearingDegrees else 0f
        // Auto zoom drives itself off the speed; otherwise keep whatever zoom the driver set.
        val zoom = if (autoZoom) drivingZoom(speedMps) else currentZoom()
        // Always a 3D perspective while driving, regardless of the heading-up toggle.
        val target = CameraSnapshot(location, zoom, bearing, FOLLOW_TILT)
        val from = glide?.let { poseAt(it, lastFrameNanos) } ?: lastCamera
        if (from == null || lastFrameNanos == 0L) {
            glide = null
            moveTo(location, zoom, bearing, FOLLOW_TILT)
            displayedLocation = location
            displayedHeading = bearingDegrees
            return
        }
        // A jump (a reroute, a recentre after overview) is not glided across the map.
        val far = com.abaye.derechkohanim.core.Geo.distanceMeters(from.target, location) > GLIDE_MAX_METERS
        glide = if (far) null else Glide(from, target, displayedHeading ?: bearingDegrees, bearingDegrees, lastFrameNanos)
        if (far) {
            moveTo(location, zoom, bearing, FOLLOW_TILT)
            displayedLocation = location
            displayedHeading = bearingDegrees
        }
    }

    /** Where the location marker is drawn while following: the glided position. */
    var displayedLocation by mutableStateOf<LatLng?>(null)
        private set

    /** The marker's heading while following, glided with the position. */
    var displayedHeading by mutableStateOf<Float?>(null)
        private set

    private class Glide(
        val from: CameraSnapshot,
        val to: CameraSnapshot,
        val fromHeading: Float,
        val toHeading: Float,
        val startNanos: Long,
    )

    private var glide: Glide? = null
    private var lastFrameNanos = 0L

    /** Called on every display frame by the map; advances a glide in progress. */
    internal fun onFrame(frameNanos: Long) {
        lastFrameNanos = frameNanos
        val g = glide ?: return
        val pose = poseAt(g, frameNanos)
        val t = progress(g, frameNanos)
        lastCamera = pose
        backend?.move(pose.target, pose.zoom, pose.bearing, pose.tilt)
        displayedLocation = pose.target
        displayedHeading = lerpAngle(g.fromHeading, g.toHeading, t)
        if (t >= 1f) glide = null
    }

    /** Stops any glide, e.g. when the screen leaves following for the route overview. */
    fun stopFollowing() {
        glide = null
        displayedLocation = null
        displayedHeading = null
    }

    private fun progress(g: Glide, frameNanos: Long): Float =
        ((frameNanos - g.startNanos) / 1_000_000f / GLIDE_MS).coerceIn(0f, 1f)

    private fun poseAt(g: Glide, frameNanos: Long): CameraSnapshot {
        val t = progress(g, frameNanos)
        return CameraSnapshot(
            target = LatLng(
                g.from.target.lat + (g.to.target.lat - g.from.target.lat) * t,
                g.from.target.lng + (g.to.target.lng - g.from.target.lng) * t,
            ),
            zoom = g.from.zoom + (g.to.zoom - g.from.zoom) * t,
            bearing = lerpAngle(g.from.bearing, g.to.bearing, t),
            tilt = g.from.tilt + (g.to.tilt - g.from.tilt) * t,
        )
    }

    /** Interpolates an angle the short way round (350 to 10 passes through 0, not 180). */
    private fun lerpAngle(from: Float, to: Float, t: Float): Float {
        val delta = ((((to - from) % 360f) + 540f) % 360f) - 180f
        return ((from + delta * t) % 360f + 360f) % 360f
    }

    /** Hands the zoom back to the speed-driven camera, e.g. when the driver recentres. */
    fun resumeAutoZoom() {
        autoZoom = true
    }

    fun center(location: LatLng, zoom: Float = FOLLOW_ZOOM) {
        glide = null
        moveTo(location, zoom, 0f, 0f)
    }

    fun zoomBy(delta: Float) {
        // A deliberate zoom wins over the automatic one until the driver recentres.
        autoZoom = false
        glide = null
        val base = backend?.snapshot() ?: lastCamera ?: return
        moveTo(base.target, (base.zoom + delta).coerceIn(MIN_ZOOM, MAX_ZOOM), base.bearing, base.tilt)
    }

    /** Pulls the camera back to frame the whole set of points, Waze's route overview. */
    fun overview(points: List<LatLng>) {
        if (points.isEmpty()) return
        stopFollowing()
        backend?.overview(points, OVERVIEW_PADDING_PX)
    }

    private fun currentZoom(): Float =
        (backend?.snapshot()?.zoom ?: lastCamera?.zoom)?.takeIf { it > 2f } ?: FOLLOW_ZOOM

    private fun moveTo(location: LatLng, zoom: Float, bearing: Float, tilt: Float) {
        lastCamera = CameraSnapshot(location, zoom, bearing, tilt)
        backend?.move(location, zoom, bearing, tilt)
    }

    companion object {
        const val FOLLOW_ZOOM = 17f
        const val FOLLOW_TILT = 45f
        private const val MIN_ZOOM = 5f
        private const val MAX_ZOOM = 20f
        const val OVERVIEW_PADDING_PX = 160
        /** About one GPS fix interval, so each glide ends as the next fix arrives. */
        private const val GLIDE_MS = 1_000f
        /** Further than this between poses is a jump, not driving: move there at once. */
        private const val GLIDE_MAX_METERS = 300.0

        /**
         * The zoom the driving camera holds at a given speed: close in when crawling through
         * streets, a step wider at motorway speed so the next manoeuvre is still on screen.
         * Quantised to half steps, so a speed that wobbles does not nudge the camera every fix.
         */
        fun drivingZoom(speedMps: Double): Float {
            val span = (FAST_MPS - SLOW_MPS)
            val fraction = ((speedMps - SLOW_MPS) / span).coerceIn(0.0, 1.0)
            val zoom = CLOSE_ZOOM - fraction * (CLOSE_ZOOM - WIDE_ZOOM)
            return (Math.round(zoom * 2.0) / 2.0).toFloat()
        }

        /** Below this (about 14 km/h) the camera is at its closest. */
        private const val SLOW_MPS = 4.0
        /** At this (about 100 km/h) it has pulled back to [WIDE_ZOOM]. */
        private const val FAST_MPS = 28.0
        private const val CLOSE_ZOOM = 18.0
        private const val WIDE_ZOOM = 16.0
    }
}

@Composable
fun rememberDkMapController(): DkMapController = remember { DkMapController() }

/**
 * The one map composable the screens use. It renders with the EFFECTIVE provider - the existing
 * Google (maps-compose) renderer, or the MapLibre / OpenFreeMap renderer used as a NetFree
 * fallback - behind an unchanged public signature and an unchanged [DkMapController] API. The
 * effective provider comes from [LocalMapProviderState]; call sites need no changes.
 */
@Composable
fun DkMap(
    center: LatLng,
    modifier: Modifier = Modifier,
    controller: DkMapController? = null,
    zoom: Float = DEFAULT_ZOOM,
    routePoints: List<LatLng> = emptyList(),
    /** The part of the route already driven, drawn in grey beneath the route ahead. */
    traveledRoutePoints: List<LatLng> = emptyList(),
    naiveRoutePoints: List<LatLng> = emptyList(),
    /** Non-selected alternatives, drawn faded beneath the selected route. */
    alternativeRoutes: List<List<LatLng>> = emptyList(),
    /** The unavoided (zone-crossing) route, drawn dashed in the warning colour. */
    unavoidedRoutePoints: List<LatLng> = emptyList(),
    trafficSegments: List<TrafficSegment> = emptyList(),
    eventMarkers: List<RouteEvent> = emptyList(),
    zones: List<ZoneFeature> = emptyList(),
    dangerZones: List<DangerZoneFeature> = emptyList(),
    /** When set, tapping a zone or danger polygon reports its detail for a tap card. */
    onZoneClick: ((ZoneTapInfo) -> Unit)? = null,
    /** When set, tapping the map anywhere that is not a zone reports the point (e.g. pick-start). */
    onMapClick: ((LatLng) -> Unit)? = null,
    /**
     * When set, the map reports the (padded) box its camera shows, throttled to at most one report
     * per [CAMERA_REPORT_MS], so the caller can clip the zone layers to what is actually on screen
     * instead of to a fixed box around the origin or the route.
     */
    onVisibleBoundsChange: ((ZoneFilter.GeoBounds) -> Unit)? = null,
    currentLocation: LatLng? = null,
    /** While driving: the heading, which turns the location marker into the navigation arrow. */
    currentHeading: Float? = null,
    routeIsClean: Boolean = true,
    interactive: Boolean = true,
    /**
     * Space the map keeps clear for overlays (cards). The camera target sits in the middle of
     * what is left, so a larger top padding places the driver lower on the screen.
     */
    contentPadding: PaddingValues = PaddingValues(),
) {
    val colors = DkTheme.colors

    if (LocalInspectionMode.current) {
        // Neither Play services nor GL run inside a @Preview, so a token-coloured stand-in is
        // drawn for both providers.
        Box(
            modifier = modifier.background(colors.surfaceMuted),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "map",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted,
            )
        }
        return
    }

    val actualController = controller ?: rememberDkMapController()
    val providerState = LocalMapProviderState.current
    val provider = providerState?.effective?.collectAsStateWithLifecycle()?.value ?: MapProvider.GOOGLE
    val lookState = LocalMapLookState.current
    val night = lookState?.night?.collectAsStateWithLifecycle()?.value ?: false
    val palette = if (night) NightOverlayPalette else DayOverlayPalette
    // The automatic day/night switch follows sunrise and sunset where the map is.
    val sunReference = currentLocation ?: center
    LaunchedEffect(lookState, sunReference) { lookState?.noteLocation(sunReference) }

    // Open zoomed in on `center` like Waze; the screen's own follow()/center() take over.
    LaunchedEffect(actualController) { actualController.seedIfUnset(center, zoom) }
    // Drives the controller's glides (camera and location marker) once per display frame.
    LaunchedEffect(actualController) {
        while (true) withFrameNanos { actualController.onFrame(it) }
    }

    when (provider) {
        MapProvider.OPENFREEMAP -> MapLibreDkMap(
            controller = actualController,
            modifier = modifier,
            routePoints = routePoints,
            traveledRoutePoints = traveledRoutePoints,
            naiveRoutePoints = naiveRoutePoints,
            alternativeRoutes = alternativeRoutes,
            unavoidedRoutePoints = unavoidedRoutePoints,
            trafficSegments = trafficSegments,
            eventMarkers = eventMarkers,
            zones = zones,
            dangerZones = dangerZones,
            onZoneClick = onZoneClick,
            onMapClick = onMapClick,
            onVisibleBoundsChange = onVisibleBoundsChange,
            currentLocation = currentLocation,
            currentHeading = currentHeading,
            routeIsClean = routeIsClean,
            interactive = interactive,
            contentPadding = contentPadding,
            palette = palette,
        )
        // AUTOMATIC never reaches DkMap (MapProviderState resolves it); GOOGLE is the default.
        else -> GoogleDkMap(
            controller = actualController,
            modifier = modifier,
            routePoints = routePoints,
            traveledRoutePoints = traveledRoutePoints,
            naiveRoutePoints = naiveRoutePoints,
            alternativeRoutes = alternativeRoutes,
            unavoidedRoutePoints = unavoidedRoutePoints,
            trafficSegments = trafficSegments,
            eventMarkers = eventMarkers,
            zones = zones,
            dangerZones = dangerZones,
            onZoneClick = onZoneClick,
            onMapClick = onMapClick,
            onVisibleBoundsChange = onVisibleBoundsChange,
            currentLocation = currentLocation,
            currentHeading = currentHeading,
            routeIsClean = routeIsClean,
            interactive = interactive,
            contentPadding = contentPadding,
            providerState = providerState,
            palette = palette,
        )
    }
}

/**
 * How often either renderer may report a new camera viewport. Long enough that clipping the
 * country-wide layers never lands on the per-frame path of a drag or a fling, short enough that the
 * polygons fill in while the gesture is still going rather than only once it ends.
 */
internal const val CAMERA_REPORT_MS = 200L

/**
 * Runs [action] for the flow's latest value at most once per [windowMs]: the first value fires
 * straight away, values arriving inside the window collapse into a single trailing run, and the
 * value the flow settles on is always the last one acted on. Both renderers drive their camera
 * reports through this, so the debouncing behaviour is identical whichever provider is live.
 */
internal suspend fun <T> Flow<T>.collectThrottled(windowMs: Long, action: suspend (T) -> Unit) {
    var lastRunMs = 0L
    collectLatest { value ->
        // collectLatest cancels this body when a newer value arrives, so only the trailing one runs.
        val elapsed = SystemClock.elapsedRealtime() - lastRunMs
        if (elapsed < windowMs) delay(windowMs - elapsed)
        lastRunMs = SystemClock.elapsedRealtime()
        action(value)
    }
}

/** Per-layer zone colour, so the three stringency layers are visually distinct. */
fun zoneColor(stringency: Stringency, colors: DkColors): Color =
    when (stringency) {
        Stringency.BASIC -> colors.zoneBasic
        Stringency.TAHARAT -> colors.zoneTaharat
        Stringency.MACHMIRIM -> colors.zoneMachmirim
    }

internal fun trafficColor(level: TrafficLevel, colors: DkColors): Color =
    when (level) {
        TrafficLevel.FREE -> colors.success
        TrafficLevel.MODERATE -> colors.warning
        TrafficLevel.HEAVY -> colors.danger
    }

internal const val DEFAULT_ZOOM = 14f
/** The bright active route line (Waze "weight 8"). */
internal const val ROUTE_WIDTH = 16f
/** The darker casing drawn under the active line (Waze "weight 12", i.e. ~1.5x). */
internal const val ROUTE_CASING_WIDTH = 24f
internal const val ZONE_STROKE_WIDTH = 4f
internal const val ALT_ROUTE_ALPHA = 0.9f

// Route layering, low to high: alternatives < casing < active < traffic.
internal const val ROUTE_Z_ALT = 0f
internal const val ROUTE_Z_CASING = 1f
internal const val ROUTE_Z_ACTIVE = 2f
internal const val ROUTE_Z_TRAFFIC = 3f
