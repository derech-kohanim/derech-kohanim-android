package com.abaye.derechkohanim.core

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * The sun's elevation above the horizon for a place and an instant, computed on the device with the
 * NOAA low-precision solar equations (accurate to well under a minute of sunrise/sunset time, far
 * more than a day/night map switch needs). No network, no time zone: the instant is epoch millis.
 */
object SunPosition {

    /**
     * The elevation at which the sun's upper edge touches the horizon, allowing for refraction.
     * The standard "official" sunrise/sunset altitude.
     */
    const val SUNSET_ELEVATION_DEGREES = -0.833

    /** True between sunset and sunrise at [lat], [lng] at [epochMillis]. */
    fun isNight(lat: Double, lng: Double, epochMillis: Long): Boolean =
        elevationDegrees(lat, lng, epochMillis) < SUNSET_ELEVATION_DEGREES

    /** The sun's geometric elevation in degrees (negative below the horizon). */
    fun elevationDegrees(lat: Double, lng: Double, epochMillis: Long): Double {
        // Julian centuries since J2000.0.
        val julianDay = epochMillis / MILLIS_PER_DAY + UNIX_EPOCH_JULIAN_DAY
        val t = (julianDay - J2000) / 36_525.0

        val meanLongitude = normalizeDegrees(280.46646 + t * (36_000.76983 + t * 0.0003032))
        val meanAnomaly = 357.52911 + t * (35_999.05029 - 0.0001537 * t)
        val eccentricity = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)
        val m = meanAnomaly.rad()
        val centre = sin(m) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
            sin(2 * m) * (0.019993 - 0.000101 * t) +
            sin(3 * m) * 0.000289
        val trueLongitude = meanLongitude + centre
        val omega = 125.04 - 1_934.136 * t
        val apparentLongitude = trueLongitude - 0.00569 - 0.00478 * sin(omega.rad())
        val meanObliquity = 23.0 + (26.0 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60.0) / 60.0
        val obliquity = meanObliquity + 0.00256 * cos(omega.rad())
        val declination = asin(sin(obliquity.rad()) * sin(apparentLongitude.rad()))

        // Equation of time, in minutes.
        val y = tan(obliquity.rad() / 2).let { it * it }
        val l0 = meanLongitude.rad()
        val equationOfTime = 4.0 * Math.toDegrees(
            y * sin(2 * l0) - 2 * eccentricity * sin(m) +
                4 * eccentricity * y * sin(m) * cos(2 * l0) -
                0.5 * y * y * sin(4 * l0) - 1.25 * eccentricity * eccentricity * sin(2 * m)
        )

        // True solar time at the longitude, then the hour angle.
        val minutesOfDayUtc = ((epochMillis % MILLIS_PER_DAY_LONG + MILLIS_PER_DAY_LONG) % MILLIS_PER_DAY_LONG) / 60_000.0
        val trueSolarMinutes = positiveModulo(minutesOfDayUtc + equationOfTime + 4.0 * lng, 1_440.0)
        val hourAngle = (trueSolarMinutes / 4.0 - 180.0).rad()

        val latRad = lat.rad()
        val cosZenith = sin(latRad) * sin(declination) + cos(latRad) * cos(declination) * cos(hourAngle)
        val zenith = atan2(kotlin.math.sqrt((1 - cosZenith * cosZenith).coerceAtLeast(0.0)), cosZenith)
        return 90.0 - Math.toDegrees(zenith)
    }

    private fun Double.rad() = this * PI / 180.0

    private fun normalizeDegrees(value: Double) = positiveModulo(value, 360.0)

    private fun positiveModulo(value: Double, modulus: Double) = value - modulus * floor(value / modulus)

    private const val MILLIS_PER_DAY = 86_400_000.0
    private const val MILLIS_PER_DAY_LONG = 86_400_000L
    private const val UNIX_EPOCH_JULIAN_DAY = 2_440_587.5
    private const val J2000 = 2_451_545.0
}
