package com.example.strvaa.ui.components

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import com.example.strvaa.R
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.domain.GpxCodec
import com.example.strvaa.model.CollageLayout
import com.example.strvaa.model.CollagePeriod
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.PosterFormat
import com.example.strvaa.model.RunSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object PathPosterExporter {

    suspend fun exportAndShare(
        context: Context,
        session: RunSession,
        unit: DistanceUnit,
        isDark: Boolean,
        format: PosterFormat = PosterFormat.PORTRAIT,
        showSteps: Boolean = session.renderOptions.showStepsOnPoster,
        showStatsOnSticker: Boolean = true,
        photoUri: Uri? = null,
    ): Boolean {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                val bmp = if (photoUri != null) {
                    renderPhotoOverlayBitmap(context, photoUri, session, unit, showSteps, showStatsOnSticker)
                } else {
                    renderPosterBitmap(session, unit, isDark, format, showSteps, showStatsOnSticker)
                } ?: return@runCatching null
                val dir = File(context.cacheDir, "posters").apply { mkdirs() }
                val tag = if (photoUri != null) "photo" else format.name.lowercase()
                val outFile = File(dir, "strvaa_${tag}_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { stream ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
                bmp.recycle()
                outFile
            }.getOrNull()
        } ?: return false

        sharePngFile(
            context = context,
            file = file,
            caption = "${session.title} · ${Formatters.formatDistance(session.distanceMeters, unit)} in ${Formatters.formatDuration(session.durationMs)}",
        )
        return true
    }

    suspend fun saveToGallery(
        context: Context,
        session: RunSession,
        unit: DistanceUnit,
        isDark: Boolean,
        format: PosterFormat = PosterFormat.PORTRAIT,
        showSteps: Boolean = session.renderOptions.showStepsOnPoster,
        showStatsOnSticker: Boolean = true,
        photoUri: Uri? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = if (photoUri != null) {
                renderPhotoOverlayBitmap(context, photoUri, session, unit, showSteps, showStatsOnSticker)
            } else {
                renderPosterBitmap(session, unit, isDark, format, showSteps, showStatsOnSticker)
            } ?: return@runCatching false
            val prefix = if (photoUri != null) "Strvaa_Photo_" else "Strvaa_"
            val fileName = "$prefix${session.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)}_${System.currentTimeMillis()}.png"
            val ok = writeBitmapToGallery(context, bmp, fileName)
            bmp.recycle()
            ok
        }.getOrDefault(false)
    }

    suspend fun exportCollageAndShare(
        context: Context,
        sessions: List<RunSession>,
        period: CollagePeriod,
        layout: CollageLayout,
        style: PathStyle,
        unit: DistanceUnit,
        isDark: Boolean,
    ): Boolean {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                val bmp = renderCollageBitmap(sessions, period, layout, style, unit, isDark)
                val dir = File(context.cacheDir, "posters").apply { mkdirs() }
                val outFile = File(dir, "strvaa_collage_${period.name.lowercase()}_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { stream ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
                bmp.recycle()
                outFile
            }.getOrNull()
        } ?: return false

        val totalDist = sessions.sumOf { it.distanceMeters }
        sharePngFile(
            context = context,
            file = file,
            caption = "Strvaa ${period.label} · ${sessions.size} routes · ${Formatters.formatDistance(totalDist, unit)}",
        )
        return true
    }

    suspend fun saveCollageToGallery(
        context: Context,
        sessions: List<RunSession>,
        period: CollagePeriod,
        layout: CollageLayout,
        style: PathStyle,
        unit: DistanceUnit,
        isDark: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = renderCollageBitmap(sessions, period, layout, style, unit, isDark)
            val fileName = "Strvaa_Collage_${period.name.lowercase()}_${System.currentTimeMillis()}.png"
            val ok = writeBitmapToGallery(context, bmp, fileName)
            bmp.recycle()
            ok
        }.getOrDefault(false)
    }

    suspend fun shareGpx(context: Context, session: RunSession): Boolean {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                val xml = GpxCodec.encode(session)
                val dir = File(context.cacheDir, "gpx").apply { mkdirs() }
                val safeName = session.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "route" }
                val outFile = File(dir, "$safeName.gpx")
                outFile.writeText(xml, Charsets.UTF_8)
                outFile
            }.getOrNull()
        } ?: return false

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/gpx+xml"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${session.title}.gpx")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(shareIntent, context.getString(R.string.share_gpx_chooser)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        return true
    }

    private fun sharePngFile(context: Context, file: File, caption: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, context.getString(R.string.share_poster_chooser)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun writeBitmapToGallery(context: Context, bmp: Bitmap, fileName: String): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Strvaa")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        resolver.openOutputStream(uri)?.use { stream ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return true
    }

    fun renderPhotoOverlayBitmap(
        context: Context,
        photoUri: Uri,
        session: RunSession,
        unit: DistanceUnit,
        showSteps: Boolean,
        showStats: Boolean,
    ): Bitmap? {
        val raw = decodePhotoBitmap(context, photoUri) ?: return null
        val width = 1080
        val height = 1350
        val out = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Center-crop the photo into 4:5 poster frame
        val srcAspect = raw.width.toFloat() / raw.height.coerceAtLeast(1).toFloat()
        val dstAspect = width.toFloat() / height.toFloat()
        val srcRect = if (srcAspect > dstAspect) {
            val cropW = (raw.height * dstAspect).toInt().coerceAtMost(raw.width)
            val left = (raw.width - cropW) / 2
            Rect(left, 0, left + cropW, raw.height)
        } else {
            val cropH = (raw.width / dstAspect).toInt().coerceAtMost(raw.height)
            val top = (raw.height - cropH) / 2
            Rect(0, top, raw.width, top + cropH)
        }
        canvas.drawBitmap(raw, srcRect, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        raw.recycle()

        // Atmospheric scrim so route artwork & stats pop cleanly over any photo
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                height.toFloat(),
                intArrayOf(0x40000000, 0x26000000, 0x55000000, 0xCC06090E.toInt()),
                floatArrayOf(0f, 0.35f, 0.7f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)

        val palette = paletteFor(session.style, true)
        val artTop = 140f
        val artBottom = if (showStats) height - 310f else height - 140f
        drawSingleRoute(
            canvas = canvas,
            session = session,
            palette = palette,
            bounds = RectF(108f, artTop, width - 108f, artBottom),
            transparent = true,
        )

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xD8FFFFFF.toInt()
            textSize = 26f
            letterSpacing = 0.25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(6f, 0f, 2f, 0xAA000000.toInt())
        }
        canvas.drawText("STRVAA · ${session.mode.label.uppercase()}", 76f, 96f, brandPaint)

        if (showStats) {
            drawPosterFooter(
                canvas = canvas,
                session = session,
                unit = unit,
                palette = palette,
                width = width,
                height = height,
                format = PosterFormat.PORTRAIT,
                transparent = true,
                showSteps = showSteps,
            )
        }
        return out
    }

    private fun decodePhotoBitmap(context: Context, uri: Uri): Bitmap? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxDim = max(info.size.width, info.size.height)
                    if (maxDim > 1800) {
                        val scale = 1800f / maxDim
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1),
                        )
                    }
                }
            } else {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                var sample = 1
                val maxDim = max(opts.outWidth, opts.outHeight)
                while (maxDim / sample > 1800) sample *= 2
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                }
            }
        }.getOrNull()
    }

    fun renderPosterBitmap(
        session: RunSession,
        unit: DistanceUnit,
        isDark: Boolean,
        format: PosterFormat,
        showSteps: Boolean = session.renderOptions.showStepsOnPoster,
        showStatsOnSticker: Boolean = true,
    ): Bitmap {
        val width = format.width
        val height = format.height
        val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palette = paletteFor(session.style, if (format.transparent) true else isDark)
        val options = session.renderOptions

        if (format.transparent) {
            canvas.drawColor(Color.TRANSPARENT)
        } else {
            drawThemedBackdrop(canvas, width, height, palette, options.showGrid)
        }

        val showFooter = !format.transparent || showStatsOnSticker
        val artTop = if (format.transparent) 96f else if (format == PosterFormat.STORY) 310f else 190f
        val footerHeight = if (!showFooter) 96f else if (format == PosterFormat.STORY) 420f else if (format == PosterFormat.SQUARE) 260f else 310f
        val artBottom = height - footerHeight

        drawSingleRoute(
            canvas = canvas,
            session = session,
            palette = palette,
            bounds = RectF(96f, artTop, width - 96f, artBottom),
            transparent = format.transparent,
        )

        if (!format.transparent) {
            val subTextColor = palette.badgeText.copy(alpha = 0.58f).toArgb()
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = subTextColor
                textSize = 26f
                letterSpacing = 0.25f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText("STRVAA · ${session.mode.label.uppercase()}", 88f, 126f, brandPaint)

            val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = subTextColor
                textSize = 24f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(Formatters.formatDateShort(session.startedAtMs), width - 88f, 126f, datePaint)
        }

        if (showFooter) {
            drawPosterFooter(
                canvas = canvas,
                session = session,
                unit = unit,
                palette = palette,
                width = width,
                height = height,
                format = format,
                transparent = format.transparent,
                showSteps = showSteps,
            )
        }

        return bitmap
    }

    fun renderCollageBitmap(
        sessions: List<RunSession>,
        period: CollagePeriod,
        layout: CollageLayout,
        style: PathStyle,
        unit: DistanceUnit,
        isDark: Boolean,
    ): Bitmap {
        val width = 1080
        val height = 1920
        val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palette = paletteFor(style, isDark)
        drawThemedBackdrop(canvas, width, height, palette, showGrid = true)

        val textColor = palette.badgeText.toArgb()
        val subTextColor = palette.badgeText.copy(alpha = 0.6f).toArgb()

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subTextColor
            textSize = 26f
            letterSpacing = 0.25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("STRVAA · ROUTE ARCHIVE", 88f, 126f, brandPaint)

        val periodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 54f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(period.label, 88f, 198f, periodPaint)

        val valid = sessions.filter { it.points.size >= 2 }
        val artTop = 260f
        val artBottom = height - 410f
        val artLeft = 84f
        val artRight = width - 84f

        if (valid.isNotEmpty()) {
            when (layout) {
                CollageLayout.GRID -> {
                    val items = valid.take(16)
                    val cols = when {
                        items.size <= 1 -> 1
                        items.size <= 4 -> 2
                        items.size <= 9 -> 3
                        else -> 4
                    }
                    val rows = ceil(items.size / cols.toDouble()).toInt().coerceAtLeast(1)
                    val gap = 22f
                    val cellW = (artRight - artLeft - gap * (cols - 1)) / cols
                    val cellH = (artBottom - artTop - gap * (rows - 1)) / rows
                    val cellBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = palette.badgeText.copy(alpha = 0.05f).toArgb()
                    }
                    val cellBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = 2f
                        color = palette.badgeText.copy(alpha = 0.14f).toArgb()
                    }
                    val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = subTextColor
                        textSize = if (cols >= 4) 17f else 21f
                        textAlign = Paint.Align.CENTER
                    }

                    items.forEachIndexed { idx, s ->
                        val r = idx / cols
                        val c = idx % cols
                        val left = artLeft + c * (cellW + gap)
                        val top = artTop + r * (cellH + gap)
                        val rect = RectF(left, top, left + cellW, top + cellH)
                        canvas.drawRoundRect(rect, 22f, 22f, cellBgPaint)
                        canvas.drawRoundRect(rect, 22f, 22f, cellBorderPaint)

                        val inset = max(18f, min(cellW, cellH) * 0.14f)
                        val inner = RectF(left + inset, top + inset, left + cellW - inset, top + cellH - inset - 28f)
                        drawCompactRoutePath(
                            canvas = canvas,
                            session = s,
                            palette = palette,
                            bounds = inner,
                            strokeWidth = if (cols >= 4) 5.5f else if (cols == 3) 7.5f else 10f,
                            alpha = 1f,
                        )
                        canvas.drawText(
                            Formatters.formatDistance(s.distanceMeters, unit),
                            rect.centerX(),
                            rect.bottom - 14f,
                            captionPaint,
                        )
                    }
                }

                CollageLayout.LAYERED -> {
                    val items = valid.take(36)
                    val inner = RectF(artLeft + 16f, artTop + 24f, artRight - 16f, artBottom - 24f)
                    val alphaPerRoute = (1.6f / sqrt(items.size.toFloat())).coerceIn(0.28f, 0.92f)
                    items.forEachIndexed { idx, s ->
                        val t = if (items.size <= 1) 1f else idx.toFloat() / (items.size - 1)
                        val routeColor = sampleGradient(palette, t)
                        drawCompactRoutePath(
                            canvas = canvas,
                            session = s,
                            palette = palette,
                            bounds = inner,
                            strokeWidth = 7f,
                            alpha = alphaPerRoute,
                            overrideColor = routeColor.toArgb(),
                        )
                    }
                }
            }
        }

        // Totals footer
        val totalDist = sessions.sumOf { it.distanceMeters }
        val totalDur = sessions.sumOf { it.durationMs }
        val totalSteps = sessions.sumOf { it.steps }
        val baseLineY = height - 300f

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.badgeText.copy(alpha = 0.18f).toArgb()
            strokeWidth = 2f
        }
        canvas.drawLine(88f, baseLineY - 40f, width - 88f, baseLineY - 40f, dividerPaint)

        val statValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val statLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subTextColor
            textSize = 21f
            letterSpacing = 0.1f
        }
        val numFmt = NumberFormat.getIntegerInstance(Locale.getDefault())

        val row1 = listOf(
            Triple(88f, Formatters.formatDistance(totalDist, unit), "TOTAL DISTANCE"),
            Triple(560f, "${sessions.size}", if (sessions.size == 1) "ROUTE" else "ROUTES"),
        )
        for (col in row1) {
            canvas.drawText(col.second, col.first, baseLineY + 26f, statValuePaint)
            canvas.drawText(col.third, col.first, baseLineY + 58f, statLabelPaint)
        }

        val row2 = listOf(
            Triple(88f, Formatters.formatDuration(totalDur), "ACTIVE TIME"),
            Triple(560f, if (totalSteps > 0) numFmt.format(totalSteps) else "--", "WORKOUT STEPS"),
        )
        for (col in row2) {
            canvas.drawText(col.second, col.first, baseLineY + 148f, statValuePaint)
            canvas.drawText(col.third, col.first, baseLineY + 180f, statLabelPaint)
        }

        return bitmap
    }

    private fun drawThemedBackdrop(
        canvas: Canvas,
        width: Int,
        height: Int,
        palette: CanvasPalette,
        showGrid: Boolean,
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                palette.bgTop.toArgb(),
                palette.bgBottom.toArgb(),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val frameInset = 44f
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (palette.hasPosterFrame) 3f else 2f
            color = if (palette.hasPosterFrame) {
                palette.frameColor.toArgb()
            } else {
                palette.badgeText.copy(alpha = 0.14f).toArgb()
            }
        }
        canvas.drawRect(frameInset, frameInset, width - frameInset, height - frameInset, framePaint)

        if (showGrid && palette.gridMajor != androidx.compose.ui.graphics.Color.Transparent) {
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.gridMinor.toArgb()
                strokeWidth = 2f
            }
            val step = 54f
            var x = frameInset + step
            while (x < width - frameInset) {
                if (palette.gridIsDots) {
                    var y = frameInset + step
                    while (y < height - frameInset) {
                        canvas.drawCircle(x, y, 2.5f, gridPaint)
                        y += step
                    }
                } else {
                    canvas.drawLine(x, frameInset, x, height - frameInset, gridPaint)
                }
                x += step
            }
            if (!palette.gridIsDots) {
                var y = frameInset + step
                while (y < height - frameInset) {
                    canvas.drawLine(frameInset, y, width - frameInset, y, gridPaint)
                    y += step
                }
            }
        }
    }

    private fun drawSingleRoute(
        canvas: Canvas,
        session: RunSession,
        palette: CanvasPalette,
        bounds: RectF,
        transparent: Boolean,
    ) {
        val options = session.renderOptions
        val projected = GeoMath.projectToLocalMeters(session.points)
        if (projected.size < 2) return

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
        val spanX = max(maxX - minX, 30.0)
        val spanY = max(maxY - minY, 30.0)
        val scale = min(bounds.width() / spanX, bounds.height() / spanY).toFloat()
        val cx = bounds.centerX()
        val cy = bounds.centerY()
        val wx = (minX + maxX) / 2.0
        val wy = (minY + maxY) / 2.0

        val sx = FloatArray(projected.size) { i -> cx + ((projected[i].xMeters - wx) * scale).toFloat() }
        val sy = FloatArray(projected.size) { i -> cy - ((projected[i].yMeters - wy) * scale).toFloat() }
        val swMul = options.strokeWeight.multiplier

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 34f * swMul
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = palette.glowColor.toArgb()
        }
        val path = Path()
        for (i in projected.indices) {
            if (i == 0 || session.points[i].segmentIndex != session.points[i - 1].segmentIndex) {
                path.moveTo(sx[i], sy[i])
            } else {
                path.lineTo(sx[i], sy[i])
            }
        }
        canvas.drawPath(path, glowPaint)

        val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 14f * swMul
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
            segPaint.color = color.toArgb()
            canvas.drawLine(sx[i - 1], sy[i - 1], sx[i], sy[i], segPaint)
        }

        if (options.showArrows) {
            val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4.5f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = palette.arrowColor.toArgb()
            }
            var walked = 0f
            var nextAt = 90f
            for (i in 1 until projected.size) {
                if (session.points[i].segmentIndex != session.points[i - 1].segmentIndex) continue
                val dx = sx[i] - sx[i - 1]
                val dy = sy[i] - sy[i - 1]
                val len = hypot(dx, dy)
                if (len < 1f) continue
                val ux = dx / len
                val uy = dy / len
                val px = -uy
                val py = ux
                while (nextAt <= walked + len) {
                    val d = nextAt - walked
                    val ax = sx[i - 1] + ux * d
                    val ay = sy[i - 1] + uy * d
                    val ap = Path().apply {
                        moveTo(ax - ux * 8f + px * 9f, ay - uy * 8f + py * 9f)
                        lineTo(ax + ux * 8f, ay + uy * 8f)
                        lineTo(ax - ux * 8f - px * 9f, ay - uy * 8f - py * 9f)
                    }
                    canvas.drawPath(ap, arrowPaint)
                    nextAt += 130f
                }
                walked += len
            }
        }

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (transparent) Color.WHITE else palette.haloRingColor.toArgb()
        }
        if (options.showPins && session.pins.isNotEmpty()) {
            val origin = session.points.first()
            for (pin in session.pins) {
                val lp = GeoMath.projectPointRelativeTo(pin.latitude, pin.longitude, origin.latitude, origin.longitude)
                val px = cx + ((lp.xMeters - wx) * scale).toFloat()
                val py = cy - ((lp.yMeters - wy) * scale).toFloat()
                canvas.drawCircle(px, py, 16f, ringPaint)
                canvas.drawCircle(px, py, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pinColor(pin.type).toArgb() })
            }
        }

        val startPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.startColor.toArgb() }
        val endPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.endColor.toArgb() }
        canvas.drawCircle(sx.first(), sy.first(), 18f, ringPaint)
        canvas.drawCircle(sx.first(), sy.first(), 11f, startPaint)
        canvas.drawCircle(sx.last(), sy.last(), 18f, ringPaint)
        canvas.drawCircle(sx.last(), sy.last(), 11f, endPaint)
    }

    private fun drawCompactRoutePath(
        canvas: Canvas,
        session: RunSession,
        palette: CanvasPalette,
        bounds: RectF,
        strokeWidth: Float,
        alpha: Float,
        overrideColor: Int? = null,
    ) {
        val projected = GeoMath.projectToLocalMeters(session.points)
        if (projected.size < 2) return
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
        val spanX = max(maxX - minX, 20.0)
        val spanY = max(maxY - minY, 20.0)
        val scale = min(bounds.width() / spanX, bounds.height() / spanY).toFloat()
        val cx = bounds.centerX()
        val cy = bounds.centerY()
        val wx = (minX + maxX) / 2.0
        val wy = (minY + maxY) / 2.0

        val path = Path()
        for (i in projected.indices) {
            val x = cx + ((projected[i].xMeters - wx) * scale).toFloat()
            val y = cy - ((projected[i].yMeters - wy) * scale).toFloat()
            if (i == 0 || session.points[i].segmentIndex != session.points[i - 1].segmentIndex) {
                path.moveTo(x, y)
            } else {
                path.lineTo(x, y)
            }
        }
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth * 2.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = palette.glowColor.copy(alpha = (palette.glowColor.alpha * alpha).coerceIn(0f, 1f)).toArgb()
        }
        canvas.drawPath(path, glowPaint)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = overrideColor ?: sampleGradient(palette, 0.55f).toArgb()
            this.alpha = (alpha * 255f).toInt().coerceIn(25, 255)
        }
        canvas.drawPath(path, paint)
    }

    private fun drawPosterFooter(
        canvas: Canvas,
        session: RunSession,
        unit: DistanceUnit,
        palette: CanvasPalette,
        width: Int,
        height: Int,
        format: PosterFormat,
        transparent: Boolean,
        showSteps: Boolean,
    ) {
        val textColor = if (transparent) Color.WHITE else palette.badgeText.toArgb()
        val subTextColor = if (transparent) 0xCCFFFFFF.toInt() else palette.badgeText.copy(alpha = 0.58f).toArgb()
        val baseLineY = height - (if (format == PosterFormat.STORY) 310f else 220f)
        if (!transparent) {
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.badgeText.copy(alpha = 0.18f).toArgb()
                strokeWidth = 2f
            }
            canvas.drawLine(88f, baseLineY - 46f, width - 88f, baseLineY - 46f, dividerPaint)
        }

        if (session.renderOptions.showTitleOnPoster) {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = 46f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                if (transparent) setShadowLayer(8f, 0f, 3f, 0xAA000000.toInt())
            }
            canvas.drawText(session.title.take(28), 88f, baseLineY + 18f, titlePaint)
        }

        val statValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 40f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            if (transparent) setShadowLayer(8f, 0f, 3f, 0xAA000000.toInt())
        }
        val statLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subTextColor
            textSize = 21f
            letterSpacing = 0.1f
            if (transparent) setShadowLayer(4f, 0f, 2f, 0x99000000.toInt())
        }

        val thirdCol = if (showSteps) {
            val formattedSteps = if (session.steps > 0) {
                NumberFormat.getIntegerInstance(Locale.getDefault()).format(session.steps)
            } else {
                "--"
            }
            Triple(730f, formattedSteps, "STEPS")
        } else {
            Triple(730f, "${Formatters.formatPace(session.avgSpeedMps, unit)} ${unit.paceLabel}", "AVG PACE")
        }
        val cols = listOf(
            Triple(88f, Formatters.formatDistance(session.distanceMeters, unit), "DISTANCE"),
            Triple(410f, Formatters.formatDuration(session.durationMs), "DURATION"),
            thirdCol,
        )
        for (col in cols) {
            canvas.drawText(col.second, col.first, baseLineY + 102f, statValuePaint)
            canvas.drawText(col.third, col.first, baseLineY + 134f, statLabelPaint)
        }
    }
}
