package com.example.strvaa.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.strvaa.MainActivity
import com.example.strvaa.R
import com.example.strvaa.StrvaaApplication
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.WeeklyGoal
import com.example.strvaa.tracking.DailyStepMath
import com.example.strvaa.tracking.DailyStepState
import java.text.NumberFormat
import java.util.Locale

internal val KEY_REVISION = intPreferencesKey("widget_revision")
internal val KEY_THEME_INDEX = intPreferencesKey("widget_theme_index")
internal val KEY_HEATMAP_MODE = booleanPreferencesKey("widget_heatmap_mode")

val KEY_WIDGET_START = ActionParameters.Key<Boolean>(MainActivity.EXTRA_OPEN_START)
val KEY_WIDGET_MODE = ActionParameters.Key<String>(MainActivity.EXTRA_START_MODE)
val KEY_WIDGET_INDOOR = ActionParameters.Key<Boolean>(MainActivity.EXTRA_START_INDOOR)
val KEY_WIDGET_SESSION_ID = ActionParameters.Key<String>(MainActivity.EXTRA_OPEN_SESSION_ID)
val KEY_WIDGET_OPEN_STEPS = ActionParameters.Key<Boolean>(MainActivity.EXTRA_OPEN_STEPS)
internal val KEY_WIDGET_KIND = ActionParameters.Key<String>("strvaa_widget_kind")

internal enum class WidgetKind(val defaultThemeIndex: Int) {
    LIVE_DECK(1),       // BLAZE_DARK
    STEP_DIAL(0),       // EMERALD_DARK
    STREAK_MATRIX(0),   // EMERALD_DARK (matches LeetCode/GitHub grids!)
    ROUTE_ART(3);       // CLEAN_LIGHT (matches clean light editorial cards!)

    fun createWidget(): GlanceAppWidget = when (this) {
        LIVE_DECK -> StrvaaWidget()
        STEP_DIAL -> StrvaaStepDialWidget()
        STREAK_MATRIX -> StrvaaStreakWidget()
        ROUTE_ART -> StrvaaRouteArtWidget()
    }
}

internal fun fixedWidgetColor(color: Color) = ColorProvider(day = color, night = color)

internal fun applyWidgetFallbackError(context: Context, appWidgetId: Int) {
    val fallback = RemoteViews(context.packageName, R.layout.widget_error)
    AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
}

/**
 * Zero-argument Glance ActionCallback that cycles the widget's palette and refreshes step data.
 */
class CycleFunkyThemeAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val app = context.applicationContext as? StrvaaApplication
        app?.dailyStepTracker?.sampleOnce(timeoutMs = 500L)
        val kindName = parameters[KEY_WIDGET_KIND]
        val kind = WidgetKind.entries.firstOrNull { it.name == kindName } ?: WidgetKind.LIVE_DECK
        updateAppWidgetState(context, glanceId) { prefs ->
            val current = prefs[KEY_THEME_INDEX] ?: kind.defaultThemeIndex
            prefs[KEY_THEME_INDEX] = (current + 1) % FunkyWidgetTheme.entries.size
            prefs[KEY_REVISION] = (prefs[KEY_REVISION] ?: 0) + 1
        }
        kind.createWidget().update(context, glanceId)
    }
}

/**
 * Zero-argument Glance ActionCallback that flips the Route Card between Latest Route and Heatmap.
 */
class TogglePosterModeAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[KEY_HEATMAP_MODE] = !(prefs[KEY_HEATMAP_MODE] ?: false)
            prefs[KEY_REVISION] = (prefs[KEY_REVISION] ?: 0) + 1
        }
        StrvaaRouteArtWidget().update(context, glanceId)
    }
}

private data class DeckSnapshot(
    val latest: RunSession?,
    val routeArt: Bitmap,
    val weeklyDistMeters: Double,
    val goal: WeeklyGoal,
    val unit: DistanceUnit,
    val todayStepsText: String,
    val showSteps: Boolean,
    val theme: FunkyWidgetTheme,
)

/**
 * Widget 1: Strvaa · Quick Deck (4x2 resizable) — clean matte/light card with pure vector route
 * on the right and crisp native telemetry + quick-launch pills on the left.
 */
class StrvaaWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(145.dp, 85.dp),
            DpSize(250.dp, 95.dp),
            DpSize(310.dp, 150.dp),
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? StrvaaApplication
        app?.dailyStepTracker?.sampleOnce(timeoutMs = 600L)

        var cachedKey: Pair<Int, Int>? = null
        var cachedSnapshot: DeckSnapshot? = null

        provideContent {
            val prefs = currentState<Preferences>()
            val revision = prefs[KEY_REVISION] ?: 0
            val themeIdx = prefs[KEY_THEME_INDEX] ?: WidgetKind.LIVE_DECK.defaultThemeIndex
            val stateKey = revision to themeIdx
            val snap = if (cachedKey == stateKey && cachedSnapshot != null) {
                cachedSnapshot!!
            } else {
                loadSnapshotSync(context, FunkyWidgetTheme.fromIndex(themeIdx)).also {
                    cachedKey = stateKey
                    cachedSnapshot = it
                }
            }

            val theme = snap.theme
            val size = LocalSize.current
            val isCompactHeight = size.height < 125.dp
            val showRoutePlate = size.width >= 220.dp
            val openApp = actionStartActivity<MainActivity>()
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
                actionParametersOf(KEY_WIDGET_KIND to WidgetKind.LIVE_DECK.name)
            )

            Row(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(22.dp)
                    .background(theme.cardBg)
                    .clickable(openApp)
                    .padding(if (isCompactHeight) 12.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = GlanceModifier.defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!isCompactHeight || showRoutePlate) {
                        Text(
                            text = if (snap.showSteps) "Strvaa · ${snap.todayStepsText} steps" else "Strvaa",
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedWidgetColor(theme.onCardMuted),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                        Spacer(modifier = GlanceModifier.height(2.dp))
                    }

                    val latest = snap.latest
                    if (latest != null) {
                        Text(
                            text = latest.title,
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedWidgetColor(theme.onCard),
                                fontSize = if (isCompactHeight) 15.sp else 17.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            text = "${Formatters.formatDistance(latest.distanceMeters, snap.unit)} · ${Formatters.formatDuration(latest.durationMs)}",
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedWidgetColor(theme.accent),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    } else {
                        Text(
                            text = "Ready to move",
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedWidgetColor(theme.onCard),
                                fontSize = if (isCompactHeight) 15.sp else 17.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            text = "Week: ${Formatters.formatDistance(snap.weeklyDistMeters, snap.unit)}",
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedWidgetColor(theme.onCardMuted),
                                fontSize = 11.sp,
                            ),
                        )
                    }

                    Spacer(modifier = GlanceModifier.height(if (isCompactHeight) 6.dp else 10.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(10.dp)
                                .background(theme.accent)
                                .clickable(quickRun)
                                .padding(horizontal = 11.dp, vertical = 5.dp),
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
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(10.dp)
                                .background(theme.chipBg)
                                .clickable(cycleTheme)
                                .padding(horizontal = 7.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "✦",
                                style = TextStyle(
                                    color = fixedWidgetColor(theme.onCardMuted),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }

                if (showRoutePlate) {
                    Spacer(modifier = GlanceModifier.width(10.dp))
                    val plateSize = if (isCompactHeight) 74.dp else 104.dp
                    Box(
                        modifier = GlanceModifier
                            .size(plateSize)
                            .cornerRadius(16.dp)
                            .background(theme.routePlateBg)
                            .padding(7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            provider = ImageProvider(snap.routeArt),
                            contentDescription = snap.latest?.title ?: "Latest route",
                            contentScale = ContentScale.Fit,
                            modifier = GlanceModifier.fillMaxSize(),
                        )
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

    private fun loadSnapshotSync(context: Context, theme: FunkyWidgetTheme): DeckSnapshot {
        val app = context.applicationContext as? StrvaaApplication
        val repo = app?.repository
        val sessions = repo?.loadAllSessionsSync() ?: emptyList()
        val latest = sessions.firstOrNull()
        val unit = repo?.unit?.value ?: DistanceUnit.KM
        val goal = repo?.weeklyGoal?.value ?: WeeklyGoal()
        val streak = GeoMath.computeStreaks(sessions)
        val routeArt = FunkyWidgetArtRenderer.renderPureRouteGraphic(
            context = context,
            sessions = sessions,
            heatmapMode = false,
            theme = theme,
            widthDp = 110f,
            heightDp = 110f,
            maxSidePx = 240,
            distinctImageCount = 1,
        )
        val stepState = app?.dailyStepTracker?.state?.value ?: DailyStepState()
        val todaySteps = DailyStepMath.effectiveTodaySteps(stepState.todaySteps, sessions)
        val numberFmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        return DeckSnapshot(
            latest = latest,
            routeArt = routeArt,
            weeklyDistMeters = streak.weeklyDistanceMeters,
            goal = goal,
            unit = unit,
            todayStepsText = numberFmt.format(todaySteps),
            showSteps = todaySteps > 0 || (stepState.hasSensor && stepState.isPermissionGranted),
            theme = theme,
        )
    }
}

class StrvaaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StrvaaWidget()
}

object StrvaaWidgetUpdater {
    suspend fun refresh(context: Context) {
        val appContext = context.applicationContext
        val manager = GlanceAppWidgetManager(appContext)

        refreshWidgetType(appContext, manager, StrvaaWidget::class.java) { StrvaaWidget() }
        refreshWidgetType(appContext, manager, StrvaaStepDialWidget::class.java) { StrvaaStepDialWidget() }
        refreshWidgetType(appContext, manager, StrvaaStreakWidget::class.java) { StrvaaStreakWidget() }
        refreshWidgetType(appContext, manager, StrvaaRouteArtWidget::class.java) { StrvaaRouteArtWidget() }
    }

    private suspend fun <T : GlanceAppWidget> refreshWidgetType(
        appContext: Context,
        manager: GlanceAppWidgetManager,
        clazz: Class<T>,
        factory: () -> T,
    ) {
        val ids = runCatching { manager.getGlanceIds(clazz) }.getOrDefault(emptyList())
        if (ids.isEmpty()) return
        val widget = factory()
        for (glanceId in ids) {
            updateAppWidgetState(appContext, glanceId) { prefs ->
                prefs[KEY_REVISION] = (prefs[KEY_REVISION] ?: 0) + 1
            }
            widget.update(appContext, glanceId)
        }
    }
}
