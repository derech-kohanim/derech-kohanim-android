package com.abaye.derechkohanim.ui.components

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abaye.derechkohanim.ui.theme.DerechKohanimTheme

/**
 * Switches a map screen's cards and controls to the dark palette while the map shows its night
 * look, as Waze does, so a bright card never glares over a dark map at night. Outside night (or
 * with no map look state, e.g. in previews) the app's own theme applies unchanged.
 */
@Composable
fun NightAwareTheme(content: @Composable () -> Unit) {
    val night = LocalMapLookState.current?.night?.collectAsStateWithLifecycle()?.value ?: false
    if (night) {
        DerechKohanimTheme(darkTheme = true, content = content)
    } else {
        content()
    }
}
