package com.example.strvaa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.strvaa.domain.DemoRouteGenerator
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.WeeklyGoal
import com.example.strvaa.tracking.DailyStepMath
import com.example.strvaa.tracking.DailyStepState
import com.example.strvaa.tracking.HealthConnectAvailability
import com.example.strvaa.tracking.HealthConnectUiState
import com.example.strvaa.ui.components.DailyStepHistoryChart
import com.example.strvaa.ui.components.GoalProgressRing
import com.example.strvaa.ui.components.HeatmapCanvas
import com.example.strvaa.ui.components.StreakCalendarGrid
import com.example.strvaa.ui.components.StrvaaIcons
import com.example.strvaa.ui.components.styleSwatchColor
import com.example.strvaa.ui.theme.StrvaaColors
import com.example.strvaa.ui.theme.StrvaaTheme
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StatsScreen(
    sessions: List<RunSession>,
    weeklyGoal: WeeklyGoal,
    dailySteps: DailyStepState,
    unit: DistanceUnit,
    preferredStyle: PathStyle,
    contentPadding: PaddingValues,
    onEditGoal: () -> Unit,
    onRequestStepPermission: () -> Unit,
    onEditDailyStepGoal: () -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenHeatmap: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSteps: () -> Unit = {},
    healthConnectState: HealthConnectUiState = HealthConnectUiState(),
    onOpenCollage: () -> Unit = {},
    onConnectHealthConnect: () -> Unit = {},
    onSyncHealthConnect: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onRestoreBackup: () -> Unit = {},
) {
    val streak = remember(sessions) { GeoMath.computeStreaks(sessions) }
    val records = remember(sessions) { GeoMath.computePersonalRecords(sessions) }
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    var stepHistoryDays by remember { mutableIntStateOf(7) }
    val stepHistorySummary = remember(dailySteps, sessions, stepHistoryDays) {
        DailyStepMath.buildHistorySummary(dailySteps, sessions, daysCount = stepHistoryDays)
    }
    val todaySteps = remember(dailySteps.todaySteps, sessions) {
        DailyStepMath.effectiveTodaySteps(dailySteps.todaySteps, sessions)
    }
    val stepProgress = (todaySteps.toFloat() / dailySteps.dailyGoal.coerceAtLeast(1))
        .coerceIn(0f, 1f)
    val sevenDayAvg = remember(dailySteps.historyByDay) {
        val entries = dailySteps.historyByDay.entries
            .sortedByDescending { it.key }
            .take(7)
        if (entries.isEmpty()) null else entries.map { it.value }.average().roundToInt()
    }

    val distProgress = (streak.weeklyDistanceMeters / weeklyGoal.distanceMeters.coerceAtLeast(1.0))
        .toFloat()
        .coerceIn(0f, 1f)
    val sessProgress = (streak.weeklySessionsCount.toFloat() / weeklyGoal.sessionsCount.coerceAtLeast(1))
        .coerceIn(0f, 1f)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "title") {
            Text(
                text = "Stats & Goals",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        // Today's Steps Card
        item(key = "daily_steps") {
            StatsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Today's Steps",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = when {
                                !dailySteps.hasSensor -> "No hardware step sensor · showing recorded sessions"
                                !dailySteps.isPermissionGranted -> "Allow activity access for all-day tracking"
                                else -> "All-day hardware counter · updates on open & widget"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onOpenSteps) {
                            Text("Details")
                        }
                        TextButton(onClick = onEditDailyStepGoal) {
                            Text("Edit")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    GoalProgressRing(
                        progress = stepProgress,
                        color = StrvaaColors.StartMint,
                        centerLabel = "${(stepProgress * 100f).roundToInt()}%",
                        centerSub = "GOAL",
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = numberFmt.format(todaySteps),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.Black,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = "of ${numberFmt.format(dailySteps.dailyGoal)} goal",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        val remaining = (dailySteps.dailyGoal - todaySteps).coerceAtLeast(0)
                        Text(
                            text = if (remaining == 0) {
                                "Goal reached!"
                            } else {
                                "${numberFmt.format(remaining)} to go"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (remaining == 0) StrvaaColors.StartMint else StrvaaColors.Blaze,
                            maxLines = 1,
                        )
                        if (sevenDayAvg != null) {
                            Text(
                                text = "Avg: ${numberFmt.format(sevenDayAvg)} / day",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (dailySteps.hasSensor && !dailySteps.isPermissionGranted) {
                    FilledTonalButton(
                        onClick = onRequestStepPermission,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enable step counter")
                    }
                }
            }
        }

        // 7 / 30-Day Daily Step History & Streaks Card
        item(key = "daily_step_history") {
            StatsCard {
                DailyStepHistoryChart(
                    summary = stepHistorySummary,
                    daysCount = stepHistoryDays,
                    onSelectDaysCount = { stepHistoryDays = it },
                )
            }
        }

        // Weekly Goal Card
        item(key = "goal") {
            StatsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Weekly Goal",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Last 7 days",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onEditGoal) {
                        Text("Edit")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GoalProgressRing(
                            progress = distProgress,
                            color = StrvaaColors.Blaze,
                            centerLabel = "${(distProgress * 100f).roundToInt()}%",
                            centerSub = unit.shortLabel.uppercase(),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${Formatters.formatDistanceValue(streak.weeklyDistanceMeters, unit)} / ${Formatters.formatShortMeters(weeklyGoal.distanceMeters, unit)}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Distance",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GoalProgressRing(
                            progress = sessProgress,
                            color = StrvaaColors.StartMint,
                            centerLabel = "${streak.weeklySessionsCount}/${weeklyGoal.sessionsCount}",
                            centerSub = "DONE",
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (streak.weeklySessionsCount >= weeklyGoal.sessionsCount) {
                                "Goal reached"
                            } else {
                                "${weeklyGoal.sessionsCount - streak.weeklySessionsCount} left"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Activities",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Streaks & Calendar Card
        item(key = "streaks") {
            StatsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(StrvaaColors.Blaze.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = StrvaaIcons.Flame,
                                contentDescription = null,
                                tint = StrvaaColors.Blaze,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "${streak.currentStreakDays}-day streak",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Best: ${streak.bestStreakDays} days · Last 5 weeks",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                StreakCalendarGrid(days = streak.calendarDays)
            }
        }

        // Personal Heatmap Card
        item(key = "heatmap") {
            val routeCount = remember(sessions) { sessions.count { it.points.size >= 2 } }
            StatsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = StrvaaIcons.Layers,
                            contentDescription = null,
                            tint = StrvaaColors.Blaze,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                text = "Personal Heatmap",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (routeCount == 0) {
                                    "Save paths to layer your repeated routes"
                                } else {
                                    "$routeCount ${if (routeCount == 1) "route" else "routes"} overlaid"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(
                            enabled = routeCount > 0,
                            onClick = onOpenCollage,
                        ) {
                            Text("Collage")
                        }
                        TextButton(
                            enabled = routeCount > 0,
                            onClick = onOpenHeatmap,
                        ) {
                            Text("Expand")
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(enabled = routeCount > 0, onClick = onOpenHeatmap),
                ) {
                    HeatmapCanvas(
                        sessions = sessions,
                        alignAtStart = false,
                        style = preferredStyle,
                        interactive = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (routeCount == 0) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "No routes recorded yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.65f),
                            )
                        }
                    }
                }
            }
        }

        // Personal Records Card
        item(key = "records") {
            StatsCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = StrvaaIcons.Trophy,
                        contentDescription = null,
                        tint = StrvaaColors.ZoneSteady,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text(
                            text = "Personal Records",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (records.includesDemoOnly) {
                            Text(
                                text = "Showing demo sessions until you record a real path",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                RecordRow(
                    label = "Longest distance",
                    value = records.longestDistance?.let { Formatters.formatDistance(it.value, unit) } ?: "--",
                    subtitle = records.longestDistance?.sessionTitle,
                    onClick = records.longestDistance?.let { entry -> { onOpenSession(entry.sessionId) } },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                RecordRow(
                    label = "Fastest avg pace",
                    value = records.fastestAvgSpeed?.let {
                        "${Formatters.formatPace(it.value.toFloat(), unit)} ${unit.paceLabel}"
                    } ?: "--",
                    subtitle = records.fastestAvgSpeed?.sessionTitle,
                    onClick = records.fastestAvgSpeed?.let { entry -> { onOpenSession(entry.sessionId) } },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                RecordRow(
                    label = "Fastest 1 km",
                    value = records.fastest1KmMs?.let { Formatters.formatDuration(it.value.toLong()) } ?: "--",
                    subtitle = records.fastest1KmMs?.sessionTitle,
                    onClick = records.fastest1KmMs?.let { entry -> { onOpenSession(entry.sessionId) } },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                RecordRow(
                    label = "Fastest 5 km",
                    value = records.fastest5KmMs?.let { Formatters.formatDuration(it.value.toLong()) } ?: "--",
                    subtitle = records.fastest5KmMs?.sessionTitle,
                    onClick = records.fastest5KmMs?.let { entry -> { onOpenSession(entry.sessionId) } },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                RecordRow(
                    label = "Most steps",
                    value = records.mostSteps?.let { numberFmt.format(it.value.roundToInt()) } ?: "--",
                    subtitle = records.mostSteps?.sessionTitle,
                    onClick = records.mostSteps?.let { entry -> { onOpenSession(entry.sessionId) } },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                RecordRow(
                    label = "Total calories",
                    value = if (records.totalCalories > 0) "${numberFmt.format(records.totalCalories)} kcal" else "--",
                    subtitle = null,
                    onClick = null,
                )
            }
        }

        // Health Connect Card
        item(key = "health_connect") {
            StatsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Health Connect",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val hcSubtitle = when (healthConnectState.availability) {
                            HealthConnectAvailability.UNAVAILABLE ->
                                "Not available on this device (requires Android 8.0+ & Health Connect)"
                            HealthConnectAvailability.UPDATE_REQUIRED ->
                                "Install or update Health Connect from Google Play to sync on-device"
                            HealthConnectAvailability.AVAILABLE -> when {
                                healthConnectState.isSyncing -> "Syncing workouts and daily steps…"
                                !healthConnectState.hasPermissions -> "Sync workouts & steps on-device with Google Fit, Samsung Health & watches"
                                else -> healthConnectState.lastSyncSummary ?: "Connected · Workouts auto-export on save"
                            }
                        }
                        Text(
                            text = hcSubtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val hcError = healthConnectState.lastError
                        if (!hcError.isNullOrBlank()) {
                            Text(
                                text = hcError,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                when (healthConnectState.availability) {
                    HealthConnectAvailability.AVAILABLE -> {
                        if (healthConnectState.hasPermissions) {
                            FilledTonalButton(
                                enabled = !healthConnectState.isSyncing,
                                onClick = onSyncHealthConnect,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (healthConnectState.isSyncing) "Syncing…" else "Sync now")
                            }
                        } else {
                            Button(
                                onClick = onConnectHealthConnect,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Connect Health Connect")
                            }
                        }
                    }

                    HealthConnectAvailability.UPDATE_REQUIRED -> {
                        FilledTonalButton(
                            onClick = onConnectHealthConnect,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Install Health Connect")
                        }
                    }

                    HealthConnectAvailability.UNAVAILABLE -> Unit
                }
            }
        }

        // Offline Backup & Restore Card
        item(key = "backup_restore") {
            StatsCard {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Offline Backup & Restore",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Save or restore all routes, pins, notes, settings, goals, and step history as a single local JSON file.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onExportBackup,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(StrvaaIcons.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export")
                    }
                    FilledTonalButton(
                        onClick = onRestoreBackup,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(StrvaaIcons.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun RecordRow(
    label: String,
    value: String,
    subtitle: String?,
    onClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (onClick != null) {
            Icon(
                imageVector = StrvaaIcons.ChevronRight,
                contentDescription = "Open record",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeatmapScreen(
    sessions: List<RunSession>,
    initialStyle: PathStyle,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var alignAtStart by remember { mutableStateOf(false) }
    var style by remember(initialStyle) { mutableStateOf(initialStyle) }

    val shownCount = remember(sessions, alignAtStart) {
        if (alignAtStart) {
            sessions.count { it.points.size >= 2 }
        } else {
            GeoMath.dominantGeographicCluster(sessions).size
        }
    }
    val totalCount = remember(sessions) { sessions.count { it.points.size >= 2 } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(StrvaaIcons.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Personal Heatmap",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = if (alignAtStart || shownCount == totalCount) {
                                "$shownCount ${if (shownCount == 1) "route" else "routes"} overlaid · Pinch to zoom"
                            } else {
                                "Showing $shownCount of $totalCount routes (nearest cluster)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Geographic vs Align-at-start toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(3.dp),
            ) {
                listOf(false to "Geographic", true to "Align at start").forEach { entry ->
                    val isAligned = entry.first
                    val label = entry.second
                    val selected = alignAtStart == isAligned
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                            .clickable { alignAtStart = isAligned }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (selected) StrvaaColors.Blaze else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Style picker
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PathStyle.entries, key = { it.name }) { option ->
                    val selected = option == style
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        modifier = Modifier
                            .clip(shape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.surface
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.outlineVariant,
                                shape = shape,
                            )
                            .clickable { style = option }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(styleSwatchColor(option))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            HeatmapCanvas(
                sessions = sessions,
                alignAtStart = alignAtStart,
                style = style,
                interactive = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 880)
@Composable
private fun StatsScreenPreview() {
    val now = remember { System.currentTimeMillis() }
    val samples = remember(now) {
        listOf(
            DemoRouteGenerator.buildSampleSession(ActivityMode.RUN, now - 3_600_000L).copy(
                id = "1",
                title = "Morning Park Loop",
                isDemo = false,
            ),
            DemoRouteGenerator.buildSampleSession(ActivityMode.WALK, now - 86_400_000L).copy(
                id = "2",
                title = "Evening Walk",
                isDemo = false,
            ),
            DemoRouteGenerator.buildSampleSession(ActivityMode.RUN, now - 2 * 86_400_000L).copy(
                id = "3",
                title = "Tempo Loop",
                isDemo = false,
            ),
        )
    }
    StrvaaTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StatsScreen(
                sessions = samples,
                weeklyGoal = WeeklyGoal(distanceMeters = 10_000.0, sessionsCount = 4),
                dailySteps = DailyStepState(
                    dayKey = GeoMath.localDayKey(now),
                    todaySteps = 4_820,
                    dailyGoal = 8_000,
                    historyByDay = mapOf(
                        GeoMath.localDayKey(now) - 1L to 9_120,
                        GeoMath.localDayKey(now) - 2L to 8_450,
                        GeoMath.localDayKey(now) - 3L to 6_500,
                        GeoMath.localDayKey(now) - 4L to 8_200,
                    ),
                    hasSensor = true,
                    isPermissionGranted = true,
                ),
                healthConnectState = HealthConnectUiState(
                    availability = HealthConnectAvailability.AVAILABLE,
                    hasPermissions = true,
                    lastSyncSummary = "Synced 3 workouts & 7 step days",
                ),
                unit = DistanceUnit.KM,
                preferredStyle = PathStyle.TRAIL,
                contentPadding = PaddingValues(0.dp),
                onEditGoal = {},
                onRequestStepPermission = {},
                onEditDailyStepGoal = {},
                onOpenSession = {},
                onOpenHeatmap = {},
            )
        }
    }
}
