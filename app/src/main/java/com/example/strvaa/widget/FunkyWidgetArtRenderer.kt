package com.example.strvaa.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.example.strvaa.domain.DemoRouteGenerator
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DailyStepHistorySummary
import com.example.strvaa.model.RunSession
import com.example.strvaa.tracking.DailyStepState
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Four clean, high-contrast home screen widget palettes designed for AMOLED & light cards.
 */
enum class FunkyWidgetTheme(
    val label: String,
    val cardBg: Color,
    val chipBg: Color,
    val routePlateBg: Color,
    val accent: Color,
    val accentSecondary: Color,
    val onCard: Color,
    val onCardMuted: Color,
    val onAccent: Color,
    val gridEmpty: Color,
    val isVibrantSurface: Boolean = false,
) {
    EMERALD_DARK(
        label = "MINT",
        cardBg = Color(0xFF17181C),
        chipBg = Color(0xFF23252C),
        routePlateBg = Color(0xFF1E2027),
        accent = Color(0xFF22C55E),
        accentSecondary = Color(0xFF34D399),
        onCard = Color(0xFFF8FAFC),
        onCardMuted = Color(0xFF8B92A0),
        onAccent = Color(0xFF07140C),
        gridEmpty = Color(0xFF262932),
    ),
    BLAZE_DARK(
        label = "BLAZE",
        cardBg = Color(0xFF16171B),
        chipBg = Color(0xFF23252B),
        routePlateBg = Color(0xFF1E2026),
        accent = Color(0xFFFF5A1F),
        accentSecondary = Color(0xFFFFB020),
        onCard = Color(0xFFF8FAFC),
        onCardMuted = Color(0xFF8D93A0),
        onAccent = Color(0xFFFFFFFF),
        gridEmpty = Color(0xFF272930),
    ),
    POP_BERRY(
        label = "POP",
        cardBg = Color(0xFFD92B6B),
        chipBg = Color(0x36FFFFFF),
        routePlateBg = Color(0x24FFFFFF),
        accent = Color(0xFFFFFFFF),
        accentSecondary = Color(0xFFFFD166),
        onCard = Color(0xFFFFFFFF),
        onCardMuted = Color(0xDCFFFFFF),
        onAccent = Color(0xFF240814),
        gridEmpty = Color(0x33FFFFFF),
        isVibrantSurface = true,
    ),
    CLEAN_LIGHT(
        label = "LIGHT",
        cardBg = Color(0xFFF5F6F8),
        chipBg = Color(0xFFE6E9EF),
        routePlateBg = Color(0xFFECEEF2),
        accent = Color(0xFFFF5A1F),
        accentSecondary = Color(0xFF2563EB),
        onCard = Color(0xFF121418),
        onCardMuted = Color(0xFF6B7280),
        onAccent = Color(0xFFFFFFFF),
        gridEmpty = Color(0xFFDDE1E8),
    );

    companion object {
        fun fromIndex(index: Int): FunkyWidgetTheme =
            entries[Math.floorMod(index, entries.size)]
    }
}

/**
 * Pure-graphic bitmap renderers (zero baked text) so native Glance typography stays razor-sharp
 * and graphics scale cleanly with ContentScale.Fit without ever clipping on Samsung One UI.
 */
object FunkyWidgetArtRenderer {

    private fun allocateTransparentBitmap(
        context: Context,
        targetWidthDp: Float,
        targetHeightDp: Float,
        maxWidthPx: Int,
        maxHeightPx: Int,
        distinctImageCount: Int = 1,
    ): Bitmap {
        val density = context.resources.displayMetrics.density.coerceIn(1f, 3.5f)
        var w = max(48, (targetWidthDp * density).roundToInt()).coerceAtMost(maxWidthPx)
        var h = max(32, (targetHeightDp * density).roundToInt()).coerceAtMost(maxHeightPx)

        val capBytes = WidgetBitmapUtils.calculateWidgetMemoryCapBytes(context) / max(1, distinctImageCount)
        val bytesPerPixel = 4L // ARGB_8888 for clean transparency
        val pixels = w.toLong() * h.toLong()
        if (pixels * bytesPerPixel > capBytes) {
            val scale = sqrt((capBytes.toDouble() / (pixels * bytesPerPixel).toDouble())).coerceAtMost(1.0)
            w = max(32, (w * scale).toInt())
            h = max(24, (h * scale).toInt())
        }
        return createBitmap(w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Sleek concentric dual progress rings (outer = daily steps %, inner = weekly distance %),
     * styled to feel right at home next to fitness & LeetCode-style dashboard widgets.
     */
    fun renderDualProgressRing(
        context: Context,
        outerProgress: Float,
        innerProgress: Float,
        theme: FunkyWidgetTheme,
        distinctImageCount: Int = 2,
    ): Bitmap {
        val bmp = allocateTransparentBitmap(
            context = context,
            targetWidthDp = 52f,
            targetHeightDp = 52f,
            maxWidthPx = 156,
            maxHeightPx = 156,
            distinctImageCount = distinctImageCount,
        )
        val s = min(bmp.width, bmp.height).toFloat()
        val canvas = Canvas(bmp)
        val cx = bmp.width / 2f
        val cy = bmp.height / 2f

        val outerStroke = max(6f, s * 0.115f)
        val innerStroke = max(5f, s * 0.10f)
        val outerR = s * 0.41f
        val innerR = outerR - outerStroke - s * 0.055f

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = theme.gridEmpty.toArgb()
        }

        // Outer ring (Steps)
        trackPaint.strokeWidth = outerStroke
        val outerRect = RectF(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        canvas.drawOval(outerRect, trackPaint)
        val outerSweep = (outerProgress.coerceIn(0f, 1f) * 360f).coerceAtLeast(if (outerProgress > 0f) 14f else 0f)
        if (outerSweep > 0f) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = outerStroke
                strokeCap = Paint.Cap.ROUND
                color = theme.accent.toArgb()
            }
            canvas.drawArc(outerRect, -90f, outerSweep, false, p)
        }

        // Inner ring (Weekly distance)
        trackPaint.strokeWidth = innerStroke
        val innerRect = RectF(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
        canvas.drawOval(innerRect, trackPaint)
        val innerSweep = (innerProgress.coerceIn(0f, 1f) * 360f).coerceAtLeast(if (innerProgress > 0f) 14f else 0f)
        if (innerSweep > 0f) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = innerStroke
                strokeCap = Paint.Cap.ROUND
                color = theme.accentSecondary.toArgb()
            }
            canvas.drawArc(innerRect, -90f, innerSweep, false, p)
        }

        return bmp
    }

    /**
     * Clean single ring progress arc for compact 2x2 step widget.
     */
    fun renderSingleStepRing(
        context: Context,
        progress: Float,
        theme: FunkyWidgetTheme,
        distinctImageCount: Int = 2,
    ): Bitmap {
        val bmp = allocateTransparentBitmap(
            context = context,
            targetWidthDp = 44f,
            targetHeightDp = 44f,
            maxWidthPx = 132,
            maxHeightPx = 132,
            distinctImageCount = distinctImageCount,
        )
        val s = min(bmp.width, bmp.height).toFloat()
        val canvas = Canvas(bmp)
        val cx = bmp.width / 2f
        val cy = bmp.height / 2f
        val stroke = max(7f, s * 0.145f)
        val r = s * 0.40f
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)

        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = theme.gridEmpty.toArgb()
        }
        canvas.drawOval(rect, track)

        val sweep = (progress.coerceIn(0f, 1f) * 360f).coerceAtLeast(if (progress > 0f) 16f else 0f)
        if (sweep > 0f) {
            val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    theme.accent.toArgb(), theme.accentSecondary.toArgb(),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawArc(rect, -90f, sweep, false, arc)
        }
        return bmp
    }

    /**
     * GitHub / LeetCode-inspired 13-week (91-day) Activity Contribution Grid.
     * Pure rounded squares colored by daily step intensity + workout days. Zero text baked in!
     */
    fun renderContributionGrid(
        context: Context,
        stepState: DailyStepState,
        sessions: List<RunSession>,
        theme: FunkyWidgetTheme,
        weeks: Int = 13,
        nowMs: Long = System.currentTimeMillis(),
        distinctImageCount: Int = 2,
    ): Bitmap {
        val bmp = allocateTransparentBitmap(
            context = context,
            targetWidthDp = 300f,
            targetHeightDp = 96f,
            maxWidthPx = 560,
            maxHeightPx = 186,
            distinctImageCount = distinctImageCount,
        )
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        val canvas = Canvas(bmp)

        val rows = 7
        val cols = weeks.coerceIn(8, 16)
        val totalDays = rows * cols
        val todayKey = GeoMath.localDayKey(nowMs)
        val goal = stepState.dailyGoal.coerceAtLeast(1_000)

        val sessionStepsByDay = HashMap<Long, Int>()
        val workoutDays = HashSet<Long>()
        for (s in sessions) {
            if (s.isDemo) continue
            val k = GeoMath.localDayKey(s.startedAtMs)
            workoutDays.add(k)
            if (s.steps > 0) {
                sessionStepsByDay[k] = (sessionStepsByDay[k] ?: 0) + s.steps
            }
        }

        val gap = max(3f, min(w / (cols * 5.2f), h / (rows * 5.2f)))
        val cellW = (w - gap * (cols - 1)) / cols
        val cellH = (h - gap * (rows - 1)) / rows
        val cellSize = min(cellW, cellH)
        val gridW = cols * cellSize + (cols - 1) * gap
        val gridH = rows * cellSize + (rows - 1) * gap
        val startX = (w - gridW) / 2f
        val startY = (h - gridH) / 2f
        val radius = cellSize * 0.28f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val startDayKey = todayKey - (totalDays - 1).toLong()

        for (col in 0 until cols) {
            for (row in 0 until rows) {
                val idx = col * rows + row
                val dayKey = startDayKey + idx.toLong()
                val sensorSteps = if (dayKey == todayKey) {
                    if (stepState.dayKey == todayKey) stepState.todaySteps else 0
                } else {
                    stepState.historyByDay[dayKey] ?: 0
                }
                val steps = max(sensorSteps, sessionStepsByDay[dayKey] ?: 0)
                val hadWorkout = workoutDays.contains(dayKey)
                val ratio = steps.toFloat() / goal.toFloat()

                val level = when {
                    ratio >= 1.0f || (hadWorkout && ratio >= 0.7f) -> 4
                    ratio >= 0.65f || hadWorkout -> 3
                    ratio >= 0.35f -> 2
                    steps > 0 -> 1
                    else -> 0
                }

                paint.color = when (level) {
                    0 -> theme.gridEmpty.toArgb()
                    1 -> theme.accent.copy(alpha = if (theme.isVibrantSurface) 0.42f else 0.28f).toArgb()
                    2 -> theme.accent.copy(alpha = if (theme.isVibrantSurface) 0.62f else 0.52f).toArgb()
                    3 -> theme.accent.copy(alpha = if (theme.isVibrantSurface) 0.82f else 0.78f).toArgb()
                    else -> theme.accent.toArgb()
                }

                val left = startX + col * (cellSize + gap)
                val top = startY + row * (cellSize + gap)
                canvas.drawRoundRect(
                    RectF(left, top, left + cellSize, top + cellSize),
                    radius,
                    radius,
                    paint,
                )

                // Subtle highlight outline on today's square
                if (dayKey == todayKey) {
                    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = max(1.8f, cellSize * 0.11f)
                        color = theme.onCard.copy(alpha = 0.85f).toArgb()
                    }
                    canvas.drawRoundRect(
                        RectF(left + 1f, top + 1f, left + cellSize - 1f, top + cellSize - 1f),
                        radius,
                        radius,
                        ring,
                    )
                }
            }
        }

        return bmp
    }

    /**
     * Pure minimal 7-day vertical pill bars (zero text inside bitmap).
     */
    fun renderSevenDayPillBars(
        context: Context,
        summary: DailyStepHistorySummary,
        theme: FunkyWidgetTheme,
        distinctImageCount: Int = 2,
    ): Bitmap {
        val bmp = allocateTransparentBitmap(
            context = context,
            targetWidthDp = 150f,
            targetHeightDp = 38f,
            maxWidthPx = 300,
            maxHeightPx = 84,
            distinctImageCount = distinctImageCount,
        )
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        val canvas = Canvas(bmp)

        val days = summary.days.takeLast(7)
        if (days.isEmpty()) return bmp
        val goal = days.firstOrNull()?.goal ?: 8_000
        val maxVal = max(days.maxOfOrNull { it.steps } ?: 1_000, goal).coerceAtLeast(1_000)

        val slotW = w / days.size
        val barW = slotW * 0.48f
        val radius = barW * 0.5f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        for (i in days.indices) {
            val d = days[i]
            val bx = i * slotW + (slotW - barW) / 2f

            // Background full-height subtle track pill
            paint.color = theme.gridEmpty.toArgb()
            canvas.drawRoundRect(RectF(bx, 2f, bx + barW, h - 2f), radius, radius, paint)

            if (d.steps > 0) {
                val frac = (d.steps.toFloat() / maxVal).coerceIn(0.18f, 1f)
                val barH = max(barW, (h - 4f) * frac)
                paint.color = when {
                    d.isToday -> theme.accent.toArgb()
                    d.steps >= d.goal -> theme.accentSecondary.toArgb()
                    else -> theme.accent.copy(alpha = 0.55f).toArgb()
                }
                canvas.drawRoundRect(RectF(bx, h - 2f - barH, bx + barW, h - 2f), radius, radius, paint)
            }
        }
        return bmp
    }

    /**
     * Pure vector GPS route or layered Heatmap on transparent background.
     * Rendered with generous internal margin so ContentScale.Fit NEVER clips the route.
     */
    fun renderPureRouteGraphic(
        context: Context,
        sessions: List<RunSession>,
        heatmapMode: Boolean,
        theme: FunkyWidgetTheme,
        widthDp: Float = 220f,
        heightDp: Float = 150f,
        maxSidePx: Int = 360,
        distinctImageCount: Int = 1,
    ): Bitmap {
        val bmp = allocateTransparentBitmap(
            context = context,
            targetWidthDp = widthDp,
            targetHeightDp = heightDp,
            maxWidthPx = maxSidePx,
            maxHeightPx = maxSidePx,
            distinctImageCount = distinctImageCount,
        )
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        val canvas = Canvas(bmp)

        val pad = min(w, h) * 0.14f
        val rect = RectF(pad, pad, w - pad, h - pad)

        val realRoutes = sessions.filter { !it.isDemo && it.points.size >= 2 }
        val pool = realRoutes.ifEmpty { sessions.filter { it.points.size >= 2 } }

        if (heatmapMode && pool.size >= 2) {
            drawLayeredHeatmap(canvas, pool, rect, theme)
        } else {
            val hero = pool.firstOrNull() ?: DemoRouteGenerator.buildSampleSession(ActivityMode.RUN)
            drawCleanRoute(canvas, hero, rect, theme)
        }
        return bmp
    }

    private fun drawCleanRoute(
        canvas: Canvas,
        session: RunSession,
        rect: RectF,
        theme: FunkyWidgetTheme,
    ) {
        val pts = session.points
        if (pts.size < 2) return
        val projected = GeoMath.projectToLocalMeters(pts)
        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        for (p in projected) {
            minX = min(minX, p.xMeters)
            maxX = max(maxX, p.xMeters)
            minY = min(minY, p.yMeters)
            maxY = max(maxY, p.yMeters)
        }
        val spanX = max(maxX - minX, 20.0)
        val spanY = max(maxY - minY, 20.0)
        val scale = min(rect.width() / spanX, rect.height() / spanY).toFloat()
        val cx = rect.centerX()
        val cy = rect.centerY()
        val wx = (minX + maxX) / 2.0
        val wy = (minY + maxY) / 2.0

        val sx = FloatArray(projected.size) { i -> cx + ((projected[i].xMeters - wx) * scale).toFloat() }
        val sy = FloatArray(projected.size) { i -> cy - ((projected[i].yMeters - wy) * scale).toFloat() }

        val path = Path()
        for (i in projected.indices) {
            if (i == 0 || pts[i].segmentIndex != pts[i - 1].segmentIndex) {
                path.moveTo(sx[i], sy[i])
            } else {
                path.lineTo(sx[i], sy[i])
            }
        }

        val minDim = min(rect.width(), rect.height())
        val baseStroke = max(5f, minDim * 0.055f)

        // Soft luminous halo behind stroke on dark/vibrant cards
        if (theme != FunkyWidgetTheme.CLEAN_LIGHT) {
            val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = baseStroke * 2.5f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = theme.accent.copy(alpha = 0.22f).toArgb()
            }
            canvas.drawPath(path, glow)
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = baseStroke
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                theme.accent.toArgb(), theme.accentSecondary.toArgb(),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawPath(path, strokePaint)

        // Clean start & finish dots with card-color halo ring
        val dotR = max(5f, baseStroke * 0.85f)
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.cardBg.toArgb() }
        canvas.drawCircle(sx.first(), sy.first(), dotR * 1.45f, ringPaint)
        canvas.drawCircle(sx.first(), sy.first(), dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentSecondary.toArgb() })

        canvas.drawCircle(sx.last(), sy.last(), dotR * 1.45f, ringPaint)
        canvas.drawCircle(sx.last(), sy.last(), dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent.toArgb() })
    }

    private fun drawLayeredHeatmap(
        canvas: Canvas,
        sessions: List<RunSession>,
        rect: RectF,
        theme: FunkyWidgetTheme,
    ) {
        val cluster = GeoMath.dominantGeographicCluster(sessions).ifEmpty { sessions }.take(24)
        val projectedList = cluster.map { s -> s to GeoMath.projectToLocalMeters(s.points) }
        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        for (entry in projectedList) {
            for (p in entry.second) {
                minX = min(minX, p.xMeters)
                maxX = max(maxX, p.xMeters)
                minY = min(minY, p.yMeters)
                maxY = max(maxY, p.yMeters)
            }
        }
        val spanX = max(maxX - minX, 30.0)
        val spanY = max(maxY - minY, 30.0)
        val scale = min(rect.width() / spanX, rect.height() / spanY).toFloat()
        val cx = rect.centerX()
        val cy = rect.centerY()
        val wx = (minX + maxX) / 2.0
        val wy = (minY + maxY) / 2.0

        val strokeW = max(3.5f, min(rect.width(), rect.height()) * 0.032f)
        val colors = listOf(theme.accent, theme.accentSecondary)

        projectedList.forEachIndexed { idx, entry ->
            val session = entry.first
            val pts = entry.second
            val path = Path()
            for (i in pts.indices) {
                val x = cx + ((pts[i].xMeters - wx) * scale).toFloat()
                val y = cy - ((pts[i].yMeters - wy) * scale).toFloat()
                if (i == 0 || session.points[i].segmentIndex != session.points[i - 1].segmentIndex) {
                    path.moveTo(x, y)
                } else {
                    path.lineTo(x, y)
                }
            }
            val c = colors[idx % colors.size]
            if (theme != FunkyWidgetTheme.CLEAN_LIGHT) {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = strokeW * 2.2f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    color = c.copy(alpha = 0.18f).toArgb()
                }
                canvas.drawPath(path, glow)
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = c.copy(alpha = 0.85f).toArgb()
            }
            canvas.drawPath(path, p)
        }
    }
}
