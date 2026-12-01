package com.abaye.derechkohanim.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Mirrors derech-kohanim-shared/src/types/routing.ts. */

@Serializable
enum class RoutingEngine {
    @SerialName("here") HERE,
    @SerialName("google") GOOGLE,
    @SerialName("graphhopper") GRAPHHOPPER,
    @SerialName("hybrid") HYBRID,
    @SerialName("mock") MOCK,
}

@Serializable
data class ZoneProperties(
    val id: Int,
    /** Short Hebrew title of the reason. */
    val name: String,
    val nameHe: String,
    val stringency: Stringency,
    /** Locality, e.g. "טבריה". */
    val city: String? = null,
    /** Street, when the reason is street-specific. */
    val street: String? = null,
    /** The full halachic explanation shown to the user. */
    val description: String? = null,
)

@Serializable
data class ZoneFeature(
    val type: String = "Feature",
    val properties: ZoneProperties,
    val geometry: GeoJsonPolygon,
)

@Serializable
data class ZoneCollection(
    val type: String = "FeatureCollection",
    val features: List<ZoneFeature> = emptyList(),
    /** Layer version, so a client can skip downloading unchanged data. */
    val version: Int,
)

/** Danger zones (Area A), a separate layer from the halachic stringency zones. */
@Serializable
data class DangerZoneProperties(
    val id: Int,
    val name: String,
    val city: String? = null,
    val description: String? = null,
)

@Serializable
data class DangerZoneFeature(
    val type: String = "Feature",
    val properties: DangerZoneProperties,
    val geometry: GeoJsonPolygon,
)

@Serializable
data class DangerZoneCollection(
    val type: String = "FeatureCollection",
    val features: List<DangerZoneFeature> = emptyList(),
    val version: Int,
)

@Serializable
enum class ZoneManeuverType {
    @SerialName("zone_enter") ZONE_ENTER,
    @SerialName("zone_exit") ZONE_EXIT,
    @SerialName("zone_origin") ZONE_ORIGIN,
    @SerialName("zone_destination") ZONE_DESTINATION,
}

@Serializable
data class ManeuverZone(
    val name: String,
    val nameHe: String,
    val stringency: Stringency,
    /** The reason/explanation for this zone, surfaced in the alert. */
    val description: String? = null,
    val city: String? = null,
    /** True when this is a danger zone (Area A) rather than a halachic stringency zone. */
    val danger: Boolean? = null,
)

/**
 * What a lane's road markings allow, from the OSM `turn:lanes` vocabulary. Decoded leniently:
 * a value this client does not know becomes [NONE] instead of failing the whole route.
 */
@Serializable(with = LaneIndicationSerializer::class)
enum class LaneIndication(val wire: String) {
    LEFT("left"),
    SLIGHT_LEFT("slight_left"),
    SHARP_LEFT("sharp_left"),
    THROUGH("through"),
    RIGHT("right"),
    SLIGHT_RIGHT("slight_right"),
    SHARP_RIGHT("sharp_right"),
    REVERSE("reverse"),
    MERGE_TO_LEFT("merge_to_left"),
    MERGE_TO_RIGHT("merge_to_right"),
    NONE("none"),
    ;

    companion object {
        fun fromWire(value: String): LaneIndication = entries.firstOrNull { it.wire == value } ?: NONE
    }
}

object LaneIndicationSerializer : KSerializer<LaneIndication> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LaneIndication", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LaneIndication) = encoder.encodeString(value.wire)

    override fun deserialize(decoder: Decoder): LaneIndication =
        LaneIndication.fromWire(decoder.decodeString())
}

/** One lane at the approach to a manoeuvre. */
@Serializable
data class Lane(
    val indications: List<LaneIndication> = emptyList(),
    /** True when this lane can be used to perform the manoeuvre. */
    val valid: Boolean = false,
)

@Serializable
enum class SpeedLimitSource {
    @SerialName("sign") SIGN,
    @SerialName("estimated") ESTIMATED,
    @SerialName("urban_default") URBAN_DEFAULT,
}

/**
 * A stretch of the route with one speed limit, by vertex index (inclusive [fromIndex],
 * exclusive [toIndex]). Segments cover the geometry contiguously and in order.
 */
@Serializable
data class SpeedLimitSegment(
    val fromIndex: Int,
    val toIndex: Int,
    /** Limit in km/h, or null when nothing is known for this stretch. */
    val kmh: Int? = null,
    val source: SpeedLimitSource = SpeedLimitSource.ESTIMATED,
    /** True when the stretch lies in a built-up area. */
    val urban: Boolean? = null,
)

/**
 * One step. `voiceKeys` is the ordered clip list needed to speak it, so the client can
 * preload exactly what this route requires before departure.
 */
@Serializable
data class Maneuver(
    val id: String,
    /** Provider prose, already localised. Display only, never used for voice assembly. */
    val instruction: String,
    /** Stable action key, e.g. "turn_right". Drives the icon and the voice clip. */
    val action: String,
    val point: LatLng,
    val distanceMeters: Double,
    val geometryIndex: Int,
    val street: String? = null,
    /** Road reference number of the road this step continues on, e.g. "1" or "443". */
    val roadRef: String? = null,
    /** Roundabout exit to take, 1-based. Only on roundabout manoeuvres. */
    val exitNumber: Int? = null,
    /** Lanes at the approach, left to right in the driving direction. Null when unknown. */
    val lanes: List<Lane>? = null,
    val zone: ManeuverZone? = null,
    val voiceKeys: List<String> = emptyList(),
)

@Serializable
data class RouteRequest(
    val origin: LatLng,
    val destination: LatLng,
    val stringency: Stringency,
    val mode: TravelMode,
    val trafficAware: Boolean,
    val language: Language,
    val engine: RoutingEngine? = null,
    /** Avoid toll roads. Passed through to the provider. */
    val avoidTolls: Boolean? = null,
    /** Also avoid danger zones (Area A). Defaults to true on the server when omitted. */
    val avoidDangerZones: Boolean? = null,
    /** Also return the plain provider route without zone avoidance, for comparison. */
    val includeUnavoided: Boolean? = null,
    /**
     * Direction of travel at the origin, degrees from north. Sent on a reroute while driving so
     * the new route does not start on the opposite carriageway with a U-turn.
     */
    val originHeadingDegrees: Double? = null,
)

@Serializable
data class RouteDebug(
    val naiveGeometry: GeoJsonLineString? = null,
    val attempts: List<String>? = null,
    val naiveDistanceMeters: Double? = null,
)

@Serializable
data class RouteResult(
    val id: String,
    val geometry: GeoJsonLineString,
    val maneuvers: List<Maneuver> = emptyList(),
    val distanceMeters: Double,
    val durationSeconds: Double,
    /** True only when the server proved the geometry touches no active zone. */
    val verifiedClean: Boolean,
    /** Stable code when not clean, e.g. "avoidance_failed". */
    val reason: String? = null,
    val attribution: String,
    val engine: RoutingEngine,
    /** True when this route avoids toll roads. */
    val avoidsTolls: Boolean? = null,
    /** Short label for an alternative, e.g. "fastest" | "shortest" | "alt". */
    val label: String? = null,
    /** Returned distance divided by the direct route. 1 means avoidance cost nothing. */
    val detourRatio: Double? = null,
    val requiredVoiceKeys: List<String> = emptyList(),
    /** Speed limits along the geometry. Null when the shape engine has no speed data. */
    val speedLimits: List<SpeedLimitSegment>? = null,
    val debug: RouteDebug? = null,
) {
    /** The limit segment covering geometry vertex [index], or null when none does. */
    fun speedLimitAt(index: Int): SpeedLimitSegment? =
        speedLimits?.firstOrNull { index >= it.fromIndex && index < it.toIndex }
}

/**
 * Result of a compute: the chosen route plus up to two alternatives, plus optionally the
 * plain provider route with no zone avoidance, for comparison. Mirrors the shared RoutePlan.
 */
@Serializable
data class RoutePlan(
    /** 1..3 zone-verified routes, best first. */
    val routes: List<RouteResult> = emptyList(),
    /** Plain provider route without avoidance. Always verifiedClean=false, never navigable. */
    val unavoidedRoute: RouteResult? = null,
)

@Serializable
data class ProviderInfo(
    val name: RoutingEngine,
    val available: Boolean,
    val isDefault: Boolean,
    val attribution: String,
    val supportsNativeAvoidance: Boolean,
    val supportsLiveTraffic: Boolean,
)

@Serializable
enum class NavigationStatus {
    @SerialName("idle") IDLE,
    @SerialName("navigating") NAVIGATING,
    @SerialName("rerouting") REROUTING,
    @SerialName("arrived") ARRIVED,
    @SerialName("cancelled") CANCELLED,
}

@Serializable
data class NavigationSession(
    val id: String,
    val routeId: String,
    val status: NavigationStatus,
    /** True when positions come from the simulator rather than the device. */
    val simulated: Boolean,
    val startedAt: String,
)

@Serializable
data class NavigationSessionRequest(
    val routeId: String,
    val simulated: Boolean = false,
)

@Serializable
data class EndSessionRequest(
    /** True when the driver actually reached the destination. */
    val arrived: Boolean = false,
)

@Serializable
data class NavigationProgressRequest(
    val sessionId: String,
    val location: LatLng,
    val headingDegrees: Double? = null,
    val speedMps: Double? = null,
    val timestamp: String,
)

/**
 * The union in the contract is `ZoneManeuverType | 'zone_ahead'`, so the extra member lives
 * here rather than in [ZoneManeuverType].
 */
@Serializable
enum class ZoneAlertType {
    @SerialName("zone_enter") ZONE_ENTER,
    @SerialName("zone_exit") ZONE_EXIT,
    @SerialName("zone_origin") ZONE_ORIGIN,
    @SerialName("zone_destination") ZONE_DESTINATION,
    @SerialName("zone_ahead") ZONE_AHEAD,
}

@Serializable
data class ZoneAlert(
    val type: ZoneAlertType,
    val zone: ManeuverZone,
    val distanceMeters: Double,
)

@Serializable
data class NavigationProgressResponse(
    val status: NavigationStatus,
    /** Index of the manoeuvre the driver is heading towards. */
    val currentManeuverIndex: Int,
    val distanceToManeuverMeters: Double,
    val distanceRemainingMeters: Double,
    val durationRemainingSeconds: Double,
    /** Set when the driver left the route and a new one was computed. */
    val route: RouteResult? = null,
    val zoneAlert: ZoneAlert? = null,
)
