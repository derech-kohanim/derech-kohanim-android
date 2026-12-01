package com.abaye.derechkohanim.core

import com.abaye.derechkohanim.data.model.MapLookPreference
import com.abaye.derechkohanim.service.MapLookState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SunPositionTest {

    private val jerusalemLat = 31.78
    private val jerusalemLng = 35.22

    private fun utc(iso: String) = Instant.parse(iso).toEpochMilli()

    private fun nightInJerusalem(iso: String) = SunPosition.isNight(jerusalemLat, jerusalemLng, utc(iso))

    @Test
    fun midsummerNoonIsDayAndMidnightIsNight() {
        assertFalse(nightInJerusalem("2026-06-21T09:00:00Z"))
        assertTrue(nightInJerusalem("2026-06-21T21:00:00Z"))
    }

    @Test
    fun midsummerSunriseAndSunsetFallAtTheRightMinutes() {
        // Jerusalem, 21 June: sunrise about 02:33 UTC (05:33 IDT), sunset about 16:48 UTC (19:48 IDT).
        assertTrue(nightInJerusalem("2026-06-21T02:20:00Z"))
        assertFalse(nightInJerusalem("2026-06-21T02:45:00Z"))
        assertFalse(nightInJerusalem("2026-06-21T16:38:00Z"))
        assertTrue(nightInJerusalem("2026-06-21T17:00:00Z"))
    }

    @Test
    fun midwinterSunriseAndSunsetFallAtTheRightMinutes() {
        // Jerusalem, 21 December: sunrise about 04:37 UTC (06:37 IST), sunset about 14:38 UTC (16:38 IST).
        assertTrue(nightInJerusalem("2026-12-21T04:25:00Z"))
        assertFalse(nightInJerusalem("2026-12-21T04:50:00Z"))
        assertFalse(nightInJerusalem("2026-12-21T14:28:00Z"))
        assertTrue(nightInJerusalem("2026-12-21T14:50:00Z"))
    }

    @Test
    fun noonElevationMatchesTheSeason() {
        // Solar noon at Jerusalem is about 09:40 UTC; elevation is 90 - lat + declination.
        val summer = SunPosition.elevationDegrees(jerusalemLat, jerusalemLng, utc("2026-06-21T09:40:00Z"))
        val winter = SunPosition.elevationDegrees(jerusalemLat, jerusalemLng, utc("2026-12-21T09:42:00Z"))
        assertEquals(81.7, summer, 0.5)
        assertEquals(34.8, winter, 0.5)
    }

    @Test
    fun forcedLooksIgnoreTheSun() {
        val noon = utc("2026-06-21T09:00:00Z")
        val midnight = utc("2026-06-21T21:00:00Z")
        val at = MapLookState.ISRAEL_FALLBACK
        assertTrue(MapLookState.resolveNight(MapLookPreference.NIGHT, at, noon))
        assertFalse(MapLookState.resolveNight(MapLookPreference.DAY, at, midnight))
        assertFalse(MapLookState.resolveNight(MapLookPreference.AUTO, at, noon))
        assertTrue(MapLookState.resolveNight(MapLookPreference.AUTO, at, midnight))
    }
}
