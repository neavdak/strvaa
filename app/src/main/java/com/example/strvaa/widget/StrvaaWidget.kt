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
import androidx.glance.layout.fillMaxHeight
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
import com.example.strvaa.R
import com.example.strvaa.StrvaaApplication
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.WeeklyGoal
import com.example.strvaa.tracking.DailyStepMath
import com.example.strvaa.tracking.DailyStepState
import java.text.NumberFormat
import java.util.Locale

private val KEY_REVISION = intPreferencesKey("widget_revision")
val KEY_WIDGET_START = ActionParameters.Key<Boolean>(MainActivity.EXTRA_OPEN_START)

private fun fixedColor(color: Color) = ColorProvider(day = color, night = color)

private data class WidgetSnapshot(
    val latest: RunSession?,
    val thumbnail: Bitmap?,
    val weeklyDistMeters: Double,
    val goal: WeeklyGoal,
    val unit: DistanceUnit,
    val todayStepsText: String,
    val dailyStepGoalText: String,
    val showSteps: Boolean,
)

class StrvaaWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(160.dp, 110.dp),
            DpSize(270.dp, 110.dp),
            DpSize(270.dp, 200.dp),
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? StrvaaApplication
        app?.dailyStepTracker?.sampleOnce(timeoutMs = 600L)

        var cachedRevision: Int? = null
        var cachedSnapshot = loadSnapshotSync(context)

        provideContent {
            val prefs = currentState<Preferences>()
            val revision = prefs[KEY_REVISION] ?: 0
            if (cachedRevision == null) {
                cachedRevision = revision
            } else if (revision != cachedRevision) {
                cachedRevision = revision
                cachedSnapshot = loadSnapshotSync(context)
            }
            val snap = cachedSnapshot
            val size = LocalSize.current
            val showThumb = size.width >= 210.dp
            val isTall = size.height >= 170.dp
            val openApp = actionStartActivity<MainActivity>()
            val quickStart = actionStartActivity<MainActivity>(
                actionParametersOf(KEY_WIDGET_START to true)
            )

            Row(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(22.dp)
                    .background(Color(0xFF131922))
                    .clickable(openApp)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val thumb = snap.thumbnail
                if (showThumb && thumb != null) {
                    val thumbSize = if (isTall) 108.dp else 84.dp
                    Image(
                        provider = ImageProvider(thumb),
                        contentDescription = snap.latest?.title ?: "Latest path",
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier
                            .size(thumbSize)
                            .cornerRadius(14.dp),
                    )
                    Spacer(modifier = GlanceModifier.width(12.dp))
                }

                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "STRVAA",
                            style = TextStyle(
                                color = fixedColor(Color(0xFFFF5A1F)),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        if (snap.showSteps && !isTall) {
                            Spacer(modifier = GlanceModifier.defaultWeight())
                            Text(
                                text = "${snap.todayStepsText} steps",
                                maxLines = 1,
                                style = TextStyle(
                                    color = fixedColor(Color(0xFF00D68F)),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    val latest = snap.latest
                    if (latest != null) {
                        Text(
                            text = latest.title.take(20),
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedColor(Color.White),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            text = "${Formatters.formatDistance(latest.distanceMeters, snap.unit)} · ${Formatters.formatDuration(latest.durationMs)}",
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedColor(Color(0xFFCBD5E1)),
                                fontSize = 12.sp,
                            ),
                        )
                    } else {
                        Text(
                            text = "No paths yet",
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedColor(Color.White),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }

                    Spacer(modifier = GlanceModifier.height(5.dp))
                    if (isTall && snap.showSteps) {
                        Text(
                            text = "Today: ${snap.todayStepsText} / ${snap.dailyStepGoalText} steps",
                            maxLines = 1,
                            style = TextStyle(
                                color = fixedColor(Color(0xFF00D68F)),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(modifier = GlanceModifier.height(2.dp))
                    }
                    Text(
                        text = "Week: ${Formatters.formatDistance(snap.weeklyDistMeters, snap.unit)} / ${Formatters.formatShortMeters(snap.goal.distanceMeters, snap.unit)}",
                        maxLines = 1,
                        style = TextStyle(
                            color = fixedColor(Color(0xFF94A3B8)),
                            fontSize = 10.sp,
                        ),
                    )
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(10.dp)
                            .background(Color(0xFFFF5A1F))
                            .clickable(quickStart)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "Start",
                            style = TextStyle(
                                color = fixedColor(Color.White),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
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
        val fallback = RemoteViews(context.packageName, R.layout.widget_error)
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    private fun loadSnapshotSync(context: Context): WidgetSnapshot {
        val app = context.applicationContext as? StrvaaApplication
        val repo = app?.repository
        val sessions = repo?.loadAllSessionsSync() ?: emptyList()
        val latest = sessions.firstOrNull()
        val unit = repo?.unit?.value ?: DistanceUnit.KM
        val goal = repo?.weeklyGoal?.value ?: WeeklyGoal()
        val streak = GeoMath.computeStreaks(sessions)
        val thumb = latest?.let { WidgetBitmapUtils.renderLatestPathThumbnail(context, it) }
        val stepState = app?.dailyStepTracker?.state?.value ?: DailyStepState()
        val todaySteps = DailyStepMath.effectiveTodaySteps(stepState.todaySteps, sessions)
        val numberFmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        return WidgetSnapshot(
            latest = latest,
            thumbnail = thumb,
            weeklyDistMeters = streak.weeklyDistanceMeters,
            goal = goal,
            unit = unit,
            todayStepsText = numberFmt.format(todaySteps),
            dailyStepGoalText = numberFmt.format(stepState.dailyGoal),
            showSteps = todaySteps > 0 || (stepState.hasSensor && stepState.isPermissionGranted),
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
        val widget = StrvaaWidget()
        val ids = manager.getGlanceIds(StrvaaWidget::class.java)
        for (glanceId in ids) {
            updateAppWidgetState(appContext, glanceId) { prefs ->
                prefs[KEY_REVISION] = (prefs[KEY_REVISION] ?: 0) + 1
            }
            widget.update(appContext, glanceId)
        }
    }
}
