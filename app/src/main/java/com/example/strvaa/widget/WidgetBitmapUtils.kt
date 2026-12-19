package com.example.strvaa.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Build
import android.view.WindowManager
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.RunSession
import com.example.strvaa.ui.components.paletteFor
import com.example.strvaa.ui.components.sampleGradient
import com.example.strvaa.ui.components.speedToColor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object WidgetBitmapUtils {

    /**
     * Estimates Android's RemoteViews bitmap memory cap (6 * width * height bytes).
     */
    fun calculateWidgetMemoryCapBytes(context: Context): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = runCatching {
                context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds
            }.getOrNull()
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return 6L * bounds.width().toLong() * bounds.height().toLong()
            }
        }
        val dm = context.resources.displayMetrics
        return 6L * max(1, dm.widthPixels).toLong() * max(1, dm.heightPixels).toLong()
    }

    /**
     * Renders a compact RGB_565 (2 bytes/px) thumbnail of [session] bounded both by the widget's
     * target dp size and by the Android 17 per-image RemoteViews memory cap.
     */
    fun renderLatestPathThumbnail(
        context: Context,
        session: RunSession,
        targetSizeDp: Float = 104f,
        distinctImageCount: Int = 1,
    ): Bitmap? {
        if (session.points.size < 2) return null
        val density = context.resources.displayMetrics.density.coerceIn(1f, 4f)
        var sizePx = max(64, (targetSizeDp * density).toInt()).coerceAtMost(280)

        val perImageCap = calculateWidgetMemoryCapBytes(context) / max(1, distinctImageCount)
        val bytesPerPixel = 2L // RGB_565
        if (sizePx.toLong() * sizePx.toLong() * bytesPerPixel > perImageCap) {
            sizePx = max(48, sqrt((perImageCap / bytesPerPixel).toDouble()).toInt())
        }

        val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        val canvas = Canvas(bitmap)
        val palette = paletteFor(session.style, isDark = true)

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, sizePx.toFloat(),
                palette.bgTop.toArgb(),
                palette.bgBottom.toArgb(),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), bg)

        val projected = GeoMath.projectToLocalMeters(session.points)
        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        for (pt in projected) {
            minX = min(minX, pt.xMeters)
            maxX = max(maxX, pt.xMeters)
            minY = min(minY, pt.yMeters)
            maxY = max(maxY, pt.yMeters)
        }
        val pad = sizePx * 0.16f
        val span = max(max(maxX - minX, maxY - minY), 24.0)
        val scale = ((sizePx - pad * 2f) / span).toFloat()
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val wx = (minX + maxX) / 2.0
        val wy = (minY + maxY) / 2.0

        val sx = FloatArray(projected.size) { i -> cx + ((projected[i].xMeters - wx) * scale).toFloat() }
        val sy = FloatArray(projected.size) { i -> cy - ((projected[i].yMeters - wy) * scale).toFloat() }

        val path = Path()
        for (i in projected.indices) {
            if (i == 0 || session.points[i].segmentIndex != session.points[i - 1].segmentIndex) {
                path.moveTo(sx[i], sy[i])
            } else {
                path.lineTo(sx[i], sy[i])
            }
        }
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.08f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = palette.glowColor.toArgb()
        }
        canvas.drawPath(path, glow)

        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(3f, sizePx * 0.036f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val total = (projected.size - 1).coerceAtLeast(1)
        for (i in 1 until projected.size) {
            if (session.points[i].segmentIndex != session.points[i - 1].segmentIndex) continue
            val color = if (session.style == PathStyle.PACE) {
                speedToColor(session.points[i].speedMps, session.mode)
            } else {
                sampleGradient(palette, i.toFloat() / total)
            }
            stroke.color = color.toArgb()
            canvas.drawLine(sx[i - 1], sy[i - 1], sx[i], sy[i], stroke)
        }

        val dotR = max(3.5f, sizePx * 0.042f)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.haloRingColor.toArgb() }
        canvas.drawCircle(sx.first(), sy.first(), dotR * 1.4f, ring)
        canvas.drawCircle(sx.first(), sy.first(), dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.startColor.toArgb() })
        canvas.drawCircle(sx.last(), sy.last(), dotR * 1.4f, ring)
        canvas.drawCircle(sx.last(), sy.last(), dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.endColor.toArgb() })

        return bitmap
    }
}
