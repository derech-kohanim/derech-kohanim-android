package com.abaye.derechkohanim.ui.screens.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.abaye.derechkohanim.R
import com.abaye.derechkohanim.core.Formatters
import com.abaye.derechkohanim.ui.components.DkBadge
import com.abaye.derechkohanim.ui.components.DkBadgeTone
import com.abaye.derechkohanim.ui.components.DkButton
import com.abaye.derechkohanim.ui.components.DkButtonVariant
import com.abaye.derechkohanim.ui.components.DkIconButton
import com.abaye.derechkohanim.ui.icons.maneuverGlyph
import com.abaye.derechkohanim.ui.icons.maneuverLabelRes
import com.abaye.derechkohanim.ui.screens.report.ReportIcon
import com.abaye.derechkohanim.ui.theme.DkTheme

/*
 * The drive screen's cards, compact like Waze's, so the map keeps most of the screen
 * (the 2026-12-01 test drive: "the top and bottom cards take a lot of height").
 */

/** The "then" strip is shown only when the turn after next follows closely. */
private const val THEN_VISIBLE_METERS = 300.0

/**
 * The next manoeuvre: arrow, distance and the action onto the street, in a short card. A tap
 * opens the route steps and what is on the route; a long press repeats the instruction aloud.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CompactManeuverCard(
    state: NavigationState,
    onOpen: () -> Unit,
    onRepeat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = DkTheme.colors
    val onBanner = colors.primaryContrast
    val maneuver = state.nextManeuver ?: state.currentManeuver
    val hint = stringResource(R.string.cd_repeat_instruction_hint)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DkTheme.radius.lg))
            .combinedClickable(onClick = onOpen, onLongClick = onRepeat)
            .semantics { contentDescription = hint },
        shape = RoundedCornerShape(DkTheme.radius.lg),
        color = colors.primary,
        contentColor = onBanner,
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = DkTheme.spacing.s3, vertical = DkTheme.spacing.s2),
            ) {
                if (maneuver != null) {
                    val glyph = maneuverGlyph(maneuver.action)
                    Icon(
                        imageVector = glyph.icon,
                        contentDescription = stringResource(maneuverLabelRes(maneuver.action)),
                        tint = onBanner,
                        modifier = Modifier
                            .size(DkTheme.spacing.s10)
                            .rotate(glyph.rotationDegrees),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = DkTheme.spacing.s3),
                ) {
                    Text(
                        text = Formatters.distance(context, state.distanceToManeuverMeters),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = onBanner,
                        maxLines = 1,
                    )
                    if (maneuver != null) {
                        val action = stringResource(maneuverLabelRes(maneuver.action))
                        Text(
                            text = maneuver.street?.let { "$action · $it" } ?: action,
                            style = MaterialTheme.typography.titleMedium,
                            color = onBanner.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            val lanes = maneuver?.lanes
            if (!lanes.isNullOrEmpty() && state.distanceToManeuverMeters <= LANES_VISIBLE_METERS) {
                LanesRow(
                    lanes = lanes,
                    modifier = Modifier.padding(
                        start = DkTheme.spacing.s3,
                        end = DkTheme.spacing.s3,
                        bottom = DkTheme.spacing.s2,
                    ),
                )
            }
            state.secondManeuver
                ?.takeIf { it.distanceMeters <= THEN_VISIBLE_METERS }
                ?.let { second ->
                    val glyph = maneuverGlyph(second.action)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DkTheme.spacing.s2),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.primaryHover)
                            .padding(horizontal = DkTheme.spacing.s3, vertical = DkTheme.spacing.s1),
                    ) {
                        Text(
                            text = stringResource(R.string.nav_then_short),
                            style = MaterialTheme.typography.labelMedium,
                            color = onBanner.copy(alpha = 0.85f),
                        )
                        Icon(
                            imageVector = glyph.icon,
                            contentDescription = null,
                            tint = onBanner,
                            modifier = Modifier
                                .size(DkTheme.spacing.s5)
                                .rotate(glyph.rotationDegrees),
                        )
                        Text(
                            text = stringResource(maneuverLabelRes(second.action)) +
                                (second.street?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = onBanner,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
        }
    }
}

/**
 * The bottom bar: one line (arrival time, then time and distance left) between the mute button
 * and a handle. A tap opens the actions drawer above it, like Waze's bottom sheet.
 */
@Composable
internal fun DriveBottomBar(
    state: NavigationState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onOpenSteps: () -> Unit,
    onMarkProblem: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    muteModifier: Modifier = Modifier,
    stepsModifier: Modifier = Modifier,
    flagModifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = DkTheme.colors
    Surface(
        shape = RoundedCornerShape(DkTheme.radius.lg),
        color = colors.surface,
        border = BorderStroke(Dp.Hairline, colors.border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            AnimatedVisibility(visible = expanded) {
                Column {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(DkTheme.spacing.s2),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(DkTheme.spacing.s3),
                    ) {
                        DkButton(
                            text = stringResource(R.string.nav_steps_button),
                            onClick = onOpenSteps,
                            variant = DkButtonVariant.Secondary,
                            leadingIcon = Icons.AutoMirrored.Filled.List,
                            modifier = stepsModifier.weight(1f),
                        )
                        DkButton(
                            text = stringResource(R.string.nav_voice_short),
                            onClick = onOpenVoiceSettings,
                            variant = DkButtonVariant.Secondary,
                            leadingIcon = Icons.Filled.RecordVoiceOver,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(DkTheme.spacing.s2),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = DkTheme.spacing.s3, end = DkTheme.spacing.s3, bottom = DkTheme.spacing.s3),
                    ) {
                        DkButton(
                            text = stringResource(R.string.nav_mark_problem),
                            onClick = onMarkProblem,
                            variant = DkButtonVariant.Secondary,
                            leadingIcon = ReportIcon,
                            modifier = flagModifier.weight(1f),
                        )
                        DkButton(
                            text = stringResource(R.string.nav_stop),
                            onClick = onStop,
                            variant = DkButtonVariant.Danger,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    HorizontalDivider(thickness = Dp.Hairline, color = colors.border)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DkTheme.spacing.s2, vertical = DkTheme.spacing.s1),
            ) {
                MuteButton(
                    muted = state.muted,
                    onToggle = onToggleMute,
                    onLongPress = onOpenVoiceSettings,
                    modifier = muteModifier,
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(DkTheme.radius.md))
                        .combinedClickableSimple(onToggleExpanded)
                        .padding(vertical = DkTheme.spacing.s1),
                ) {
                    Text(
                        text = Formatters.arrivalTime(state.durationRemainingSeconds),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.text,
                    )
                    Text(
                        text = stringResource(
                            R.string.nav_drive_summary,
                            Formatters.duration(context, state.durationRemainingSeconds),
                            Formatters.distance(context, state.distanceRemainingMeters),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.trafficDelaySeconds > 60) colors.warning else colors.textMuted,
                    )
                }
                DkIconButton(
                    icon = if (expanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                    contentDescription = stringResource(
                        if (expanded) R.string.nav_fewer_actions else R.string.nav_more_actions,
                    ),
                    onClick = onToggleExpanded,
                )
            }
        }
    }
}

/**
 * The simulator's controls in one short row: previous step, play or pause, next step, the
 * playback speed (a tap moves to the next speed) and restart.
 */
@Composable
internal fun SimulationStrip(
    paused: Boolean,
    speed: Int,
    onTogglePause: () -> Unit,
    onRestart: () -> Unit,
    onPreviousStep: () -> Unit,
    onNextStep: () -> Unit,
    onSetSpeed: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val speeds = listOf(1, 2, 4, 8)
    val speedLabel = stringResource(R.string.nav_simulation_speed)
    Surface(
        shape = RoundedCornerShape(DkTheme.radius.lg),
        color = DkTheme.colors.surfaceOverlay,
        border = BorderStroke(Dp.Hairline, DkTheme.colors.accent),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = DkTheme.spacing.s2),
        ) {
            DkBadge(text = stringResource(R.string.nav_simulation_short), tone = DkBadgeTone.Warning)
            Spacer(Modifier.weight(1f))
            DkIconButton(
                icon = Icons.Filled.SkipPrevious,
                contentDescription = stringResource(R.string.nav_previous_step),
                onClick = onPreviousStep,
                mirrorInRtl = true,
            )
            DkIconButton(
                icon = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription = stringResource(
                    if (paused) R.string.nav_simulation_play else R.string.nav_simulation_pause,
                ),
                onClick = onTogglePause,
            )
            DkIconButton(
                icon = Icons.Filled.SkipNext,
                contentDescription = stringResource(R.string.nav_next_step),
                onClick = onNextStep,
                mirrorInRtl = true,
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(DkTheme.radius.md))
                    .combinedClickableSimple { onSetSpeed(speeds[(speeds.indexOf(speed) + 1) % speeds.size]) }
                    .padding(horizontal = DkTheme.spacing.s3, vertical = DkTheme.spacing.s2)
                    .semantics { contentDescription = speedLabel },
            ) {
                Text(
                    text = stringResource(R.string.nav_simulation_speed_value, speed),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                    fontWeight = FontWeight.Bold,
                    color = DkTheme.colors.accent,
                )
            }
            DkIconButton(
                icon = Icons.Filled.Replay,
                contentDescription = stringResource(R.string.nav_simulation_restart),
                onClick = onRestart,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableSimple(onClick: () -> Unit): Modifier =
    combinedClickable(onClick = onClick)
