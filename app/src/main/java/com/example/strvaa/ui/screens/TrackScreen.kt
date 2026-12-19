package com.example.strvaa.ui.screens

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.strvaa.domain.DemoRouteGenerator
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.WorkoutCoachLogic
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.GpsSignalStatus
import com.example.strvaa.model.IntervalPhase
import com.example.strvaa.model.PathRenderOptions
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.TrackingState
import com.example.strvaa.model.TrackingStatus
import com.example.strvaa.model.WorkoutPlanType
import com.example.strvaa.ui.components.PathDesignCanvas
import com.example.strvaa.ui.components.StrvaaIcons
import com.example.strvaa.ui.components.styleSwatchColor
import com.example.strvaa.ui.theme.StrvaaColors
import com.example.strvaa.ui.theme.StrvaaTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun TrackScreen(
    state: TrackingState,
    unit: DistanceUnit,
    style: PathStyle,
    renderOptions: PathRenderOptions,
    onSelectMode: (ActivityMode) -> Unit,
    onSetIndoor: (Boolean) -> Unit,
    onToggleUnit: () -> Unit,
    onToggleStreetMap: () -> Unit,
    onOpenDesign: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDropPin: () -> Unit,
    onClearGhost: () -> Unit,
    onSetPocketLocked: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStartDemo: () -> Unit,
    onSkipCountdown: () -> Unit,
    onCancelCountdown: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    autoDetectActive: Boolean = false,
    onOpenWorkoutPlan: () -> Unit = {},
) {
    val isDark = isSystemInDarkTheme()
    val overlayBg = if (isDark) Color(0xC20E141D) else Color(0xD9FFFFFF)
    val overlayFg = if (isDark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val isLocked = state.isActive && state.isPocketLocked
    val canChangeMode = !state.isActive && state.countdownSeconds == null
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "STRVAA",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.4.sp,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(StrvaaColors.Blaze)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ModeTogglePill(
                        selected = state.mode,
                        enabled = canChangeMode,
                        onSelect = onSelectMode,
                    )
                    Surface(
                        onClick = onToggleUnit,
                        enabled = !isLocked,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = unit.shortLabel.uppercase(),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                    Surface(
                        onClick = onOpenSettings,
                        enabled = !isLocked,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Box(
                            modifier = Modifier.size(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = StrvaaIcons.Settings,
                                contentDescription = "Tracking settings",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Secondary row: GPS/Indoor toggle + active ghost chip
            if (canChangeMode || state.ghostTitle != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (canChangeMode) {
                        SourceTogglePill(
                            isIndoor = state.isIndoor,
                            onSelectIndoor = onSetIndoor,
                        )
                        val plan = state.workoutPlan
                        val planLabel = when (plan.type) {
                            WorkoutPlanType.NONE -> "Goal"
                            WorkoutPlanType.DISTANCE_GOAL -> Formatters.formatDistance(plan.targetDistanceMeters, unit)
                            WorkoutPlanType.PACE_TARGET -> "${WorkoutCoachLogic.formatPaceSeconds(plan.targetPaceSecPerUnit)} ${unit.paceLabel}"
                            WorkoutPlanType.INTERVALS -> "${plan.intervalRounds}× Int"
                        }
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (plan.isActivePlan) StrvaaColors.Blaze.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable(onClick = onOpenWorkoutPlan)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = planLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (plan.isActivePlan) StrvaaColors.Blaze else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (autoDetectActive) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(StrvaaColors.StartMint.copy(alpha = 0.16f))
                                    .clickable(onClick = onOpenSettings)
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(StrvaaColors.StartMint)
                                )
                                Text(
                                    text = "Auto on",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = StrvaaColors.StartMint,
                                )
                            }
                        }
                    }
                    val ghostTitle = state.ghostTitle
                    if (ghostTitle != null) {
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Follow: $ghostTitle",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (!isLocked) {
                                Icon(
                                    imageVector = StrvaaIcons.Close,
                                    contentDescription = "Clear ghost route",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable(onClick = onClearGhost),
                                )
                            }
                        }
                    }
                }
            }

            // Hero Path Design Canvas
            PathDesignCanvas(
                points = state.points,
                style = style,
                mode = state.mode,
                unit = unit,
                options = renderOptions,
                pins = state.pins,
                ghostPoints = state.ghostPoints,
                isIndoor = state.isIndoor,
                isLive = state.status == TrackingStatus.RECORDING,
                liveBearingDeg = state.currentBearingDeg,
                hasLiveBearing = state.hasBearing,
                interactive = !isLocked && (state.points.isNotEmpty() || state.ghostPoints.isNotEmpty()),
                emptyTitle = when {
                    state.status == TrackingStatus.IDLE && state.isIndoor -> "Indoor step tracking"
                    state.status == TrackingStatus.IDLE -> "Ready to trace your path"
                    state.status == TrackingStatus.RECORDING && state.isIndoor -> "Walk to draw indoors…"
                    state.status == TrackingStatus.RECORDING -> "Locking onto your position…"
                    state.isAutoPaused -> "Auto-paused"
                    else -> "Tracking paused"
                },
                emptySubtitle = when {
                    state.status == TrackingStatus.IDLE && state.isIndoor -> "Uses step counter & compass — no GPS needed"
                    state.status == TrackingStatus.IDLE -> "Tap Start outside or Demo to preview a live loop"
                    state.status == TrackingStatus.RECORDING && state.isIndoor -> "Hold your phone naturally while stepping"
                    state.status == TrackingStatus.RECORDING -> "Start walking or running to draw your route"
                    state.isAutoPaused -> "Start moving again to resume automatically"
                    else -> "Resume to continue recording your route"
                },
                topStartOverlay = {
                    GpsStatusPill(
                        state = state,
                        bg = overlayBg,
                        fg = overlayFg,
                    )
                },
                topEndOverlay = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!state.isIndoor) {
                            val mapOn = renderOptions.showStreetMap
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (mapOn) StrvaaColors.Blaze else overlayBg)
                                    .clickable(enabled = !isLocked, onClick = onToggleStreetMap),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = StrvaaIcons.MapLayer,
                                    contentDescription = if (mapOn) "Hide street map" else "Show street map",
                                    tint = if (mapOn) Color.White else overlayFg,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(overlayBg)
                                .clickable(enabled = !isLocked, onClick = onOpenDesign)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(styleSwatchColor(style))
                            )
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = overlayFg,
                            )
                        }
                    }
                },
                bottomEndOverlay = if (state.isActive && !isLocked) {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(overlayBg)
                                    .clickable(onClick = onOpenDropPin),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = StrvaaIcons.Pin,
                                    contentDescription = "Drop pin",
                                    tint = StrvaaColors.Blaze,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(overlayBg)
                                    .clickable { onSetPocketLocked(true) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = StrvaaIcons.Lock,
                                    contentDescription = "Pocket lock",
                                    tint = overlayFg,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )

            // Active Workout / Interval Coaching Banner
            val workoutStatus = state.workoutStatus
            if (state.isActive && workoutStatus != null) {
                val accent = when {
                    workoutStatus.isComplete -> StrvaaColors.StartMint
                    workoutStatus.intervalPhase == IntervalPhase.WALK -> Color(0xFF38BDF8)
                    workoutStatus.intervalPhase == IntervalPhase.RUN -> StrvaaColors.Blaze
                    workoutStatus.paceDeltaSec != null && kotlin.math.abs(workoutStatus.paceDeltaSec) <= workoutStatus.plan.paceToleranceSec -> StrvaaColors.StartMint
                    else -> StrvaaColors.Blaze
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .clickable(enabled = !isLocked, onClick = onOpenWorkoutPlan),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = workoutStatus.headline,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Black,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = accent,
                                maxLines = 1,
                            )
                            Text(
                                text = workoutStatus.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { workoutStatus.progressFraction.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = accent,
                            trackColor = accent.copy(alpha = 0.2f),
                        )
                    }
                }
            }

            // Live Telemetry Panel
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(22.dp),
                    ),
            ) {
                val emphasizeSteps = state.mode == ActivityMode.WALK || state.isIndoor
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = if (emphasizeSteps) Alignment.Top else Alignment.Bottom,
                    ) {
                        Column {
                            Text(
                                text = "DISTANCE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = Formatters.formatDistanceValue(state.distanceMeters, unit),
                                    style = MaterialTheme.typography.displayLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = unit.shortLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = StrvaaColors.Blaze,
                                    modifier = Modifier.padding(bottom = 7.dp),
                                )
                            }
                            if (emphasizeSteps) {
                                Text(
                                    text = "${numberFmt.format(state.steps)} steps",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = if (state.isActive) {
                                        StrvaaColors.StartMint
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = when {
                                    state.isAutoPaused -> "AUTO-PAUSED"
                                    state.status == TrackingStatus.PAUSED -> "PAUSED"
                                    else -> "DURATION"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.status == TrackingStatus.PAUSED) {
                                    StrvaaColors.ZoneSteady
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                text = Formatters.formatDuration(state.elapsedMs),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        SecondaryMetric(
                            label = "PACE ${unit.paceLabel.uppercase()}",
                            value = Formatters.formatPace(state.avgSpeedMps, unit),
                            modifier = Modifier.weight(1f),
                        )
                        SecondaryMetric(
                            label = unit.speedLabel.uppercase(),
                            value = Formatters.formatSpeed(state.currentSpeedMps, unit),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(0.85f),
                        )
                        if (emphasizeSteps) {
                            SecondaryMetric(
                                label = "CADENCE",
                                value = if (state.cadenceSpm > 0) "${state.cadenceSpm} spm" else "--",
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(0.95f),
                            )
                        } else {
                            SecondaryMetric(
                                label = if (state.cadenceSpm > 0) "${state.cadenceSpm} SPM" else "STEPS",
                                value = if (state.steps > 0 || state.isActive) numberFmt.format(state.steps) else "--",
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(0.95f),
                            )
                        }
                        SecondaryMetric(
                            label = "HEADING",
                            value = if (state.hasBearing) Formatters.formatBearing(state.currentBearingDeg) else "--",
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.weight(1.1f),
                        )
                    }
                }
            }

            // Action Controls
            when {
                isLocked -> {
                    HoldToUnlockButton(onUnlock = { onSetPocketLocked(false) })
                }

                state.status == TrackingStatus.IDLE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onStart,
                            enabled = state.countdownSeconds == null,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StrvaaColors.Blaze,
                                contentColor = Color.White,
                            ),
                            contentPadding = PaddingValues(vertical = 16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                        ) {
                            Icon(
                                imageVector = StrvaaIcons.Play,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (state.isIndoor) "Start Indoor" else "Start ${state.mode.label}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }

                        FilledTonalButton(
                            onClick = onStartDemo,
                            enabled = state.countdownSeconds == null,
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.height(58.dp),
                        ) {
                            Icon(
                                imageVector = StrvaaIcons.Sparkle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Demo",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                state.status == TrackingStatus.RECORDING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onPause,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                        ) {
                            Icon(
                                imageVector = StrvaaIcons.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Pause",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }

                        Button(
                            onClick = onFinish,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StrvaaColors.Blaze,
                                contentColor = Color.White,
                            ),
                            contentPadding = PaddingValues(horizontal = 22.dp),
                            modifier = Modifier.height(58.dp),
                        ) {
                            Icon(
                                imageVector = StrvaaIcons.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Finish",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = onResume,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StrvaaColors.StartMint,
                                contentColor = Color(0xFF002114),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                        ) {
                            Icon(
                                imageVector = StrvaaIcons.Play,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Resume",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }

                        Button(
                            onClick = onFinish,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StrvaaColors.Blaze,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                        ) {
                            Icon(
                                imageVector = StrvaaIcons.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Finish",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        }

        // Full-screen 3-2-1 Countdown Overlay
        val countdown = state.countdownSeconds
        if (countdown != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE00B0F14))
                    .pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Text(
                        text = "GET READY · ${if (state.isIndoor) "INDOOR" else "GPS"}",
                        style = MaterialTheme.typography.labelLarge.copy(
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = StrvaaColors.BlazeSoft,
                    )
                    Text(
                        text = countdown.toString(),
                        fontSize = 108.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = onCancelCountdown,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = onSkipCountdown,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StrvaaColors.Blaze),
                        ) {
                            Text("Skip")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldToUnlockButton(onUnlock: () -> Unit) {
    var progress by remember { mutableFloatStateOf(0f) }
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        progress = 0f
                        var unlocked = false
                        coroutineScope {
                            val holdJob = launch {
                                val start = SystemClock.elapsedRealtime()
                                val holdMs = 700L
                                while (true) {
                                    val frac = ((SystemClock.elapsedRealtime() - start).toFloat() / holdMs)
                                        .coerceIn(0f, 1f)
                                    progress = frac
                                    if (frac >= 1f) {
                                        unlocked = true
                                        onUnlock()
                                        break
                                    }
                                    delay(16.milliseconds)
                                }
                            }
                            tryAwaitRelease()
                            holdJob.cancel()
                            if (!unlocked) progress = 0f
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (progress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(StrvaaColors.Blaze.copy(alpha = 0.85f))
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = StrvaaIcons.Lock,
                contentDescription = null,
                tint = if (progress > 0.45f) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Hold to unlock",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (progress > 0.45f) Color.White else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ModeTogglePill(
    selected: ActivityMode,
    enabled: Boolean,
    onSelect: (ActivityMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(3.dp)
            .alpha(if (enabled) 1f else 0.65f),
    ) {
        for (mode in ActivityMode.entries) {
            val isSelected = mode == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                label = "modeBg",
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(bg)
                    .clickable(enabled = enabled) { onSelect(mode) }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (mode == ActivityMode.RUN) StrvaaIcons.Run else StrvaaIcons.Walk,
                    contentDescription = null,
                    tint = if (isSelected) StrvaaColors.Blaze else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun SourceTogglePill(
    isIndoor: Boolean,
    onSelectIndoor: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(2.dp),
    ) {
        val items = listOf(false to "GPS", true to "Indoor")
        for (entry in items) {
            val selected = isIndoor == entry.first
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .clickable { onSelectIndoor(entry.first) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = entry.second,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (selected) StrvaaColors.Blaze else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GpsStatusPill(
    state: TrackingState,
    bg: Color,
    fg: Color,
) {
    val (dotColor, label) = when {
        state.isDemo -> Color(0xFF38BDF8) to if (state.status == TrackingStatus.PAUSED) "Demo · Done" else "Demo · Live"
        state.isAutoPaused -> StrvaaColors.ZoneSteady to "Auto-paused"
        state.isIndoor -> Color(0xFFA78BFA) to "Indoor · Steps"
        state.status == TrackingStatus.IDLE && state.gpsStatus == GpsSignalStatus.NO_PERMISSION ->
            StrvaaColors.FinishCoral to "Location off"
        state.status == TrackingStatus.IDLE -> StrvaaColors.StartMint to "GPS Ready"
        state.isAutoDetected && state.gpsStatus == GpsSignalStatus.GOOD -> StrvaaColors.StartMint to "Auto · GPS"
        state.isAutoDetected && state.gpsStatus == GpsSignalStatus.WEAK -> StrvaaColors.ZoneSteady to "Auto · Weak GPS"
        state.isAutoDetected -> StrvaaColors.StartMint to "Auto · Searching"
        state.gpsStatus == GpsSignalStatus.GOOD -> StrvaaColors.StartMint to "GPS Locked"
        state.gpsStatus == GpsSignalStatus.WEAK -> StrvaaColors.ZoneSteady to "Weak GPS"
        else -> StrvaaColors.ZoneSteady to "Searching GPS"
    }

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
        )
    }
}

@Composable
private fun SecondaryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
) {
    Column(modifier = modifier, horizontalAlignment = horizontalAlignment) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 780)
@Composable
private fun TrackScreenActivePreview() {
    val sample = remember { DemoRouteGenerator.buildSampleSession(ActivityMode.RUN) }
    val slice = remember(sample) { sample.points.take(54) }
    StrvaaTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            TrackScreen(
                state = TrackingState(
                    status = TrackingStatus.RECORDING,
                    mode = ActivityMode.RUN,
                    points = slice,
                    pins = sample.pins.take(1),
                    elapsedMs = 318_000L,
                    distanceMeters = slice.last().distanceFromStartMeters,
                    steps = 860,
                    currentSpeedMps = 3.25f,
                    currentBearingDeg = 48f,
                    hasBearing = true,
                    gpsStatus = GpsSignalStatus.GOOD,
                ),
                unit = DistanceUnit.KM,
                style = PathStyle.TRAIL,
                renderOptions = PathRenderOptions(),
                onSelectMode = {},
                onSetIndoor = {},
                onToggleUnit = {},
                onToggleStreetMap = {},
                onOpenDesign = {},
                onOpenSettings = {},
                onOpenDropPin = {},
                onClearGhost = {},
                onSetPocketLocked = {},
                onStart = {},
                onStartDemo = {},
                onSkipCountdown = {},
                onCancelCountdown = {},
                onPause = {},
                onResume = {},
                onFinish = {},
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 780)
@Composable
private fun TrackScreenIdleLightPreview() {
    StrvaaTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            TrackScreen(
                state = TrackingState(),
                unit = DistanceUnit.KM,
                style = PathStyle.TRAIL,
                renderOptions = PathRenderOptions(),
                autoDetectActive = true,
                onSelectMode = {},
                onSetIndoor = {},
                onToggleUnit = {},
                onToggleStreetMap = {},
                onOpenDesign = {},
                onOpenSettings = {},
                onOpenDropPin = {},
                onClearGhost = {},
                onSetPocketLocked = {},
                onStart = {},
                onStartDemo = {},
                onSkipCountdown = {},
                onCancelCountdown = {},
                onPause = {},
                onResume = {},
                onFinish = {},
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 780)
@Composable
private fun TrackScreenWalkPreview() {
    val sample = remember { DemoRouteGenerator.buildSampleSession(ActivityMode.WALK) }
    val slice = remember(sample) { sample.points.take(40) }
    StrvaaTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            TrackScreen(
                state = TrackingState(
                    status = TrackingStatus.RECORDING,
                    mode = ActivityMode.WALK,
                    points = slice,
                    elapsedMs = 684_000L,
                    distanceMeters = slice.last().distanceFromStartMeters,
                    steps = 1_420,
                    currentSpeedMps = 1.45f,
                    currentBearingDeg = 120f,
                    hasBearing = true,
                    gpsStatus = GpsSignalStatus.GOOD,
                ),
                unit = DistanceUnit.KM,
                style = PathStyle.TRAIL,
                renderOptions = PathRenderOptions(),
                onSelectMode = {},
                onSetIndoor = {},
                onToggleUnit = {},
                onToggleStreetMap = {},
                onOpenDesign = {},
                onOpenSettings = {},
                onOpenDropPin = {},
                onClearGhost = {},
                onSetPocketLocked = {},
                onStart = {},
                onStartDemo = {},
                onSkipCountdown = {},
                onCancelCountdown = {},
                onPause = {},
                onResume = {},
                onFinish = {},
            )
        }
    }
}
