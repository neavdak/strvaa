package com.example.strvaa.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.domain.WorkoutCoachLogic
import com.example.strvaa.model.CollageLayout
import com.example.strvaa.model.CollagePeriod
import com.example.strvaa.model.DailyStepHistorySummary
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.WorkoutPlan
import com.example.strvaa.model.WorkoutPlanType
import com.example.strvaa.ui.theme.StrvaaColors
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutPlanDialog(
    currentPlan: WorkoutPlan,
    unit: DistanceUnit,
    onConfirm: (WorkoutPlan) -> Unit,
    onDismiss: () -> Unit,
) {
    val unitMeters = if (unit == DistanceUnit.KM) GeoMath.METERS_PER_KM else GeoMath.METERS_PER_MILE
    var type by remember(currentPlan) { mutableStateOf(currentPlan.type) }
    var distUnits by remember(currentPlan, unit) {
        mutableFloatStateOf((currentPlan.targetDistanceMeters / unitMeters).toFloat().coerceIn(0.5f, 42f))
    }
    var paceSec by remember(currentPlan) {
        mutableFloatStateOf(currentPlan.targetPaceSecPerUnit.toFloat().coerceIn(180f, 900f))
    }
    var runSec by remember(currentPlan) {
        mutableFloatStateOf(currentPlan.runIntervalSec.toFloat().coerceIn(30f, 600f))
    }
    var walkSec by remember(currentPlan) {
        mutableFloatStateOf(currentPlan.walkIntervalSec.toFloat().coerceIn(30f, 300f))
    }
    var rounds by remember(currentPlan) {
        mutableFloatStateOf(currentPlan.intervalRounds.toFloat().coerceIn(2f, 20f))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Workout & Intervals") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Set a distance goal, target pace band, or walk/run intervals with offline voice cues.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (t in WorkoutPlanType.entries) {
                        SelectableChip(
                            label = t.label,
                            selected = type == t,
                            onClick = { type = t },
                        )
                    }
                }

                when (type) {
                    WorkoutPlanType.NONE -> {
                        Text(
                            text = "Open session with no target or interval timer.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    WorkoutPlanType.DISTANCE_GOAL -> {
                        SectionLabel("Quick presets")
                        val presets = if (unit == DistanceUnit.KM) {
                            listOf(1f to "1 km", 3f to "3 km", 5f to "5 km", 10f to "10 km")
                        } else {
                            listOf(1f to "1 mi", 2f to "2 mi", 3.1f to "5K", 6.2f to "10K")
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (p in presets) {
                                SelectableChip(
                                    label = p.second,
                                    selected = kotlin.math.abs(distUnits - p.first) < 0.08f,
                                    onClick = { distUnits = p.first },
                                    accent = StrvaaColors.StartMint,
                                )
                            }
                        }
                        SliderSettingRow(
                            label = "Target distance",
                            valueText = String.format(Locale.US, "%.1f %s", distUnits, unit.shortLabel),
                            value = distUnits,
                            range = 0.5f..25f,
                            onValueChange = { distUnits = (it * 2f).roundToInt() / 2f },
                            onValueChangeFinished = {},
                        )
                    }

                    WorkoutPlanType.PACE_TARGET -> {
                        SectionLabel("Target pace (${unit.paceLabel})")
                        val presets = if (unit == DistanceUnit.KM) {
                            listOf(270 to "4:30", 330 to "5:30", 390 to "6:30", 540 to "9:00 walk")
                        } else {
                            listOf(420 to "7:00", 510 to "8:30", 600 to "10:00", 840 to "14:00 walk")
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (p in presets) {
                                SelectableChip(
                                    label = p.second,
                                    selected = kotlin.math.abs(paceSec.roundToInt() - p.first) <= 8,
                                    onClick = { paceSec = p.first.toFloat() },
                                    accent = StrvaaColors.StartMint,
                                )
                            }
                        }
                        SliderSettingRow(
                            label = "Target pace",
                            valueText = "${WorkoutCoachLogic.formatPaceSeconds(paceSec.roundToInt())} ${unit.paceLabel}",
                            value = paceSec,
                            range = 180f..900f,
                            onValueChange = { paceSec = ((it / 10f).roundToInt() * 10).toFloat() },
                            onValueChangeFinished = {},
                        )
                        Text(
                            text = "Voice cue nudges you if pace drifts more than ±20s ${unit.paceLabel}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    WorkoutPlanType.INTERVALS -> {
                        SectionLabel("Presets")
                        val presets = listOf(
                            Triple(60, 120, 6) to "Beginner 1m/2m",
                            Triple(120, 60, 6) to "2m Run / 1m Walk",
                            Triple(180, 60, 5) to "3m / 1m ×5",
                            Triple(240, 60, 4) to "4m / 1m ×4",
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (p in presets) {
                                val r = p.first.first
                                val w = p.first.second
                                val n = p.first.third
                                SelectableChip(
                                    label = p.second,
                                    selected = runSec.roundToInt() == r && walkSec.roundToInt() == w && rounds.roundToInt() == n,
                                    onClick = {
                                        runSec = r.toFloat()
                                        walkSec = w.toFloat()
                                        rounds = n.toFloat()
                                    },
                                    accent = StrvaaColors.StartMint,
                                )
                            }
                        }
                        SliderSettingRow(
                            label = "Run phase",
                            valueText = WorkoutCoachLogic.formatShortClock(runSec.roundToInt()),
                            value = runSec,
                            range = 30f..480f,
                            onValueChange = { runSec = ((it / 15f).roundToInt() * 15).toFloat() },
                            onValueChangeFinished = {},
                        )
                        SliderSettingRow(
                            label = "Walk recovery",
                            valueText = WorkoutCoachLogic.formatShortClock(walkSec.roundToInt()),
                            value = walkSec,
                            range = 30f..300f,
                            onValueChange = { walkSec = ((it / 15f).roundToInt() * 15).toFloat() },
                            onValueChangeFinished = {},
                        )
                        SliderSettingRow(
                            label = "Rounds",
                            valueText = "${rounds.roundToInt()}× (${((runSec + walkSec) * rounds / 60f).roundToInt()} min)",
                            value = rounds,
                            range = 2f..15f,
                            onValueChange = { rounds = it.roundToInt().toFloat() },
                            onValueChangeFinished = {},
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        WorkoutPlan(
                            type = type,
                            targetDistanceMeters = distUnits * unitMeters,
                            targetPaceSecPerUnit = paceSec.roundToInt(),
                            paceToleranceSec = 20,
                            runIntervalSec = runSec.roundToInt(),
                            walkIntervalSec = walkSec.roundToInt(),
                            intervalRounds = rounds.roundToInt(),
                        )
                    )
                },
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(if (type == WorkoutPlanType.NONE) "Clear plan" else "Apply plan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun TrimRouteDialog(
    session: RunSession,
    unit: DistanceUnit,
    weightKg: Float,
    onConfirmTrim: (startFraction: Float, endFraction: Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var range by remember(session.id) { mutableStateOf(0f..1f) }
    val previewSession = remember(session, range) {
        GeoMath.trimSession(session, range.start, range.endInclusive, weightKg)
    }
    val hasChange = range.start > 0.005f || range.endInclusive < 0.995f

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trim Route") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Cut extra start/end tails (like forgetting to stop tracking in a car).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                PathDesignCanvas(
                    points = previewSession.points,
                    style = session.style,
                    mode = session.mode,
                    unit = unit,
                    options = session.renderOptions.copy(showStreetMap = false, showGrid = false),
                    pins = previewSession.pins,
                    isIndoor = session.isIndoor,
                    interactive = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                )

                RangeSlider(
                    value = range,
                    onValueChange = { next ->
                        if (next.endInclusive - next.start >= 0.05f) {
                            range = next
                        }
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = StrvaaColors.Blaze,
                        activeTrackColor = StrvaaColors.Blaze,
                    ),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Start: ${(range.start * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "End: ${(range.endInclusive * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    CompactStat("New Distance", Formatters.formatDistance(previewSession.distanceMeters, unit))
                    CompactStat("Duration", Formatters.formatDuration(previewSession.durationMs))
                    CompactStat("Points", "${previewSession.points.size}/${session.points.size}")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = hasChange && previewSession.points.size >= 2,
                onClick = { onConfirmTrim(range.start, range.endInclusive) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Save trim")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollagePosterDialog(
    sessions: List<RunSession>,
    initialStyle: PathStyle,
    unit: DistanceUnit,
    isBusy: Boolean,
    onSave: (List<RunSession>, CollagePeriod, CollageLayout, PathStyle) -> Unit,
    onShare: (List<RunSession>, CollagePeriod, CollageLayout, PathStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    var period by remember { mutableStateOf(CollagePeriod.THIS_MONTH) }
    var layout by remember { mutableStateOf(CollageLayout.GRID) }
    var style by remember(initialStyle) { mutableStateOf(initialStyle) }

    val matched = remember(sessions, period) {
        GeoMath.sessionsForCollagePeriod(sessions, period)
    }
    val totalDist = remember(matched) { matched.sumOf { it.distanceMeters } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Route Collage Poster") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Generate a 9:16 wallpaper or Story poster combining your routes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                SectionLabel("Time period")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (p in CollagePeriod.entries) {
                        SelectableChip(
                            label = p.label,
                            selected = period == p,
                            onClick = { period = p },
                        )
                    }
                }

                SectionLabel("Layout")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (l in CollageLayout.entries) {
                        val selected = layout == l
                        val shape = RoundedCornerShape(12.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(
                                    if (selected) StrvaaColors.Blaze.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) StrvaaColors.Blaze else MaterialTheme.colorScheme.outlineVariant,
                                    shape = shape,
                                )
                                .clickable { layout = l }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = l.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) StrvaaColors.Blaze else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (l == CollageLayout.GRID) "Individual tiles" else "Overlaid art",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                SectionLabel("Poster theme")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (st in PathStyle.entries) {
                        SelectableChip(
                            label = st.label,
                            selected = style == st,
                            onClick = { style = st },
                            accent = styleSwatchColor(st),
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = if (matched.isEmpty()) {
                        "No routes recorded in ${period.label.lowercase()} yet."
                    } else {
                        "${matched.size} ${if (matched.size == 1) "route" else "routes"} · ${Formatters.formatDistance(totalDist, unit)}"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (matched.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else StrvaaColors.StartMint,
                )

                if (isBusy) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = StrvaaColors.Blaze,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        enabled = !isBusy && matched.isNotEmpty(),
                        onClick = { onSave(matched, period, layout, style) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(StrvaaIcons.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save")
                    }
                    Button(
                        enabled = !isBusy && matched.isNotEmpty(),
                        onClick = { onShare(matched, period, layout, style) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(StrvaaIcons.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
fun DailyStepHistoryChart(
    summary: DailyStepHistorySummary,
    daysCount: Int,
    onSelectDaysCount: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val goalColor = StrvaaColors.StartMint
    val barColor = StrvaaColors.Blaze
    val emptyBarColor = MaterialTheme.colorScheme.surfaceVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val goalLineColor = goalColor.copy(alpha = 0.55f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Step History",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${summary.currentGoalStreakDays}-day goal streak · Avg ${numberFmt.format(summary.averageSteps)}/day",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for (opt in listOf(7, 30)) {
                    val selected = daysCount == opt
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) StrvaaColors.Blaze else Color.Transparent)
                            .clickable { onSelectDaysCount(opt) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "${opt}D",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        val maxVal = max(
            summary.days.maxOfOrNull { it.steps } ?: 0,
            summary.days.firstOrNull()?.goal ?: 8_000,
        ).coerceAtLeast(1_000)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
        ) {
            val count = summary.days.size.coerceAtLeast(1)
            val gap = if (count <= 7) 12.dp.toPx() else 3.dp.toPx()
            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
            val topPad = 8.dp.toPx()
            val usableH = (size.height - topPad).coerceAtLeast(10f)

            val goalVal = summary.days.firstOrNull()?.goal ?: 8_000
            val goalY = topPad + usableH * (1f - (goalVal.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f))
            drawLine(
                color = goalLineColor,
                start = Offset(0f, goalY),
                end = Offset(size.width, goalY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )

            summary.days.forEachIndexed { idx, day ->
                val x = idx * (barW + gap)
                val frac = (day.steps.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val barH = max(if (day.steps > 0) 4.dp.toPx() else 3.dp.toPx(), usableH * frac)
                val top = topPad + usableH - barH
                val color = when {
                    day.steps <= 0 -> emptyBarColor
                    day.steps >= day.goal -> goalColor
                    day.isToday -> barColor
                    else -> barColor.copy(alpha = 0.65f)
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, top),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
        }

        if (summary.days.size <= 7) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                for (day in summary.days) {
                    Text(
                        text = day.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = if (day.isToday) StrvaaColors.Blaze else labelColor,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "30 days ago",
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                )
                Text(
                    text = "Best: ${numberFmt.format(summary.bestSteps)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = StrvaaColors.StartMint,
                )
                Text(
                    text = "Today",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = StrvaaColors.Blaze,
                )
            }
        }
    }
}
