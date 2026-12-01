package com.abaye.derechkohanim.service

import dagger.hilt.android.qualifiers.ApplicationContext
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.ConnectionResult
import android.content.Context
import com.abaye.derechkohanim.analytics.Analytics
import com.abaye.derechkohanim.data.local.SessionStore
import com.abaye.derechkohanim.data.model.MapProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves and publishes the EFFECTIVE map provider - the renderer `DkMap` actually draws with -
 * from three inputs:
 *
 *  - the user's [MapProvider] setting (AUTOMATIC / GOOGLE / OPENFREEMAP),
 *  - whether the current network is NetFree ([NetFreeDetector]),
 *  - whether the Google map failed to load this session ([reportGoogleMapLoadFailed]).
 *
 * Resolution:
 *  - GOOGLE / OPENFREEMAP force that renderer, always.
 *  - AUTOMATIC uses Google, and switches to OpenFreeMap as soon as the Google map has failed to
 *    load, on any network: NetFree, another filter (Rimon, Etrog and the like), a captive portal,
 *    or a device without Google Play services. An empty map is always worse than OpenFreeMap.
 *    So Google keeps being used whenever it actually works, even on NetFree.
 *  - A device without usable Google Play services never tries Google at all.
 *
 * Users reported an empty map on Android 13 and on a Galaxy S24 (2026-11): the fallback used to
 * need NetFree to be detected as well, so any other filtered network was left with no map.
 *
 * The Google-failed flag is session-scoped and sticky: once Google fails we stay on OpenFreeMap
 * for the rest of the process, rather than flapping between renderers. NetFree detection is
 * kept for the analytics only.
 */
@Singleton
class MapProviderState @Inject constructor(
    @param:ApplicationContext context: Context,
    sessionStore: SessionStore,
    netFreeDetector: NetFreeDetector,
    connectivity: Connectivity,
    private val analytics: Analytics,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Whether the current network is NetFree. Starts false (fail-open) until the probe runs. */
    private val netFree = MutableStateFlow(false)

    /** Sticky for the session: the Google map failed to load while it was the active provider. */
    private val googleFailed = MutableStateFlow(!playServicesUsable(context))

    val effective: StateFlow<MapProvider> =
        combine(
            sessionStore.snapshots.map { it.mapProvider }.distinctUntilChanged(),
            netFree,
            googleFailed,
        ) { setting, isNetFree, failed ->
            when (setting) {
                MapProvider.GOOGLE -> MapProvider.GOOGLE
                MapProvider.OPENFREEMAP -> MapProvider.OPENFREEMAP
                MapProvider.AUTOMATIC -> if (failed) MapProvider.OPENFREEMAP else MapProvider.GOOGLE
            }
        }.stateIn(scope, SharingStarted.Eagerly, MapProvider.GOOGLE)

    init {
        // Re-probe NetFree whenever connectivity changes. online() seeds with the current state,
        // so this also performs the initial detection at startup.
        scope.launch {
            connectivity.online().collect {
                netFree.value = netFreeDetector.isNetFree()
            }
        }
        // Report a real AUTOMATIC-mode fallback to OpenFreeMap once per transition (not when the
        // user has forced OPENFREEMAP outright). No PII: just that the fallback engaged.
        scope.launch {
            var wasFallback = false
            effective.collect { eff ->
                val fallback = eff == MapProvider.OPENFREEMAP && googleFailed.value
                if (fallback && !wasFallback) {
                    analytics.track("map_provider_fallback", mapOf("netfree" to netFree.value))
                }
                wasFallback = fallback
            }
        }
    }

    /** Called by the Google renderer when its map does not report loaded within the timeout. */
    fun reportGoogleMapLoadFailed() {
        googleFailed.value = true
    }

    /**
     * Called by the Google renderer when its map reports loaded. Intentionally does NOT clear
     * [googleFailed]: the flag is sticky for the session so the provider never flaps, and a late
     * onMapLoaded arriving just after the timeout must not bounce the user back to Google.
     */
    fun reportGoogleMapLoaded() {
        // No-op by design; see kdoc.
    }
}

/** Google Maps needs Google Play services; without them the Google map can only stay empty. */
private fun playServicesUsable(context: Context): Boolean = runCatching {
    GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
}.getOrDefault(true)
