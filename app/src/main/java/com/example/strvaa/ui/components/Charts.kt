package com.example.strvaa.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.strvaa.model.DayActivity
import com.example.strvaa.ui.theme.StrvaaColors
import kotlin.math.max
import kotlin.math.min

/**
 * Interactive line/area chart that syncs with the path replay slider.
 * Tapping or dragging anywhere scrubs [progress] (0f..1f).
 */
@Composable
fun SyncedProfileChart(
    values: List<Float>,
    progress: Float,
    lineColor: Color,
    onScrub: (Float) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 112.dp,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val cursorColor = MaterialTheme.colorScheme.onSurface

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(values.size) {
                detectTapGestures { offset ->
                    val p = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onScrub(p)
                }
            }
            .pointerInput(values.size) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val p = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onScrub(p)
                }
            }
    ) {
        if (values.size < 2) return@Canvas
        val padTop = 10.dp.toPx()
        val padBottom = 10.dp.toPx()
        val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)

        // Subtle horizontal guide lines
        for (i in 0..2) {
            val y = padTop + usableH * (i / 2f)
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }

        val minV = values.minOrNull() ?: 0f
        val maxV = values.maxOrNull() ?: 1f
        val span = max(maxV - minV, 0.25f)

        val linePath = Path()
        val fillPath = Path()
        val lastIdx = (values.size - 1).coerceAtLeast(1)

        for (i in values.indices) {
            val x = size.width * (i.toFloat() / lastIdx)
            val norm = ((values[i] - minV) / span).coerceIn(0f, 1f)
            val y = padTop + usableH * (1f - norm)
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, padTop + usableH)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, padTop + usableH)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.32f), lineColor.copy(alpha = 0.02f)),
                startY = padTop,
                endY = padTop + usableH,
            ),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Synced replay scrub marker
        val clamped = progress.coerceIn(0f, 1f)
        val cx = size.width * clamped
        val fIdx = clamped * lastIdx
        val i0 = fIdx.toInt().coerceIn(0, lastIdx)
        val i1 = min(lastIdx, i0 + 1)
        val frac = fIdx - i0
        val interp = values[i0] + (values[i1] - values[i0]) * frac
        val cy = padTop + usableH * (1f - ((interp - minV) / span).coerceIn(0f, 1f))

        drawLine(
            color = cursorColor.copy(alpha = 0.35f),
            start = Offset(cx, padTop),
            end = Offset(cx, padTop + usableH),
            strokeWidth = 1.2.dp.toPx(),
        )
        drawCircle(color = cursorColor, radius = 5.5.dp.toPx(), center = Offset(cx, cy))
        drawCircle(color = lineColor, radius = 3.2.dp.toPx(), center = Offset(cx, cy))
    }
}

@Composable
fun GoalProgressRing(
    progress: Float,
    color: Color,
    centerLabel: String,
    centerSub: String,
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = 9.dp.toPx()
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Black,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = centerSub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun StreakCalendarGrid(
    days: List<DayActivity>,
    modifier: Modifier = Modifier,
) {
    val maxDist = days.maxOfOrNull { it.distanceMeters }?.coerceAtLeast(1_000.0) ?: 1_000.0
    val rows = days.chunked(7)
    val emptyBg = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (week in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (day in week) {
                    val active = day.sessionCount > 0
                    val intensity = if (!active) 0f else (day.distanceMeters / maxDist).toFloat().coerceIn(0.32f, 1f)
                    val bg = if (active) StrvaaColors.Blaze.copy(alpha = intensity) else emptyBg
                    val cellShape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(cellShape)
                            .background(bg)
                            .then(
                                if (day.isToday) {
                                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, cellShape)
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = day.label,
                            fontSize = 10.sp,
                            fontWeight = if (active || day.isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
