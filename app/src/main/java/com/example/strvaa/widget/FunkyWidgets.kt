package com.example.strvaa.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.strvaa.MainActivity
import com.example.strvaa.StrvaaApplication
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.WeeklyGoal
import com.example.strvaa.tracking.DailyStepMath
import com.example.strvaa.tracking.DailyStepState
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Widget 2: Strvaa · Steps (2x1 default — fits right next to or replaces Samsung Steps!)
// ---------------------------------------------------------------------------

private data class StepCardSnapshot(
    val stepsFormatted: String,
    val percentText: String,
    val streakDays: Int,
    val ringArt: Bitmap,
    val barsArt: Bitmap,
    val theme: FunkyWidgetTheme,
)

class StrvaaStepDialWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(145.dp, 85.dp),
            DpSize(180.dp, 145.dp),
            DpSize(240.dp, 190.dp),
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? StrvaaApplication
        app?.dailyStepTracker?.sampleOnce(timeoutMs = 600L)

        var cachedKey: Pair<Int, Int>? = null
        var cachedSnap: StepCardSnapshot? = null

        provideContent {
            val prefs = currentState<Preferences>()
            val revision = prefs[KEY_REVISION] ?: 0
            val themeIdx = prefs[KEY_THEME_INDEX] ?: WidgetKind.STEP_DIAL.defaultThemeIndex
            val key = revision to themeIdx
            val snap = if (cachedKey == key && cachedSnap != null) {
                cachedSnap!!
            } else {
                loadSnapshot(context, FunkyWidgetTheme.fromIndex(themeIdx)).also {
                    cachedKey = key
                    cachedSnap = it
                }
            }

            val theme = snap.theme
            val size = LocalSize.current
            val isCompact = size.height < 130.dp
            val openApp = actionStartActivity<MainActivity>(
                actionParametersOf(KEY_WIDGET_OPEN_STEPS to true)
            )
            val cycleTheme = actionRunCallback<CycleFunkyThemeAction>(
                actionParametersOf(KEY_WIDGET_KIND to WidgetKind.STEP_DIAL.name)
            )

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(22.dp)
                    .background(theme.cardBg)
                    .clickable(openApp)
                    .padding(if (isCompact) 13.dp else 16.dp),
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Steps",
                        style = TextStyle(
                            color = fixedWidgetColor(theme.onCardMuted),
                            fontSize = if (isCompact) 12.sp else 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    Image(
                        provider = ImageProvider(snap.ringArt),
                        contentDescription = "Step goal progress (tap to switch theme)",
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier
                            .size(if (isCompact) 26.dp else 32.dp)
                            .clickable(cycleTheme),
                    )
                }

                Spacer(modifier = GlanceModifier.defaultWeight())

                Text(
                    text = snap.stepsFormatted,
                    maxLines = 1,
                    style = TextStyle(
                        color = fixedWidgetColor(theme.onCard),
                        fontSize = if (isCompact) 23.sp else 26.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )

                if (isCompact) {
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (snap.streakDays > 0) "${snap.percentText} · ${snap.streakDays}d" else snap.percentText,
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedWidgetColor(theme.accent),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Image(
                            provider = ImageProvider(snap.barsArt),
                            contentDescription = "Last 7 days steps",
                            contentScale = ContentScale.Fit,
                            modifier = GlanceModifier
                                .defaultWeight()
                                .height(16.dp),
                        )
                    }
                } else {
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    val statusSub = if (snap.streakDays > 0) {
                        "${snap.percentText} · ${snap.streakDays}d streak"
                    } else {
                        snap.percentText
                    }
                    Text(
                        text = statusSub,
                        maxLines = 1,
                        style = TextStyle(
                            color = fixedWidgetColor(theme.accent),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(modifier = GlanceModifier.height(10.dp))
                    Image(
                        provider = ImageProvider(snap.barsArt),
                        contentDescription = "Last 7 days steps",
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(24.dp),
                    )
                }
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable,
    ) {
        applyWidgetFallbackError(context, appWidgetId)
    }

    private fun loadSnapshot(context: Context, theme: FunkyWidgetTheme): StepCardSnapshot {
        val app = context.applicationContext as? StrvaaApplication
        val sessions = app?.repository?.loadAllSessionsSync() ?: emptyList()
        val stepState = app?.dailyStepTracker?.state?.value ?: DailyStepState()
        val todaySteps = DailyStepMath.effectiveTodaySteps(stepState.todaySteps, sessions)
        val goal = stepState.dailyGoal.coerceAtLeast(1)
        val progress = (todaySteps.toFloat() / goal).coerceIn(0f, 1f)
        val pct = ((todaySteps.toFloat() / goal) * 100f).roundToInt()
        val summary = DailyStepMath.buildHistorySummary(stepState, sessions, daysCount = 7)
        val fmt = NumberFormat.getIntegerInstance(Locale.getDefault())

        return StepCardSnapshot(
            stepsFormatted = fmt.format(todaySteps),
            percentText = "$pct%",
            streakDays = summary.currentGoalStreakDays,
            ringArt = FunkyWidgetArtRenderer.renderSingleStepRing(context, progress, theme, distinctImageCount = 2),
            barsArt = FunkyWidgetArtRenderer.renderSevenDayPillBars(context, summary, theme, distinctImageCount = 2),
            theme = theme,
        )
    }
}

class StrvaaStepDialReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StrvaaStepDialWidget()
}

// ---------------------------------------------------------------------------
// Widget 3: Strvaa · Activity Grid (4x2 default, resizes down to 2x1 cleanly)
// ---------------------------------------------------------------------------

private data class ActivityGridSnapshot(
    val todayStepsText: String,
    val goalShortText: String,
    val footerStats: String,
    val ringArt: Bitmap,
    val gridArt: Bitmap,
    val theme: FunkyWidgetTheme,
)

class StrvaaStreakWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(145.dp, 85.dp),
            DpSize(260.dp, 130.dp),
            DpSize(320.dp, 175.dp),
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? StrvaaApplication
        app?.dailyStepTracker?.sampleOnce(timeoutMs = 600L)

        var cachedKey: Pair<Int, Int>? = null
        var cachedSnap: ActivityGridSnapshot? = null

        provideContent {
            val prefs = currentState<Preferences>()
            val revision = prefs[KEY_REVISION] ?: 0
            val themeIdx = prefs[KEY_THEME_INDEX] ?: WidgetKind.STREAK_MATRIX.defaultThemeIndex
            val key = revision to themeIdx
            val snap = if (cachedKey == key && cachedSnap != null) {
                cachedSnap!!
            } else {
                loadSnapshot(context, FunkyWidgetTheme.fromIndex(themeIdx)).also {
                    cachedKey = key
                    cachedSnap = it
                }
            }

            val theme = snap.theme
            val size = LocalSize.current
            val isCompact = size.height < 120.dp
            val openApp = actionStartActivity<MainActivity>(
                actionParametersOf(KEY_WIDGET_OPEN_STEPS to true)
            )
            val quickRun = actionStartActivity<MainActivity>(
                actionParametersOf(
                    KEY_WIDGET_START to true,
                    KEY_WIDGET_MODE to ActivityMode.RUN.name,
                    KEY_WIDGET_INDOOR to false,
                )
            )
            val quickWalk = actionStartActivity<MainActivity>(
                actionParametersOf(
                    KEY_WIDGET_START to true,
                    KEY_WIDGET_MODE to ActivityMode.WALK.name,
                    KEY_WIDGET_INDOOR to false,
                )
            )
            val cycleTheme = actionRunCallback<CycleFunkyThemeAction>(
                actionParametersOf(KEY_WIDGET_KIND to WidgetKind.STREAK_MATRIX.name)
            )

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(22.dp)
                    .background(theme.cardBg)
                    .clickable(openApp)
                    .padding(if (isCompact) 12.dp else 16.dp),
            ) {
                if (isCompact) {
                    // Ultra-clean 2x1 / 4x1 grid card (mirrors GitHub contribution widget)
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${snap.todayStepsText} / ${snap.goalShortText}",
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = fixedWidgetColor(theme.onCard),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Image(
                            provider = ImageProvider(snap.ringArt),
                            contentDescription = "Progress ring (tap to switch theme)",
                            contentScale = ContentScale.Fit,
                            modifier = GlanceModifier
                                .size(24.dp)
                                .clickable(cycleTheme),
                        )
                    }
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Image(
                        provider = ImageProvider(snap.gridArt),
                        contentDescription = "13-week activity contribution grid",
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight(),
                    )
                } else {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = "Activity",
                                style = TextStyle(
                                    color = fixedWidgetColor(theme.accent),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = snap.todayStepsText,
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = fixedWidgetColor(theme.onCard),
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                Text(
                                    text = " / ${snap.goalShortText}",
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = fixedWidgetColor(theme.onCardMuted),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                        }

                        Image(
                            provider = ImageProvider(snap.ringArt),
                            contentDescription = "Steps and weekly distance progress (tap to switch theme)",
                            contentScale = ContentScale.Fit,
                            modifier = GlanceModifier
                                .size(40.dp)
                                .clickable(cycleTheme),
                        )
                    }

                    Spacer(modifier = GlanceModifier.height(10.dp))

                    Image(
                        provider = ImageProvider(snap.gridArt),
                        contentDescription = "13-week activity contribution grid",
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight(),
                    )

                    Spacer(modifier = GlanceModifier.height(10.dp))

                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = snap.footerStats,
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = fixedWidgetColor(theme.onCardMuted),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(10.dp)
                                .background(theme.accent)
                                .clickable(quickRun)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "▶ Run",
                                style = TextStyle(
                                    color = fixedWidgetColor(theme.onAccent),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(10.dp)
                                .background(theme.chipBg)
                                .clickable(quickWalk)
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "Walk",
                                style = TextStyle(
                                    color = fixedWidgetColor(theme.onCard),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable,
    ) {
        applyWidgetFallbackError(context, appWidgetId)
    }

    private fun loadSnapshot(context: Context, theme: FunkyWidgetTheme): ActivityGridSnapshot {
        val app = context.applicationContext as? StrvaaApplication
        val repo = app?.repository
        val sessions = repo?.loadAllSessionsSync() ?: emptyList()
        val unit = repo?.unit?.value ?: DistanceUnit.KM
        val goal = repo?.weeklyGoal?.value ?: WeeklyGoal()
        val streak = GeoMath.computeStreaks(sessions)
        val stepState = app?.dailyStepTracker?.state?.value ?: DailyStepState()
        val todaySteps = DailyStepMath.effectiveTodaySteps(stepState.todaySteps, sessions)
        val summary = DailyStepMath.buildHistorySummary(stepState, sessions, daysCount = 7)
        val effectiveStreak = maxOf(streak.currentStreakDays, summary.currentGoalStreakDays)

        val stepProgress = (todaySteps.toFloat() / stepState.dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
        val distProgress = (streak.weeklyDistanceMeters / goal.distanceMeters.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
        val fmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val goalShort = if (stepState.dailyGoal >= 1_000 && stepState.dailyGoal % 1_000 == 0) {
            "${stepState.dailyGoal / 1_000}k"
        } else {
            fmt.format(stepState.dailyGoal)
        }
        val distLine = "${Formatters.formatDistanceValue(streak.weeklyDistanceMeters, unit)} / ${Formatters.formatShortMeters(goal.distanceMeters, unit)}"
        val footer = if (effectiveStreak > 0) "${effectiveStreak}d streak · $distLine" else distLine

        return ActivityGridSnapshot(
            todayStepsText = fmt.format(todaySteps),
            goalShortText = goalShort,
            footerStats = footer,
            ringArt = FunkyWidgetArtRenderer.renderDualProgressRing(context, stepProgress, distProgress, theme, distinctImageCount = 2),
            gridArt = FunkyWidgetArtRenderer.renderContributionGrid(context, stepState, sessions, theme, weeks = 13, distinctImageCount = 2),
            theme = theme,
        )
    }
}

class StrvaaStreakReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StrvaaStreakWidget()
}

// ---------------------------------------------------------------------------
// Widget 4: Strvaa · Route Card (2x1 default — fits right beside Steps & below Duolingo!)
// ---------------------------------------------------------------------------

private data class RouteCardSnapshot(
    val headerLabel: String,
    val distanceText: String,
    val subText: String,
    val compactSubText: String,
    val routeArt: Bitmap,
    val latestSessionId: String?,
    val heatmapMode: Boolean,
    val theme: FunkyWidgetTheme,
)

class StrvaaRouteArtWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(145.dp, 85.dp),
            DpSize(190.dp, 155.dp),
            DpSize(270.dp, 240.dp),
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        var cachedKey: Triple<Int, Int, Boolean>? = null
        var cachedSnap: RouteCardSnapshot? = null

        provideContent {
            val prefs = currentState<Preferences>()
            val revision = prefs[KEY_REVISION] ?: 0
            val themeIdx = prefs[KEY_THEME_INDEX] ?: WidgetKind.ROUTE_ART.defaultThemeIndex
            val heatmap = prefs[KEY_HEATMAP_MODE] ?: false
            val key = Triple(revision, themeIdx, heatmap)
            val snap = if (cachedKey == key && cachedSnap != null) {
                cachedSnap!!
            } else {
                loadSnapshot(context, heatmap, FunkyWidgetTheme.fromIndex(themeIdx)).also {
                    cachedKey = key
                    cachedSnap = it
                }
            }

            val theme = snap.theme
            val size = LocalSize.current
            val isCompact = size.height < 130.dp
            val openAction = if (!snap.heatmapMode && snap.latestSessionId != null) {
                actionStartActivity<MainActivity>(
                    actionParametersOf(KEY_WIDGET_SESSION_ID to snap.latestSessionId)
                )
            } else {
                actionStartActivity<MainActivity>()
            }
            val toggleMode = actionRunCallback<TogglePosterModeAction>()
            val cycleTheme = actionRunCallback<CycleFunkyThemeAction>(
                actionParametersOf(KEY_WIDGET_KIND to WidgetKind.ROUTE_ART.name)
            )

            if (isCompact) {
                // Sleek 2x1 horizontal Route Card — tailored for that exact 2x1 slot!
                Row(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(22.dp)
                        .background(theme.cardBg)
                        .clickable(openAction)
                        .padding(11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = snap.headerLabel,
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedWidgetColor(theme.onCardMuted),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Text(
                            text = snap.distanceText,
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedWidgetColor(theme.onCard),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = snap.compactSubText,
                                maxLines = 1,
                                style = TextStyle(
                                    color = fixedWidgetColor(theme.accent),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Spacer(modifier = GlanceModifier.width(4.dp))
                            Box(
                                modifier = GlanceModifier
                                    .cornerRadius(7.dp)
                                    .background(theme.chipBg)
                                    .clickable(cycleTheme)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = "✦",
                                    style = TextStyle(
                                        color = fixedWidgetColor(theme.onCardMuted),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    }

                    Spacer(modifier = GlanceModifier.width(6.dp))

                    // Tap route plate to flip between Latest Route and Heatmap!
                    Box(
                        modifier = GlanceModifier
                            .size(58.dp)
                            .cornerRadius(14.dp)
                            .background(theme.routePlateBg)
                            .clickable(toggleMode)
                            .padding(5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            provider = ImageProvider(snap.routeArt),
                            contentDescription = "Route preview (tap to toggle Heatmap)",
                            contentScale = ContentScale.Fit,
                            modifier = GlanceModifier.fillMaxSize(),
                        )
                    }
                }
            } else {
                // Spacious 2x2 / 3x3 editorial Route Card
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(24.dp)
                        .background(theme.cardBg)
                        .clickable(openAction)
                        .padding(16.dp),
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = snap.headerLabel,
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = fixedWidgetColor(theme.onCardMuted),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(9.dp)
                                .background(theme.chipBg)
                                .clickable(toggleMode)
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = if (snap.heatmapMode) "Last" else "Map",
                                style = TextStyle(
                                    color = fixedWidgetColor(theme.onCard),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                        Spacer(modifier = GlanceModifier.width(5.dp))
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(9.dp)
                                .background(theme.chipBg)
                                .clickable(cycleTheme)
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "✦",
                                style = TextStyle(
                                    color = fixedWidgetColor(theme.accent),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(6.dp))

                    Image(
                        provider = ImageProvider(snap.routeArt),
                        contentDescription = snap.headerLabel,
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight(),
                    )

                    Spacer(modifier = GlanceModifier.height(6.dp))

                    Text(
                        text = snap.distanceText,
                        maxLines = 1,
                        style = TextStyle(
                            color = fixedWidgetColor(theme.onCard),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = snap.subText,
                        maxLines = 1,
                        style = TextStyle(
                            color = fixedWidgetColor(theme.onCardMuted),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable,
    ) {
        applyWidgetFallbackError(context, appWidgetId)
    }

    private fun loadSnapshot(
        context: Context,
        heatmapMode: Boolean,
        theme: FunkyWidgetTheme,
    ): RouteCardSnapshot {
        val app = context.applicationContext as? StrvaaApplication
        val repo = app?.repository
        val sessions = repo?.loadAllSessionsSync() ?: emptyList()
        val unit = repo?.unit?.value ?: DistanceUnit.KM
        val realRoutes = sessions.filter { !it.isDemo && it.points.size >= 2 }
        val pool = realRoutes.ifEmpty { sessions.filter { it.points.size >= 2 } }
        val isHeatmap = heatmapMode && pool.size >= 2

        val routeArt = FunkyWidgetArtRenderer.renderPureRouteGraphic(
            context = context,
            sessions = sessions,
            heatmapMode = isHeatmap,
            theme = theme,
            widthDp = 180f,
            heightDp = 140f,
            maxSidePx = 300,
            distinctImageCount = 1,
        )

        val header: String
        val dist: String
        val sub: String
        val compactSub: String
        if (isHeatmap) {
            val totalDist = pool.sumOf { it.distanceMeters }
            header = "Heatmap · ${pool.size}"
            dist = Formatters.formatDistance(totalDist, unit)
            sub = "All overlaid paths"
            compactSub = "${pool.size} routes"
        } else {
            val latest = pool.firstOrNull()
            if (latest != null) {
                header = latest.title
                dist = Formatters.formatDistance(latest.distanceMeters, unit)
                sub = "${Formatters.formatDuration(latest.durationMs)} · ${Formatters.formatPace(latest.avgSpeedMps, unit)} ${unit.paceLabel}"
                compactSub = Formatters.formatDuration(latest.durationMs)
            } else {
                header = "Latest Route"
                dist = "0.00 ${unit.shortLabel}"
                sub = "Tap to start tracking"
                compactSub = "Tap to run"
            }
        }

        return RouteCardSnapshot(
            headerLabel = header,
            distanceText = dist,
            subText = sub,
            compactSubText = compactSub,
            routeArt = routeArt,
            latestSessionId = pool.firstOrNull()?.id,
            heatmapMode = isHeatmap,
            theme = theme,
        )
    }
}

class StrvaaRouteArtReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StrvaaRouteArtWidget()
}
