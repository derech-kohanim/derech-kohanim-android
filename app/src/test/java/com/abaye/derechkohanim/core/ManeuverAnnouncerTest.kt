package com.abaye.derechkohanim.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManeuverAnnouncerTest {

    private val city = 10.0 // ~36 km/h
    private val highway = 25.0 // ~90 km/h

    @Test
    fun aCloseManeuverIsNotCountedDownFromTheLongestDistance() {
        // The bug from the 2026-12-01 drive: the next turn was 180 m away right after a turn, and
        // the driver heard 800, 500, 300 and 200 on consecutive fixes.
        val announcer = ManeuverAnnouncer()
        assertEquals(200, announcer.decide(1, 180.0, city))
        assertNull(announcer.decide(1, 170.0, city))
        assertNull(announcer.decide(1, 150.0, city))
    }

    @Test
    fun saysEachStageOnceThenNow() {
        val announcer = ManeuverAnnouncer()
        val spoken = listOf(400.0, 290.0, 250.0, 150.0, 95.0, 60.0, 45.0, 38.0, 20.0, 10.0)
            .mapNotNull { announcer.decide(1, it, city) }
        assertEquals(listOf(300, 100, 0), spoken)
    }

    @Test
    fun aSkippedStageIsNeverSaidLate() {
        val announcer = ManeuverAnnouncer()
        assertEquals(100, announcer.decide(2, 90.0, city))
        assertNull(announcer.decide(2, 80.0, city))
        assertEquals(0, announcer.decide(2, 20.0, city))
    }

    @Test
    fun announcesEarlierAtSpeed() {
        val announcer = ManeuverAnnouncer()
        assertNull(announcer.decide(1, 900.0, highway))
        assertEquals(800, announcer.decide(1, 790.0, highway))
        assertEquals(300, announcer.decide(1, 280.0, highway))
        // "Now" scales with speed: 4 s ahead at 25 m/s is 100 m.
        assertNull(announcer.decide(1, 110.0, highway))
        assertEquals(0, announcer.decide(1, 95.0, highway))
    }

    @Test
    fun aPassedManeuverStaysSilent() {
        val announcer = ManeuverAnnouncer()
        announcer.markDone(3)
        assertNull(announcer.decide(3, 50.0, city))
        assertNull(announcer.decide(3, 10.0, city))
    }

    @Test
    fun roundsToADistanceTheVoiceCanSay() {
        assertEquals(300, ManeuverAnnouncer.spokenRung(270.0))
        assertEquals(200, ManeuverAnnouncer.spokenRung(240.0))
        assertEquals(500, ManeuverAnnouncer.spokenRung(480.0))
        assertEquals(50, ManeuverAnnouncer.spokenRung(30.0))
    }
}
