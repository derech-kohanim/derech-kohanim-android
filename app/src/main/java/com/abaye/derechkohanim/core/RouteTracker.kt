package com.abaye.derechkohanim.core

import com.abaye.derechkohanim.data.model.LatLng

/**
 * Places the driver on the route: the closest point of the route line (projected onto its
 * segments, not snapped to a vertex) and how far along the route that point is, in metres.
 *
 * The search is forward-biased so a road that passes near itself (a loop, a hairpin, a return
 * along a parallel road) cannot make the position jump: it looks a little behind the last known
 * segment and a limited distance ahead of it. Only when nothing in that window is on the route
 * does it search the rest of the route ahead, which covers a driver who really skipped forward.
 */
class RouteTracker(val geometry: List<LatLng>) {

    data class Located(
        /** Index of the segment's first vertex; the route continues from [segmentIndex] + 1. */
        val segmentIndex: Int,
        /** The point on the route line closest to the position. */
        val point: LatLng,
        /** Distance from the position to the route line. */
        val offsetMeters: Double,
        /** Distance along the route from its start to [point]. */
        val alongMeters: Double,
    )

    /** Distance along the route from its start to each vertex. */
    val cumulative: DoubleArray = DoubleArray(geometry.size).also { out ->
        for (i in 1 until geometry.size) {
            out[i] = out[i - 1] + Geo.distanceMeters(geometry[i - 1], geometry[i])
        }
    }

    val totalMeters: Double get() = cumulative.lastOrNull() ?: 0.0

    /** Distance along the route to the vertex [index] (clamped). */
    fun alongAt(index: Int): Double =
        if (cumulative.isEmpty()) 0.0 else cumulative[index.coerceIn(0, cumulative.lastIndex)]

    /** The located point for a vertex of the route, e.g. a simulated position. */
    fun atVertex(index: Int): Located? {
        if (geometry.isEmpty()) return null
        val i = index.coerceIn(0, geometry.lastIndex)
        return Located(
            segmentIndex = i.coerceAtMost((geometry.lastIndex - 1).coerceAtLeast(0)),
            point = geometry[i],
            offsetMeters = 0.0,
            alongMeters = cumulative[i],
        )
    }

    /** The point [alongMeters] along the route (clamped to its ends), e.g. a simulated position. */
    fun pointAt(alongMeters: Double): Located? {
        if (geometry.isEmpty()) return null
        if (geometry.size == 1) return atVertex(0)
        val along = alongMeters.coerceIn(0.0, totalMeters)
        var i = 0
        while (i < geometry.lastIndex - 1 && cumulative[i + 1] <= along) i++
        val length = cumulative[i + 1] - cumulative[i]
        val t = if (length <= 0.0) 0.0 else ((along - cumulative[i]) / length).coerceIn(0.0, 1.0)
        val a = geometry[i]
        val b = geometry[i + 1]
        return Located(
            segmentIndex = i,
            point = LatLng(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t),
            offsetMeters = 0.0,
            alongMeters = along,
        )
    }

    fun locate(position: LatLng, fromSegment: Int): Located? {
        if (geometry.isEmpty()) return null
        val lastSegment = (geometry.lastIndex - 1).coerceAtLeast(0)
        val start = (fromSegment - LOOK_BACK_SEGMENTS).coerceIn(0, lastSegment)
        val windowEnd = windowEndFrom(fromSegment.coerceIn(0, lastSegment))

        var foot = RouteProjection.nearest(position, geometry, start, windowEnd) ?: return null
        if (foot.distanceMeters > ON_ROUTE_METERS && windowEnd < lastSegment) {
            val ahead = RouteProjection.nearest(position, geometry, windowEnd + 1, lastSegment)
            if (ahead != null && ahead.distanceMeters <= ON_ROUTE_METERS) foot = ahead
        }
        return Located(
            segmentIndex = foot.segmentIndex,
            point = foot.point,
            offsetMeters = foot.distanceMeters,
            alongMeters = alongOf(foot),
        )
    }

    private fun alongOf(foot: RouteProjection.Foot): Double {
        if (geometry.size < 2) return 0.0
        val i = foot.segmentIndex.coerceIn(0, geometry.lastIndex - 1)
        return cumulative[i] + Geo.distanceMeters(geometry[i], foot.point)
    }

    /** The last segment that starts within [WINDOW_AHEAD_METERS] of [segment]'s start. */
    private fun windowEndFrom(segment: Int): Int {
        val limit = cumulative[segment] + WINDOW_AHEAD_METERS
        var end = segment
        val lastSegment = (geometry.lastIndex - 1).coerceAtLeast(0)
        while (end < lastSegment && cumulative[end + 1] <= limit) end++
        return end
    }

    companion object {
        /** Within this distance of the line the driver counts as on the route. */
        const val ON_ROUTE_METERS = 45.0
        /** How far ahead the first, local search reaches. Covers several seconds of any GPS gap. */
        const val WINDOW_AHEAD_METERS = 800.0
        const val LOOK_BACK_SEGMENTS = 2
    }
}
