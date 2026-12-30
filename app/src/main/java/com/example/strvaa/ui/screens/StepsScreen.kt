package com.example.strvaa.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.RunSession
import com.example.strvaa.tracking.DailyStepMath
import com.example.strvaa.tracking.DailyStepState
import com.example.strvaa.tracking.DayStepBar
import com.example.strvaa.tracking.HalfHourBar
import com.example.strvaa.tracking.HealthConnectAvailability
import com.example.strvaa.tracking.HealthConnectUiState
import com.example.strvaa.tracking.PeriodOtherStats
import com.example.strvaa.tracking.StepAnalytics
import com.example.strvaa.tracking.StepTrendTab
import com.example.strvaa.ui.components.StrvaaIcons
import com.example.strvaa.ui.theme.StrvaaTheme
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private val StepGreenBright = Color(0xFF43E039)
private val StepGreenDeep = Color(0xFF28B82A)
private val StepGreenDim = Color(0xFF1F4E20)
private val StepBlueBright = Color(0xFF33C4FF)
private val StepBlueDeep = Color(0xFF1590F2)
private val StepBlueGoalLine = Color(0xFF2CA8FF)
private val SundayRed = Color(0xFFEF5350)

// ---------------------------------------------------------------------------
// Screen 1: Daily Steps Hub (Samsung Health-style daily overview)
// ---------------------------------------------------------------------------

@Composable
fun StepsScreen(
    dailySteps: DailyStepState,
    sessions: List<RunSession>,
    unit: DistanceUnit,
    walkStrideMeters: Float,
    weightKg: Float,
    healthConnectState: HealthConnectUiState,
    contentPadding: PaddingValues,
    onEditDailyStepGoal: () -> Unit,
    onRequestStepPermission: () -> Unit,
    onOpenTrends: (StepTrendTab, Long) -> Unit,
    onConnectHealthConnect: () -> Unit,
    onSyncHealthConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val todayKey = remember(dailySteps.dayKey) { GeoMath.localDayKey(System.currentTimeMillis()) }
    var selectedDayKey by remember { mutableLongStateOf(todayKey) }
    var selectedSlotIndex by remember(selectedDayKey) { mutableStateOf<Int?>(null) }
    var showOverflow by remember { mutableStateOf(false) }

    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }

    val dayDetail = remember(dailySteps, sessions, selectedDayKey, walkStrideMeters, weightKg) {
        StepAnalytics.buildDayDetail(
            state = dailySteps,
            sessions = sessions,
            dayKey = selectedDayKey,
            walkStrideMeters = walkStrideMeters,
            weightKg = weightKg,
        )
    }

    val last7Days = remember(dailySteps, sessions, selectedDayKey, walkStrideMeters, weightKg) {
        StepAnalytics.buildDaysPeriod(
            state = dailySteps,
            sessions = sessions,
            endDayKey = selectedDayKey,
            walkStrideMeters = walkStrideMeters,
            weightKg = weightKg,
        )
    }

    val rawProgress = (dayDetail.steps.toFloat() / dayDetail.goal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(420),
        label = "stepProgress",
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header bar: Steps + Trends chart button + overflow menu
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Steps",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onOpenTrends(StepTrendTab.HOURS, selectedDayKey) }) {
                        Icon(
                            imageVector = StrvaaIcons.Stats,
                            contentDescription = "Steps trends",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(
                                imageVector = StrvaaIcons.MoreVert,
                                contentDescription = "More options",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Set daily target") },
                                onClick = {
                                    showOverflow = false
                                    onEditDailyStepGoal()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("View full trends") },
                                onClick = {
                                    showOverflow = false
                                    onOpenTrends(StepTrendTab.DAYS, selectedDayKey)
                                },
                            )
                            if (healthConnectState.availability != HealthConnectAvailability.UNAVAILABLE) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (healthConnectState.hasPermissions) {
                                                "Sync Health Connect steps"
                                            } else {
                                                "Connect Health Connect"
                                            }
                                        )
                                    },
                                    onClick = {
                                        showOverflow = false
                                        if (healthConnectState.hasPermissions) {
                                            onSyncHealthConnect()
                                        } else {
                                            onConnectHealthConnect()
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Date navigator pill: <  Mon, 21 Dec  >
        item(key = "date_nav") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = { selectedDayKey -= 1L },
                    enabled = selectedDayKey > todayKey - DailyStepMath.MAX_HISTORY_DAYS,
                ) {
                    Icon(
                        imageVector = StrvaaIcons.ChevronLeft,
                        contentDescription = "Previous day",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable(enabled = selectedDayKey != todayKey) {
                        selectedDayKey = todayKey
                    },
                ) {
                    Text(
                        text = StepAnalytics.formatDatePill(selectedDayKey, todayKey),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp),
                    )
                }

                val canGoNext = selectedDayKey < todayKey
                IconButton(
                    onClick = { if (canGoNext) selectedDayKey += 1L },
                    enabled = canGoNext,
                ) {
                    Icon(
                        imageVector = StrvaaIcons.ChevronRight,
                        contentDescription = "Next day",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (canGoNext) 1f else 0.3f,
                        ),
                    )
                }
            }
        }

        // Hero Daily Summary Card
        item(key = "hero_card") {
            StepsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column {
                        Text(
                            text = numberFmt.format(dayDetail.steps),
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 44.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = "steps",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        Text(
                            text = Formatters.formatDistance(dayDetail.distanceMeters, unit),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${numberFmt.format(dayDetail.calories)} kcal",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Rounded progress bar
                val barTrack = MaterialTheme.colorScheme.surfaceVariant
                val barBrush = if (dayDetail.goalMet) {
                    Brush.horizontalGradient(listOf(StepBlueDeep, StepBlueBright))
                } else {
                    Brush.horizontalGradient(listOf(StepGreenDeep, StepGreenBright))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(barTrack),
                ) {
                    if (animatedProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedProgress.coerceAtLeast(0.025f))
                                .clip(RoundedCornerShape(999.dp))
                                .background(barBrush),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "0",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onEditDailyStepGoal)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Icon(
                            imageVector = StrvaaIcons.Target,
                            contentDescription = "Daily step target",
                            tint = if (dayDetail.goalMet) StepBlueBright else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = numberFmt.format(dayDetail.goal),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (dayDetail.goalMet) StepBlueBright else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (dailySteps.hasSensor && !dailySteps.isPermissionGranted) {
                    FilledTonalButton(
                        onClick = onRequestStepPermission,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enable all-day step counter")
                    }
                }
            }
        }

        // "Steps by time of day" interactive 30-min bar card
        item(key = "time_of_day") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StepsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenTrends(StepTrendTab.HOURS, selectedDayKey) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Steps by time of day",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Icon(
                            imageVector = StrvaaIcons.ChevronRight,
                            contentDescription = "Open hourly trends",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    val inspectedSlot = selectedSlotIndex?.let { dayDetail.halfHourBars.getOrNull(it) }
                    if (inspectedSlot != null) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(
                                    SpanStyle(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                    )
                                ) {
                                    append("${numberFmt.format(inspectedSlot.steps)} steps ")
                                }
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                    append("(${inspectedSlot.rangeLabel})")
                                }
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                        )
                    } else {
                        val most = dayDetail.mostActiveSlot
                        Text(
                            text = if (most != null) {
                                "Most active period: ${most.rangeLabel}"
                            } else {
                                "Walk with Strvaa or sync Health Connect to see hourly breakdown"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HalfHourStepChart(
                        bars = dayDetail.halfHourBars,
                        selectedSlot = selectedSlotIndex,
                        onSelectSlot = { slot ->
                            selectedSlotIndex = if (selectedSlotIndex == slot) null else slot
                        },
                        onDragSlot = { slot -> selectedSlotIndex = slot },
                        showYAxis = false,
                        height = 148.dp,
                    )
                }

                // Right-aligned Updated timestamp (matches Samsung Health)
                Text(
                    text = StepAnalytics.formatUpdatedStamp(dailySteps.lastUpdatedMs),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                )
            }
        }

        // "Steps over last 7 days" card
        item(key = "last_7_days") {
            StepsCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenTrends(StepTrendTab.DAYS, selectedDayKey) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Steps over last 7 days",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        imageVector = StrvaaIcons.ChevronRight,
                        contentDescription = "Open daily trends",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }

                SevenDayOverviewChart(
                    bars = last7Days.bars,
                    averageSteps = last7Days.averageSteps,
                    selectedDayKey = selectedDayKey,
                    onSelectDay = { dk -> selectedDayKey = dk },
                )
            }
        }

        // Subtle Health Connect sync card so Samsung Health users can import past history + 30-min data
        if (healthConnectState.availability != HealthConnectAvailability.UNAVAILABLE) {
            item(key = "hc_steps_sync") {
                StepsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Sync historical steps",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = healthConnectState.lastSyncSummary
                                    ?: "Import past days & 30-min bars from Health Connect (Samsung Health)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        FilledTonalButton(
                            onClick = {
                                if (healthConnectState.hasPermissions) {
                                    onSyncHealthConnect()
                                } else {
                                    onConnectHealthConnect()
                                }
                            },
                            enabled = !healthConnectState.isSyncing,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                when {
                                    healthConnectState.isSyncing -> "Syncing…"
                                    healthConnectState.hasPermissions -> "Sync"
                                    else -> "Connect"
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Screen 2: Steps Trends Screen (Hours | Days | Weeks | Months)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepsTrendsScreen(
    dailySteps: DailyStepState,
    sessions: List<RunSession>,
    unit: DistanceUnit,
    walkStrideMeters: Float,
    weightKg: Float,
    initialTab: StepTrendTab,
    initialAnchorDayKey: Long,
    healthConnectState: HealthConnectUiState,
    onBack: () -> Unit,
    onEditDailyStepGoal: () -> Unit,
    onSyncHealthConnect: () -> Unit,
    onConnectHealthConnect: () -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val todayKey = remember(dailySteps.dayKey) { GeoMath.localDayKey(System.currentTimeMillis()) }
    val currentYear = remember(todayKey) { StepAnalytics.yearOf(todayKey) }

    var activeTab by remember { mutableStateOf(initialTab) }
    var hoursDayKey by remember { mutableLongStateOf(minOf(initialAnchorDayKey, todayKey)) }
    var daysEndKey by remember { mutableLongStateOf(minOf(initialAnchorDayKey, todayKey)) }
    var weeksAnchorKey by remember { mutableLongStateOf(minOf(initialAnchorDayKey, todayKey)) }
    var selectedYear by remember { mutableIntStateOf(StepAnalytics.yearOf(minOf(initialAnchorDayKey, todayKey))) }

    var selectedBarIndex by remember(activeTab, hoursDayKey, daysEndKey, weeksAnchorKey, selectedYear) {
        mutableStateOf<Int?>(null)
    }
    var zoomedIn by remember(activeTab) { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }

    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }

    val dayDetail = remember(dailySteps, sessions, hoursDayKey, walkStrideMeters, weightKg) {
        StepAnalytics.buildDayDetail(dailySteps, sessions, hoursDayKey, walkStrideMeters, weightKg)
    }
    val daysSummary = remember(dailySteps, sessions, daysEndKey, walkStrideMeters, weightKg) {
        StepAnalytics.buildDaysPeriod(dailySteps, sessions, daysEndKey, walkStrideMeters, weightKg)
    }
    val weeksSummary = remember(dailySteps, sessions, weeksAnchorKey, walkStrideMeters, weightKg) {
        StepAnalytics.buildWeeksPeriod(dailySteps, sessions, weeksAnchorKey, walkStrideMeters, weightKg)
    }
    val monthsSummary = remember(dailySteps, sessions, selectedYear, walkStrideMeters, weightKg) {
        StepAnalytics.buildMonthsPeriod(dailySteps, sessions, selectedYear, walkStrideMeters, weightKg)
    }

    val otherStats: PeriodOtherStats = remember(
        activeTab, dayDetail, daysSummary, weeksSummary, monthsSummary, dailySteps, sessions
    ) {
        when (activeTab) {
            StepTrendTab.HOURS -> StepAnalytics.computeOtherStats(
                state = dailySteps,
                allSessions = sessions,
                periodSessions = dayDetail.sessionsOnDay,
                periodTotalSteps = dayDetail.steps,
                periodTotalDistanceMeters = dayDetail.distanceMeters,
                periodTotalCalories = dayDetail.calories,
                daysAchieved = if (dayDetail.goalMet) 1 else 0,
                totalDays = 1,
            )
            StepTrendTab.DAYS -> StepAnalytics.computeOtherStats(
                state = dailySteps,
                allSessions = sessions,
                periodSessions = daysSummary.sessionsInPeriod,
                periodTotalSteps = daysSummary.totalSteps,
                periodTotalDistanceMeters = daysSummary.averageDistanceMeters * daysSummary.totalDays,
                periodTotalCalories = daysSummary.averageCalories * daysSummary.totalDays,
                daysAchieved = daysSummary.daysTargetAchieved,
                totalDays = daysSummary.totalDays,
            )
            StepTrendTab.WEEKS -> StepAnalytics.computeOtherStats(
                state = dailySteps,
                allSessions = sessions,
                periodSessions = weeksSummary.sessionsInPeriod,
                periodTotalSteps = weeksSummary.totalSteps,
                periodTotalDistanceMeters = weeksSummary.averageDistanceMeters * weeksSummary.totalDays,
                periodTotalCalories = weeksSummary.averageCalories * weeksSummary.totalDays,
                daysAchieved = weeksSummary.daysTargetAchieved,
                totalDays = weeksSummary.totalDays,
            )
            StepTrendTab.MONTHS -> StepAnalytics.computeOtherStats(
                state = dailySteps,
                allSessions = sessions,
                periodSessions = monthsSummary.sessionsInPeriod,
                periodTotalSteps = monthsSummary.totalSteps,
                periodTotalDistanceMeters = monthsSummary.averageDistanceMeters * monthsSummary.totalDays,
                periodTotalCalories = monthsSummary.averageCalories * monthsSummary.totalDays,
                daysAchieved = monthsSummary.daysTargetAchieved,
                totalDays = monthsSummary.totalDays,
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Steps",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = StrvaaIcons.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(imageVector = StrvaaIcons.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Set daily target") },
                                onClick = {
                                    showOverflow = false
                                    onEditDailyStepGoal()
                                },
                            )
                            if (healthConnectState.availability != HealthConnectAvailability.UNAVAILABLE) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (healthConnectState.hasPermissions) {
                                                "Sync Health Connect steps"
                                            } else {
                                                "Connect Health Connect"
                                            }
                                        )
                                    },
                                    onClick = {
                                        showOverflow = false
                                        if (healthConnectState.hasPermissions) {
                                            onSyncHealthConnect()
                                        } else {
                                            onConnectHealthConnect()
                                        }
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Segmented Tabs: Hours | Days | Weeks | Months
            item(key = "tabs") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (tab in StepTrendTab.entries) {
                        val selected = tab == activeTab
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { activeTab = tab },
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
            }

            // Main Analytics Card
            item(key = "analytics_card") {
                StepsCard {
                    when (activeTab) {
                        StepTrendTab.HOURS -> {
                            val inspected = selectedBarIndex?.let { dayDetail.halfHourBars.getOrNull(it) }
                            val headerText = if (inspected != null) {
                                "${dayDetail.dateLabel} ${inspected.rangeLabel}"
                            } else {
                                dayDetail.dateLabel
                            }
                            TrendCardHeader(
                                periodLabel = headerText,
                                canPrev = hoursDayKey > todayKey - DailyStepMath.MAX_HISTORY_DAYS,
                                canNext = hoursDayKey < todayKey,
                                onPrev = { hoursDayKey -= 1L },
                                onNext = { if (hoursDayKey < todayKey) hoursDayKey += 1L },
                                showArrows = inspected == null,
                            )

                            val shownSteps = inspected?.steps ?: dayDetail.steps
                            val shownDist = inspected?.distanceMeters ?: dayDetail.distanceMeters
                            val shownKcal = inspected?.calories ?: dayDetail.calories

                            TrendMetricBlock(
                                badgeLabel = null,
                                stepsText = numberFmt.format(shownSteps),
                                stepsColor = if (inspected != null) StepGreenBright else MaterialTheme.colorScheme.onSurface,
                                distanceText = Formatters.formatDistance(shownDist, unit),
                                caloriesText = "${numberFmt.format(shownKcal)} kcal",
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Box(modifier = Modifier.fillMaxWidth()) {
                                val displayedBars = remember(dayDetail.halfHourBars, zoomedIn) {
                                    if (!zoomedIn) {
                                        dayDetail.halfHourBars
                                    } else {
                                        // Zoom into active daytime window around non-zero slots (min 12 slots = 6h)
                                        val firstNz = dayDetail.halfHourBars.indexOfFirst { it.steps > 0 }
                                        val lastNz = dayDetail.halfHourBars.indexOfLast { it.steps > 0 }
                                        if (firstNz < 0 || lastNz < 0) {
                                            dayDetail.halfHourBars.subList(12, 42)
                                        } else {
                                            val start = (firstNz - 2).coerceAtLeast(0)
                                            val end = max(lastNz + 2, start + 11).coerceAtMost(47)
                                            dayDetail.halfHourBars.subList(start, end + 1)
                                        }
                                    }
                                }
                                HalfHourStepChart(
                                    bars = displayedBars,
                                    selectedSlot = selectedBarIndex,
                                    onSelectSlot = { slot ->
                                        selectedBarIndex = if (selectedBarIndex == slot) null else slot
                                    },
                                    onDragSlot = { slot -> selectedBarIndex = slot },
                                    showYAxis = true,
                                    height = 225.dp,
                                )
                                ZoomToggleButton(
                                    zoomedIn = zoomedIn,
                                    onClick = { zoomedIn = !zoomedIn },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(bottom = 26.dp, end = 2.dp),
                                )
                            }
                        }

                        StepTrendTab.DAYS -> {
                            val inspected = selectedBarIndex?.let { daysSummary.bars.getOrNull(it) }
                            TrendCardHeader(
                                periodLabel = daysSummary.rangeLabel,
                                canPrev = daysEndKey - 7L >= todayKey - DailyStepMath.MAX_HISTORY_DAYS,
                                canNext = daysEndKey < todayKey,
                                onPrev = { daysEndKey -= 7L },
                                onNext = { daysEndKey = minOf(todayKey, daysEndKey + 7L) },
                            )

                            TrendMetricBlock(
                                badgeLabel = inspected?.fullDateLabel ?: "Average",
                                stepsText = numberFmt.format(inspected?.steps ?: daysSummary.averageSteps),
                                stepsColor = when {
                                    inspected == null -> MaterialTheme.colorScheme.onSurface
                                    inspected.goalMet -> StepBlueBright
                                    else -> StepGreenBright
                                },
                                distanceText = Formatters.formatDistance(
                                    inspected?.distanceMeters ?: daysSummary.averageDistanceMeters,
                                    unit,
                                ),
                                caloriesText = "${numberFmt.format(inspected?.calories ?: daysSummary.averageCalories)} kcal",
                                detailRows = listOf(
                                    "Total steps" to numberFmt.format(daysSummary.totalSteps),
                                    "Days target achieved" to "${daysSummary.daysTargetAchieved}/${daysSummary.totalDays}",
                                ),
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Box(modifier = Modifier.fillMaxWidth()) {
                                PeriodBarChart(
                                    items = daysSummary.bars.map { b ->
                                        PeriodChartBar(
                                            value = b.steps,
                                            label = b.dayNumber,
                                            goalMet = b.goalMet,
                                            highlightLabelRed = b.isSunday,
                                        )
                                    },
                                    goal = daysSummary.goal,
                                    averageValue = daysSummary.averageSteps,
                                    showAvgLine = false,
                                    selectedIndex = selectedBarIndex,
                                    zoomedIn = zoomedIn,
                                    onSelectIndex = { idx ->
                                        selectedBarIndex = if (selectedBarIndex == idx) null else idx
                                    },
                                    onDragIndex = { idx -> selectedBarIndex = idx },
                                )
                                ZoomToggleButton(
                                    zoomedIn = zoomedIn,
                                    onClick = { zoomedIn = !zoomedIn },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(bottom = 26.dp, end = 2.dp),
                                )
                            }
                        }

                        StepTrendTab.WEEKS -> {
                            val inspected = selectedBarIndex?.let { weeksSummary.bars.getOrNull(it) }
                            TrendCardHeader(
                                periodLabel = weeksSummary.rangeLabel,
                                canPrev = weeksAnchorKey - 28L >= todayKey - DailyStepMath.MAX_HISTORY_DAYS,
                                canNext = weeksAnchorKey < todayKey,
                                onPrev = { weeksAnchorKey -= 28L },
                                onNext = { weeksAnchorKey = minOf(todayKey, weeksAnchorKey + 28L) },
                            )

                            TrendMetricBlock(
                                badgeLabel = inspected?.fullRangeLabel ?: "Average",
                                stepsText = numberFmt.format(inspected?.avgDailySteps ?: weeksSummary.averageSteps),
                                stepsColor = when {
                                    inspected == null -> MaterialTheme.colorScheme.onSurface
                                    inspected.goalMet -> StepBlueBright
                                    else -> StepGreenBright
                                },
                                distanceText = Formatters.formatDistance(
                                    inspected?.avgDistanceMeters ?: weeksSummary.averageDistanceMeters,
                                    unit,
                                ),
                                caloriesText = "${numberFmt.format(inspected?.avgCalories ?: weeksSummary.averageCalories)} kcal",
                                detailRows = listOf(
                                    "Total steps" to numberFmt.format(inspected?.totalSteps ?: weeksSummary.totalSteps),
                                    "Days target achieved" to if (inspected != null) {
                                        "${inspected.daysTargetAchieved}/${inspected.elapsedDays}"
                                    } else {
                                        "${weeksSummary.daysTargetAchieved}/${weeksSummary.totalDays}"
                                    },
                                ),
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Box(modifier = Modifier.fillMaxWidth()) {
                                PeriodBarChart(
                                    items = weeksSummary.bars.map { b ->
                                        PeriodChartBar(
                                            value = b.avgDailySteps,
                                            label = b.axisLabel,
                                            goalMet = b.goalMet,
                                        )
                                    },
                                    goal = weeksSummary.goal,
                                    averageValue = weeksSummary.averageSteps,
                                    showAvgLine = true,
                                    selectedIndex = selectedBarIndex,
                                    zoomedIn = zoomedIn,
                                    onSelectIndex = { idx ->
                                        selectedBarIndex = if (selectedBarIndex == idx) null else idx
                                    },
                                    onDragIndex = { idx -> selectedBarIndex = idx },
                                )
                                ZoomToggleButton(
                                    zoomedIn = zoomedIn,
                                    onClick = { zoomedIn = !zoomedIn },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(bottom = 26.dp, end = 2.dp),
                                )
                            }
                        }

                        StepTrendTab.MONTHS -> {
                            val inspected = selectedBarIndex?.let { monthsSummary.bars.getOrNull(it) }
                            TrendCardHeader(
                                periodLabel = monthsSummary.rangeLabel,
                                canPrev = selectedYear > currentYear - 2,
                                canNext = selectedYear < currentYear,
                                onPrev = { selectedYear -= 1 },
                                onNext = { if (selectedYear < currentYear) selectedYear += 1 },
                            )

                            val rows = buildList {
                                add("Total steps" to numberFmt.format(inspected?.totalSteps ?: monthsSummary.totalSteps))
                                add(
                                    "Days target achieved" to if (inspected != null) {
                                        "${inspected.daysTargetAchieved}/${inspected.elapsedDays}"
                                    } else {
                                        "${monthsSummary.daysTargetAchieved}/${monthsSummary.totalDays}"
                                    }
                                )
                                if (inspected == null) {
                                    monthsSummary.mostStepsDay?.let { most ->
                                        add("Day with most steps" to "${most.dateLabel} (${numberFmt.format(most.steps)})")
                                    }
                                    monthsSummary.fewestStepsDay?.let { fewest ->
                                        add("Day with fewest steps" to "${fewest.dateLabel} (${numberFmt.format(fewest.steps)})")
                                    }
                                }
                            }

                            TrendMetricBlock(
                                badgeLabel = inspected?.fullLabel ?: "Average",
                                stepsText = numberFmt.format(inspected?.avgDailySteps ?: monthsSummary.averageSteps),
                                stepsColor = when {
                                    inspected == null -> MaterialTheme.colorScheme.onSurface
                                    inspected.goalMet -> StepBlueBright
                                    else -> StepGreenBright
                                },
                                distanceText = Formatters.formatDistance(
                                    inspected?.avgDistanceMeters ?: monthsSummary.averageDistanceMeters,
                                    unit,
                                ),
                                caloriesText = "${numberFmt.format(inspected?.avgCalories ?: monthsSummary.averageCalories)} kcal",
                                detailRows = rows,
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Box(modifier = Modifier.fillMaxWidth()) {
                                PeriodBarChart(
                                    items = monthsSummary.bars.mapIndexed { idx, b ->
                                        PeriodChartBar(
                                            value = b.avgDailySteps,
                                            label = if (idx % 2 == 0) b.shortLabel else "",
                                            goalMet = b.goalMet,
                                        )
                                    },
                                    goal = monthsSummary.goal,
                                    averageValue = monthsSummary.averageSteps,
                                    showAvgLine = true,
                                    selectedIndex = selectedBarIndex,
                                    zoomedIn = zoomedIn,
                                    onSelectIndex = { idx ->
                                        selectedBarIndex = if (selectedBarIndex == idx) null else idx
                                    },
                                    onDragIndex = { idx -> selectedBarIndex = idx },
                                )
                                ZoomToggleButton(
                                    zoomedIn = zoomedIn,
                                    onClick = { zoomedIn = !zoomedIn },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(bottom = 26.dp, end = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            // "Other data from this period" section (matching Samsung Health bottom strip)
            item(key = "other_data") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Other data from this period",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item {
                            OtherPeriodTile(
                                icon = StrvaaIcons.Run,
                                title = "Exercise",
                                value = if (otherStats.exerciseCount > 0) {
                                    "${otherStats.exerciseCount} · ${Formatters.formatDuration(otherStats.exerciseDurationMs)}"
                                } else {
                                    "0 logged"
                                },
                                onClick = {
                                    val sid = otherStats.primarySessionId
                                    if (sid != null && otherStats.exerciseCount == 1) {
                                        onOpenSession(sid)
                                    } else {
                                        onOpenHistory()
                                    }
                                },
                            )
                        }
                        item {
                            OtherPeriodTile(
                                icon = StrvaaIcons.Route,
                                title = "Distance",
                                value = Formatters.formatDistance(otherStats.totalActiveDistanceMeters, unit),
                                onClick = null,
                            )
                        }
                        item {
                            OtherPeriodTile(
                                icon = StrvaaIcons.Target,
                                title = "Goal rate",
                                value = "${otherStats.goalCompletionPercent}% · ${otherStats.currentStepStreakDays}d",
                                onClick = onEditDailyStepGoal,
                            )
                        }
                        item {
                            OtherPeriodTile(
                                icon = StrvaaIcons.Flame,
                                title = "Active burn",
                                value = "${numberFmt.format(otherStats.totalCalories)} kcal",
                                onClick = null,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Shared Visual Components & Interactive Charts
// ---------------------------------------------------------------------------

@Composable
private fun StepsCard(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
private fun TrendCardHeader(
    periodLabel: String,
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    showArrows: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            if (showArrows) {
                IconButton(
                    onClick = onPrev,
                    enabled = canPrev,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = StrvaaIcons.ChevronLeft,
                        contentDescription = "Previous period",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (canPrev) 1f else 0.3f,
                        ),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = periodLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showArrows) {
                IconButton(
                    onClick = onNext,
                    enabled = canNext,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = StrvaaIcons.ChevronRight,
                        contentDescription = "Next period",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (canNext) 1f else 0.3f,
                        ),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        StepsMedallion(modifier = Modifier.size(56.dp))
    }
}

@Composable
private fun StepsMedallion(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1D4ED8), Color(0xFF06B6D4), Color(0xFF34D399))
                )
            )
            .border(2.dp, MaterialTheme.colorScheme.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = StrvaaIcons.Footsteps,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun TrendMetricBlock(
    badgeLabel: String?,
    stepsText: String,
    stepsColor: Color,
    distanceText: String,
    caloriesText: String,
    detailRows: List<Pair<String, String>> = emptyList(),
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (badgeLabel != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            ) {
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stepsText,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = stepsColor,
                maxLines = 1,
            )
            Text(
                text = "steps",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        Text(
            text = "$distanceText  |  $caloriesText",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (detailRows.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((label, value) in detailRows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomToggleButton(
    zoomedIn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
        tonalElevation = 2.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (zoomedIn) StrvaaIcons.ZoomOut else StrvaaIcons.ZoomIn,
                contentDescription = if (zoomedIn) "Zoom out chart" else "Zoom in chart",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun OtherPeriodTile(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: (() -> Unit)?,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .width(106.dp)
            .clip(RoundedCornerShape(18.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Interactive 30-minute ("Steps by time of day") bar chart supporting both tap & drag scrubbing.
 * Matches Samsung Health's green vertical bars + highlight needle & dimmed inactive bars.
 */
@Composable
private fun HalfHourStepChart(
    bars: List<HalfHourBar>,
    selectedSlot: Int?,
    onSelectSlot: (Int) -> Unit,
    onDragSlot: (Int) -> Unit,
    showYAxis: Boolean,
    height: Dp,
) {
    if (bars.isEmpty()) return
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val maxSteps = bars.maxOfOrNull { it.steps } ?: 0
    val axisMax = StepAnalytics.niceAxisMax(maxSteps, floor = 500)
    val yTicks = remember(axisMax) {
        listOf(axisMax, (axisMax * 2) / 3, axisMax / 3).distinct().filter { it > 0 }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(bars) {
                        detectTapGestures { offset ->
                            val idx = ((offset.x / size.width.coerceAtLeast(1)) * bars.size)
                                .toInt()
                                .coerceIn(0, bars.lastIndex)
                            onSelectSlot(bars[idx].slotIndex)
                        }
                    }
                    .pointerInput(bars) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val idx = ((change.position.x / size.width.coerceAtLeast(1)) * bars.size)
                                .toInt()
                                .coerceIn(0, bars.lastIndex)
                            onDragSlot(bars[idx].slotIndex)
                        }
                    },
            ) {
                val topPad = 10.dp.toPx()
                val bottomPad = 6.dp.toPx()
                val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val baseY = topPad + chartH

                // Horizontal grid lines when Y-axis is shown
                if (showYAxis) {
                    for (tick in yTicks) {
                        val y = baseY - (tick.toFloat() / axisMax) * chartH
                        drawLine(
                            color = axisColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }

                // Baseline X-axis
                drawLine(
                    color = axisColor,
                    start = Offset(0f, baseY),
                    end = Offset(size.width, baseY),
                    strokeWidth = 1.dp.toPx(),
                )

                val slotW = size.width / bars.size.coerceAtLeast(1)
                val barW = (slotW * 0.56f).coerceIn(2.5.dp.toPx(), 10.dp.toPx())
                val hasSelection = selectedSlot != null

                for (i in bars.indices) {
                    val bar = bars[i]
                    val centerX = slotW * (i + 0.5f)
                    val isSelected = selectedSlot == bar.slotIndex

                    // Vertical cursor line all the way to the top on selected bar
                    if (isSelected) {
                        drawLine(
                            color = StepGreenBright,
                            start = Offset(centerX, topPad),
                            end = Offset(centerX, baseY),
                            strokeWidth = 1.6.dp.toPx(),
                        )
                    }

                    if (bar.steps <= 0) continue

                    val frac = (bar.steps.toFloat() / axisMax.coerceAtLeast(1)).coerceIn(0.02f, 1f)
                    val barH = max(barW, chartH * frac)
                    val color = when {
                        !hasSelection -> StepGreenBright
                        isSelected -> StepGreenBright
                        else -> StepGreenDim
                    }

                    drawRoundRect(
                        color = color,
                        topLeft = Offset(centerX - barW / 2f, baseY - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                    )
                }
            }

            if (showYAxis) {
                for (tick in yTicks) {
                    val fracFromTop = 1f - (tick.toFloat() / axisMax)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 10.dp, bottom = 6.dp),
                    ) {
                        Text(
                            text = numberFmt.format(tick),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = labelColor,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(
                                    top = ((height - 16.dp) * fracFromTop - 1.dp).coerceAtLeast(0.dp),
                                ),
                        )
                    }
                }
            }
        }

        // X-axis time ticks: 12 AM, 6 AM, 12 PM, 6 PM, (h) (or start/mid/end when zoomed)
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (bars.size == DailyStepMath.HALF_HOUR_SLOTS) {
                Text("12 AM", style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text("6 AM", style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text("12 PM", style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text("6 PM", style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text(if (showYAxis) "" else "(h)", style = MaterialTheme.typography.labelSmall, color = labelColor)
            } else {
                val first = bars.first().rangeLabel.substringBefore(" -")
                val mid = bars[bars.size / 2].rangeLabel.substringBefore(" -")
                val last = bars.last().rangeLabel.substringAfter("- ")
                Text(first, style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text(mid, style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text(last, style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
        }
    }
}

/**
 * Compact 7-day pill bar card matching Samsung Health's "Steps over last 7 days"
 * with blue goal-met bars, green regular bars, red Sunday date, and dotted Avg line + badge.
 */
@Composable
private fun SevenDayOverviewChart(
    bars: List<DayStepBar>,
    averageSteps: Int,
    selectedDayKey: Long,
    onSelectDay: (Long) -> Unit,
) {
    if (bars.isEmpty()) return
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val maxVal = max(bars.maxOfOrNull { it.steps } ?: 0, max(averageSteps, 1_000))
    val mutedBar = MaterialTheme.colorScheme.surfaceVariant
    val dottedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val labelMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStrong = MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .pointerInput(bars) {
                        detectTapGestures { offset ->
                            val idx = ((offset.x / size.width.coerceAtLeast(1)) * bars.size)
                                .toInt()
                                .coerceIn(0, bars.lastIndex)
                            onSelectDay(bars[idx].dayKey)
                        }
                    },
            ) {
                val topPad = 10.dp.toPx()
                val bottomPad = 6.dp.toPx()
                val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val baseY = topPad + chartH

                // Dotted average line
                if (averageSteps > 0) {
                    val avgY = baseY - (averageSteps.toFloat() / maxVal).coerceIn(0.05f, 1f) * chartH
                    drawLine(
                        color = dottedColor,
                        start = Offset(0f, avgY),
                        end = Offset(size.width, avgY),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 8f)),
                    )
                }

                val slotW = size.width / bars.size
                val barW = (slotW * 0.34f).coerceIn(10.dp.toPx(), 16.dp.toPx())

                for (i in bars.indices) {
                    val b = bars[i]
                    val cx = slotW * (i + 0.5f)
                    if (b.steps <= 0) {
                        drawCircle(
                            color = mutedBar,
                            radius = barW * 0.35f,
                            center = Offset(cx, baseY - barW * 0.35f),
                        )
                        continue
                    }
                    val frac = (b.steps.toFloat() / maxVal).coerceIn(0.08f, 1f)
                    val h = max(barW, chartH * frac)
                    val brush = if (b.goalMet) {
                        Brush.verticalGradient(listOf(StepBlueBright, StepBlueDeep), baseY - h, baseY)
                    } else {
                        Brush.verticalGradient(listOf(StepGreenBright, StepGreenDeep), baseY - h, baseY)
                    }
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(cx - barW / 2f, baseY - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                for (b in bars) {
                    val isSelected = b.dayKey == selectedDayKey
                    Text(
                        text = b.dayNumber,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            fontFeatureSettings = "tnum",
                        ),
                        color = when {
                            b.isSunday -> SundayRed
                            isSelected -> labelStrong
                            else -> labelMuted
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectDay(b.dayKey) },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Outlined Avg badge matching Samsung Health's right-hand Avg box
        Box(
            modifier = Modifier
                .padding(bottom = 26.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Avg",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = numberFmt.format(averageSteps),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private data class PeriodChartBar(
    val value: Int,
    val label: String,
    val goalMet: Boolean,
    val highlightLabelRed: Boolean = false,
)

/**
 * Interactive multi-period capsule bar chart for Days (7), Weeks (8), and Months (12).
 * Draws horizontal grid lines, blue daily-goal line, optional dotted Avg. line + pill,
 * and supports tap/drag selection.
 */
@Composable
private fun PeriodBarChart(
    items: List<PeriodChartBar>,
    goal: Int,
    averageValue: Int,
    showAvgLine: Boolean,
    selectedIndex: Int?,
    zoomedIn: Boolean,
    onSelectIndex: (Int) -> Unit,
    onDragIndex: (Int) -> Unit,
) {
    if (items.isEmpty()) return
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val dataMax = items.maxOfOrNull { it.value } ?: 0
    val axisMax = remember(dataMax, goal, zoomedIn) {
        val raw = if (zoomedIn) {
            max(dataMax, 1_000)
        } else {
            max(dataMax, (goal * 1.2f).roundToInt())
        }
        StepAnalytics.niceAxisMax(raw, floor = 2_000)
    }

    val yTicks = remember(axisMax, goal) {
        val step = when {
            axisMax <= 4_000 -> 2_000
            axisMax <= 12_000 -> 4_000
            axisMax <= 18_000 -> 5_000
            else -> 10_000
        }
        val list = ArrayList<Int>()
        var v = step
        while (v <= axisMax) {
            list.add(v)
            v += step
        }
        if (goal in 1..axisMax && list.none { kotlin.math.abs(it - goal) < step / 3 }) {
            list.add(goal)
        }
        list.sortedDescending()
    }

    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val strongColor = MaterialTheme.colorScheme.onSurface
    val dottedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val chartHeight = 210.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = 44.dp)
                    .pointerInput(items) {
                        detectTapGestures { offset ->
                            val idx = ((offset.x / size.width.coerceAtLeast(1)) * items.size)
                                .toInt()
                                .coerceIn(0, items.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
                    .pointerInput(items) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val idx = ((change.position.x / size.width.coerceAtLeast(1)) * items.size)
                                .toInt()
                                .coerceIn(0, items.lastIndex)
                            onDragIndex(idx)
                        }
                    },
            ) {
                val topPad = 12.dp.toPx()
                val bottomPad = 6.dp.toPx()
                val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val baseY = topPad + chartH

                // Horizontal gridlines
                for (tick in yTicks) {
                    val y = baseY - (tick.toFloat() / axisMax) * chartH
                    val isGoalLine = tick == goal
                    drawLine(
                        color = if (isGoalLine) StepBlueGoalLine else gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = if (isGoalLine) 1.5.dp.toPx() else 1.dp.toPx(),
                    )
                }

                // Explicit blue goal line if goal wasn't one of the tick values
                if (goal in 1..axisMax && !yTicks.contains(goal)) {
                    val goalY = baseY - (goal.toFloat() / axisMax) * chartH
                    drawLine(
                        color = StepBlueGoalLine,
                        start = Offset(0f, goalY),
                        end = Offset(size.width, goalY),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                }

                // Baseline
                drawLine(
                    color = gridColor,
                    start = Offset(0f, baseY),
                    end = Offset(size.width, baseY),
                    strokeWidth = 1.dp.toPx(),
                )

                // Dotted Average line
                if (showAvgLine && averageValue in 1..axisMax) {
                    val avgY = baseY - (averageValue.toFloat() / axisMax) * chartH
                    drawLine(
                        color = dottedColor,
                        start = Offset(0f, avgY),
                        end = Offset(size.width, avgY),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 8f)),
                    )
                }

                val slotW = size.width / items.size.coerceAtLeast(1)
                val barW = when {
                    items.size <= 7 -> (slotW * 0.42f).coerceIn(12.dp.toPx(), 18.dp.toPx())
                    items.size <= 8 -> (slotW * 0.40f).coerceIn(10.dp.toPx(), 16.dp.toPx())
                    else -> (slotW * 0.48f).coerceIn(8.dp.toPx(), 13.dp.toPx())
                }
                val hasSelection = selectedIndex != null

                for (i in items.indices) {
                    val item = items[i]
                    if (item.value <= 0) continue
                    val cx = slotW * (i + 0.5f)
                    val frac = (item.value.toFloat() / axisMax).coerceIn(0.03f, 1f)
                    val h = max(barW, chartH * frac)
                    val isSelected = selectedIndex == i
                    val alpha = if (!hasSelection || isSelected) 1f else 0.34f
                    val brush = if (item.goalMet) {
                        Brush.verticalGradient(
                            colors = listOf(StepBlueBright.copy(alpha = alpha), StepBlueDeep.copy(alpha = alpha)),
                            startY = baseY - h,
                            endY = baseY,
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(StepGreenBright.copy(alpha = alpha), StepGreenDeep.copy(alpha = alpha)),
                            startY = baseY - h,
                            endY = baseY,
                        )
                    }
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(cx - barW / 2f, baseY - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                    )
                }
            }

            // Right-side Y-axis labels + Avg pill
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 12.dp, bottom = 6.dp),
            ) {
                val usable = chartHeight - 18.dp
                for (tick in yTicks) {
                    val fracFromTop = 1f - (tick.toFloat() / axisMax)
                    Text(
                        text = numberFmt.format(tick),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = if (tick == goal) StepBlueGoalLine else labelColor,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = (usable * fracFromTop - 6.dp).coerceAtLeast(0.dp)),
                    )
                }

                if (showAvgLine && averageValue in 1..axisMax) {
                    val avgFrac = 1f - (averageValue.toFloat() / axisMax)
                    val maxTopForAvg = (usable - 44.dp).coerceAtLeast(0.dp)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = (usable * avgFrac - 9.dp).coerceIn(0.dp, maxTopForAvg))
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = "Avg.",
                            style = MaterialTheme.typography.labelSmall,
                            color = labelColor,
                        )
                    }
                }
            }
        }

        // X-axis labels
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 44.dp),
        ) {
            for (i in items.indices) {
                val item = items[i]
                val isSelected = selectedIndex == i
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        fontFeatureSettings = "tnum",
                    ),
                    color = when {
                        item.highlightLabelRed -> SundayRed
                        isSelected -> strongColor
                        else -> labelColor
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StepsScreenPreview() {
    val today = GeoMath.localDayKey(System.currentTimeMillis())
    val sampleState = DailyStepState(
        dayKey = today,
        todaySteps = 7_663,
        dailyGoal = 10_000,
        historyByDay = mapOf(
            today - 6L to 10_420,
            today - 5L to 9_310,
            today - 4L to 6_180,
            today - 3L to 13_920,
            today - 2L to 10_210,
            today - 1L to 4_550,
        ),
        halfHourBucketsByDay = mapOf(
            today to mapOf(
                14 to 420, 15 to 780, 16 to 380, 17 to 810,
                25 to 310, 27 to 1_310, 28 to 621, 29 to 1_448, 30 to 690,
                36 to 240, 40 to 210,
            )
        ),
        lastUpdatedMs = System.currentTimeMillis(),
        hasSensor = true,
        isPermissionGranted = true,
    )
    StrvaaTheme(darkTheme = true) {
        StepsScreen(
            dailySteps = sampleState,
            sessions = emptyList(),
            unit = DistanceUnit.KM,
            walkStrideMeters = 0.74f,
            weightKg = 70f,
            healthConnectState = HealthConnectUiState(),
            contentPadding = PaddingValues(),
            onEditDailyStepGoal = {},
            onRequestStepPermission = {},
            onOpenTrends = { _, _ -> },
            onConnectHealthConnect = {},
            onSyncHealthConnect = {},
        )
    }
}
