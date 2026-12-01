package com.abaye.derechkohanim.service

import com.abaye.derechkohanim.core.SunPosition
import com.abaye.derechkohanim.data.local.SessionStore
import com.abaye.derechkohanim.data.model.LatLng
import com.abaye.derechkohanim.data.model.MapLookPreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Publishes whether the map should draw its night look, for every screen that shows a map.
 *
 *  - [MapLookPreference.DAY] / [MapLookPreference.NIGHT] force a look.
 *  - [MapLookPreference.AUTO] follows the sun: night from sunset to sunrise at the last place a map
 *    was shown ([noteLocation]), or at a fixed point in Israel until one is known. The sun position
 *    is computed on the device ([SunPosition]); nothing goes to the network.
 *
 * The clock is only polled while a map is collecting [night] (WhileSubscribed), so nothing ticks in
 * the background once the app leaves the map screens.
 */
@Singleton
class MapLookState @Inject constructor(
    sessionStore: SessionStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Where the sun is judged from, rounded so a moving car does not re-emit on every fix. */
    private val place = MutableStateFlow(ISRAEL_FALLBACK)

    private val clock = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(CLOCK_TICK_MS)
        }
    }

    val night: StateFlow<Boolean> =
        combine(
            sessionStore.snapshots.map { it.mapLook }.distinctUntilChanged(),
            place,
            clock,
        ) { look, at, now -> resolveNight(look, at, now) }
            .distinctUntilChanged()
            .stateIn(
                scope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                resolveNight(MapLookPreference.AUTO, ISRAEL_FALLBACK, System.currentTimeMillis()),
            )

    /** Called by the map with the point it shows, so AUTO uses the local sunrise and sunset. */
    fun noteLocation(location: LatLng) {
        // A tenth of a degree (about 10 km) moves sunset by well under a minute.
        place.value = LatLng(
            (location.lat * 10).roundToInt() / 10.0,
            (location.lng * 10).roundToInt() / 10.0,
        )
    }

    companion object {
        /** Jerusalem: the sun reference until a map has reported where it is. */
        val ISRAEL_FALLBACK = LatLng(31.78, 35.22)

        private const val CLOCK_TICK_MS = 60_000L
        private const val STOP_TIMEOUT_MS = 5_000L

        fun resolveNight(look: MapLookPreference, at: LatLng, epochMillis: Long): Boolean = when (look) {
            MapLookPreference.DAY -> false
            MapLookPreference.NIGHT -> true
            MapLookPreference.AUTO -> SunPosition.isNight(at.lat, at.lng, epochMillis)
        }
    }
}
