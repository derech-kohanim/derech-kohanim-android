package com.abaye.derechkohanim.core

import com.abaye.derechkohanim.data.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTrackerTest {

    // About 950 m east, a short hop north, then back west on a parallel road ~33 m away.
    private val hairpin = RouteTracker(
        listOf(
            LatLng(31.77, 35.20),
            LatLng(31.77, 35.21),
            LatLng(31.7703, 35.21),
            LatLng(31.7703, 35.20),
        )
    )

    // A straight road east with a vertex every ~470 m, about 2.8 km long.
    private val straight = RouteTracker((0..6).map { LatLng(31.77, 35.20 + it * 0.005) })

    @Test
    fun measuresProgressAlongTheRoadNotToAVertex() {
        val located = straight.locate(LatLng(31.7701, 35.2025), fromSegment = 0)!!
        assertEquals(0, located.segmentIndex)
        assertEquals(straight.alongAt(1) / 2, located.alongMeters, 2.0)
        assertEquals(11.0, located.offsetMeters, 1.5)
    }

    @Test
    fun doesNotJumpToTheReturnLegOfAHairpin() {
        // Closer to the return leg than to the leg being driven, but the return leg is ~1 km
        // further along the route: the driver stays on the first leg.
        val located = hairpin.locate(LatLng(31.77025, 35.2005), fromSegment = 0)!!
        assertEquals(0, located.segmentIndex)
        assertTrue(located.alongMeters < 100.0)
    }

    @Test
    fun catchesUpWhenTheDriverIsReallyFurtherAhead() {
        // After a long GPS gap the driver is ~2.3 km on, beyond the local window.
        val located = straight.locate(LatLng(31.77, 35.2225), fromSegment = 0)!!
        assertEquals(4, located.segmentIndex)
        assertEquals(straight.alongAt(4) + straight.alongAt(1) / 2, located.alongMeters, 3.0)
    }

    @Test
    fun staysOffRouteWhenNothingIsClose() {
        val located = straight.locate(LatLng(31.78, 35.21), fromSegment = 0)!!
        assertTrue(located.offsetMeters > RouteTracker.ON_ROUTE_METERS)
    }

    @Test
    fun pointAtInterpolatesAlongTheRoute() {
        val half = straight.totalMeters / 2
        val located = straight.pointAt(half)!!
        assertEquals(half, located.alongMeters, 1e-6)
        assertEquals(35.215, located.point.lng, 1e-4)
        val end = straight.pointAt(straight.totalMeters + 50)!!.point
        assertEquals(straight.geometry.last().lng, end.lng, 1e-9)
        assertEquals(straight.geometry.last().lat, end.lat, 1e-9)
    }
}
