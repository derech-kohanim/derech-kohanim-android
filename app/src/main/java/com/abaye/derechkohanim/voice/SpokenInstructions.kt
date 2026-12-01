package com.abaye.derechkohanim.voice

import android.content.Context
import android.content.res.Configuration
import com.abaye.derechkohanim.data.model.Language
import com.abaye.derechkohanim.data.model.RouteEventType
import com.abaye.derechkohanim.ui.screens.nav.Announcement
import java.util.Locale

/**
 * Turns an announcement's structured parts into what the player says: the clip keys and the
 * fallback sentence. The sentence is assembled from the parts, never taken from the banner text.
 *
 * It lives beside the player (not in the screen) so the drive is spoken whether or not the
 * navigation screen is showing.
 */
object SpokenInstructions {

    fun build(context: Context, announcement: Announcement): SpokenInstruction {
        val cue = announcement.cue
        return when {
            cue != null -> SpokenInstruction(
                clipKeys = VoiceInstruction.cueClipKeys(cue, announcement.bucketMeters),
                text = VoicePhrase.cue(context, cue, announcement.bucketMeters),
                urgent = announcement.urgent,
            )
            announcement.maneuverAction != null -> SpokenInstruction(
                clipKeys = VoiceInstruction.maneuverClipKeys(
                    announcement.maneuverAction,
                    announcement.bucketMeters,
                    announcement.street,
                    announcement.exitNumber,
                ),
                text = VoicePhrase.maneuver(
                    context,
                    announcement.maneuverAction,
                    announcement.bucketMeters,
                    announcement.street,
                    announcement.exitNumber,
                ),
                urgent = announcement.urgent,
            )
            else -> {
                val kind = announcement.eventType ?: RouteEventType.HAZARD
                SpokenInstruction(
                    clipKeys = VoiceInstruction.eventClipKeys(kind, announcement.bucketMeters),
                    text = VoicePhrase.event(context, kind, announcement.eventTitle, announcement.bucketMeters),
                    urgent = announcement.urgent,
                )
            }
        }
    }

    /**
     * A context whose resources are in the app's chosen [language]. The application context
     * follows the system locale on Android versions before per-app languages, so the phrases are
     * resolved against an explicit configuration instead.
     */
    fun localizedContext(context: Context, language: Language): Context {
        val config = Configuration(context.resources.configuration)
        config.setLocale(Locale.forLanguageTag(language.tag))
        return context.createConfigurationContext(config)
    }
}
