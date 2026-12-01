package com.abaye.derechkohanim.core

/**
 * Decides when a manoeuvre is spoken, the way Waze does it: a few announcements per manoeuvre,
 * each at a distance that depends on the speed, never a countdown of every distance rung.
 *
 * Each manoeuvre has three stages: an early heads-up, a near reminder, and "now". A stage is said
 * at most once, and a stage that was skipped (the driver was already closer than it when the
 * manoeuvre came up, e.g. right after the previous turn) is never said late. So the driver hears
 * only the stage that matches where they are, and the spoken distance is the real distance at
 * that moment, rounded to a distance the voice pack can say.
 */
class ManeuverAnnouncer {

    enum class Stage { EARLY, NEAR, NOW }

    /** The highest stage already said, per manoeuvre index. */
    private val said = mutableMapOf<Int, Stage>()

    fun reset() = said.clear()

    /**
     * Returns the distance to speak (a rung of [RUNGS_METERS], 0 for "now") when manoeuvre
     * [index] should be announced at [distanceMeters] while moving at [speedMps], or null.
     */
    fun decide(index: Int, distanceMeters: Double, speedMps: Double): Int? {
        val stage = stageFor(distanceMeters, speedMps) ?: return null
        val previous = said[index]
        if (previous != null && previous >= stage) return null
        said[index] = stage
        return if (stage == Stage.NOW) 0 else spokenRung(distanceMeters)
    }

    /** Marks [index] as fully announced, e.g. a manoeuvre the driver has already passed. */
    fun markDone(index: Int) {
        said[index] = Stage.NOW
    }

    companion object {
        /** The distances the voice pack can say, longest first. */
        val RUNGS_METERS = listOf(800, 500, 300, 200, 100, 50)

        private const val FAST_MPS = 22.0 // ~80 km/h
        private const val MEDIUM_MPS = 14.0 // ~50 km/h
        // A spoken instruction takes two to three seconds, so "now" starts about four seconds
        // before the turn; the 2026-12-01 drive showed 2.5 s finishing at the corner itself.
        private const val NOW_SECONDS = 4.0
        private const val NOW_MIN_METERS = 40.0
        /** A distance may be rounded up to a rung by this much, so 270 m is said as 300. */
        private const val ROUND_UP_FACTOR = 1.15

        fun earlyMeters(speedMps: Double): Double = when {
            speedMps >= FAST_MPS -> 800.0
            speedMps >= MEDIUM_MPS -> 500.0
            else -> 300.0
        }

        fun nearMeters(speedMps: Double): Double = when {
            speedMps >= FAST_MPS -> 300.0
            speedMps >= MEDIUM_MPS -> 200.0
            else -> 100.0
        }

        fun nowMeters(speedMps: Double): Double = maxOf(NOW_MIN_METERS, speedMps * NOW_SECONDS)

        fun stageFor(distanceMeters: Double, speedMps: Double): Stage? = when {
            distanceMeters <= nowMeters(speedMps) -> Stage.NOW
            distanceMeters <= nearMeters(speedMps) -> Stage.NEAR
            distanceMeters <= earlyMeters(speedMps) -> Stage.EARLY
            else -> null
        }

        /** The longest rung not much longer than [distanceMeters]; the shortest rung below that. */
        fun spokenRung(distanceMeters: Double): Int =
            RUNGS_METERS.firstOrNull { it <= distanceMeters * ROUND_UP_FACTOR } ?: RUNGS_METERS.last()
    }
}
