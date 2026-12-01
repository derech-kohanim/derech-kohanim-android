package com.abaye.derechkohanim.data.model

/**
 * The user's choice of map look. [AUTO] (the default) shows the day map between sunrise and sunset
 * at the map's location and the night map otherwise, like Waze; [DAY] and [NIGHT] force one look.
 * It only affects the map itself, not the rest of the interface (see [ThemePreference]).
 */
enum class MapLookPreference {
    AUTO,
    DAY,
    NIGHT,
}
