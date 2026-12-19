package com.example.strvaa.ui.components

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.example.strvaa.R
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.RunSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Renders and encodes a 9:16 animated route replay MP4 video 100% offline
 * using Android's hardware/software H.264 [MediaCodec] + [MediaMuxer].
 */
object RouteReplayVideoExporter {

    private const val WIDTH = 720
    private const val HEIGHT = 1280
    private const val FPS = 30
    private const val BITRATE = 4_200_000
    private const val DRAW_FRAMES = 180 // 6.0 s drawing
    private const val HOLD_FRAMES = 36  // 1.2 s final hold
    private const val TOTAL_FRAMES = DRAW_FRAMES + HOLD_FRAMES

    suspend fun exportAndShare(
        context: Context,
        session: RunSession,
        unit: DistanceUnit,
        isDark: Boolean,
        showSteps: Boolean = session.renderOptions.showStepsOnPoster,
        onProgress: (Float) -> Unit = {},
    ): Boolean {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "videos").apply { mkdirs() }
                val outFile = File(dir, "strvaa_replay_${System.currentTimeMillis()}.mp4")
                encodeReplayMp4(session, unit, isDark, showSteps, outFile, onProgress)
                outFile
            }.getOrNull()
        } ?: return false

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "${session.title} · ${Formatters.formatDistance(session.distanceMeters, unit)} in ${Formatters.formatDuration(session.durationMs)}",
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, context.getString(R.string.share_video_chooser)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        return true
    }

    suspend fun saveToGallery(
        context: Context,
        session: RunSession,
        unit: DistanceUnit,
        isDark: Boolean,
        showSteps: Boolean = session.renderOptions.showStepsOnPoster,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "videos").apply { mkdirs() }
            val tempFile = File(dir, "strvaa_tmp_${System.currentTimeMillis()}.mp4")
            try {
                encodeReplayMp4(session, unit, isDark, showSteps, tempFile, onProgress)
                val safeName = session.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "Route" }
                val displayName = "Strvaa_Replay_${safeName}_${System.currentTimeMillis()}.mp4"
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Strvaa")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching false
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(tempFile).use { input ->
                        input.copyTo(out)
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                true
            } finally {
                tempFile.delete()
            }
        }.getOrDefault(false)
    }

    private fun encodeReplayMp4(
        session: RunSession,
        unit: DistanceUnit,
        isDark: Boolean,
        showSteps: Boolean,
        outputFile: File,
        onProgress: (Float) -> Unit,
    ) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        var outputFrameIndex = 0L
        val frameDurationUs = 1_000_000L / FPS
        val bufferInfo = MediaCodec.BufferInfo()

        val projected = GeoMath.projectToLocalMeters(session.points)
        val palette = paletteFor(session.style, isDark)
        val renderer = FrameRenderer(session, projected, palette, unit, showSteps)

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = codec.createInputSurface()
            codec.start()
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            fun drain(endOfStream: Boolean) {
                if (endOfStream) {
                    codec.signalEndOfInputStream()
                }
                while (true) {
                    val status = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        status >= 0 -> {
                            val encoded = codec.getOutputBuffer(status)
                            if (encoded != null) {
                                val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                                if (!isConfig && bufferInfo.size > 0 && muxerStarted) {
                                    encoded.position(bufferInfo.offset)
                                    encoded.limit(bufferInfo.offset + bufferInfo.size)
                                    bufferInfo.presentationTimeUs = outputFrameIndex * frameDurationUs
                                    outputFrameIndex++
                                    muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                                }
                            }
                            codec.releaseOutputBuffer(status, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            for (frame in 0 until TOTAL_FRAMES) {
                val rawT = (frame.toFloat() / (DRAW_FRAMES - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
                val eased = easeInOutCubic(rawT)
                val canvas = inputSurface.lockCanvas(null)
                try {
                    renderer.drawFrame(canvas, eased, frame)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drain(endOfStream = false)
                if (frame % 6 == 0 || frame == TOTAL_FRAMES - 1) {
                    onProgress((frame + 1).toFloat() / TOTAL_FRAMES.toFloat())
                }
            }
            drain(endOfStream = true)
            inputSurface.release()
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun easeInOutCubic(t: Float): Float {
        return if (t < 0.5f) {
            4f * t * t * t
        } else {
            1f - (-2f * t + 2f).pow(3) / 2f
        }
    }

    private class FrameRenderer(
        private val session: RunSession,
        private val projected: List<com.example.strvaa.model.LocalPoint>,
        private val palette: CanvasPalette,
        private val unit: DistanceUnit,
        private val showSteps: Boolean,
    ) {
        private val artTop = 210f
        private val artBottom = HEIGHT - 290f
        private val artLeft = 64f
        private val artRight = WIDTH - 64f

        private val sx: FloatArray
        private val sy: FloatArray
        private val fullPath = Path()

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, HEIGHT.toFloat(),
                palette.bgTop.toArgb(),
                palette.bgBottom.toArgb(),
                Shader.TileMode.CLAMP,
            )
        }
        private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (palette.hasPosterFrame) 2.5f else 1.5f
            color = if (palette.hasPosterFrame) {
                palette.frameColor.toArgb()
            } else {
                palette.badgeText.copy(alpha = 0.14f).toArgb()
            }
        }
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.gridMinor.toArgb()
            strokeWidth = 1.5f
        }
        private val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 8f * session.renderOptions.strokeWeight.multiplier
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = palette.badgeText.copy(alpha = 0.14f).toArgb()
        }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 24f * session.renderOptions.strokeWeight.multiplier
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = palette.glowColor.toArgb()
        }
        private val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 10f * session.renderOptions.strokeWeight.multiplier
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.haloRingColor.toArgb()
        }
        private val startPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.startColor.toArgb() }
        private val endPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.endColor.toArgb() }
        private val tipPulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.endColor.copy(alpha = 0.34f).toArgb() }
        private val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.badgeText.copy(alpha = 0.62f).toArgb()
            textSize = 18f
            letterSpacing = 0.25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.badgeText.copy(alpha = 0.56f).toArgb()
            textSize = 17f
            textAlign = Paint.Align.RIGHT
        }
        private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.badgeText.copy(alpha = 0.18f).toArgb()
            strokeWidth = 1.5f
        }
        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.badgeText.toArgb()
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val statValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.badgeText.toArgb()
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val statLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.badgeText.copy(alpha = 0.58f).toArgb()
            textSize = 15f
            letterSpacing = 0.1f
        }
        private val progressTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.badgeText.copy(alpha = 0.15f).toArgb()
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
        }
        private val progressBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.endColor.toArgb()
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
        }

        private val scale: Float
        private val cx = (artLeft + artRight) / 2f
        private val cy = (artTop + artBottom) / 2f
        private val wx: Double
        private val wy: Double
        private val totalDist = session.points.lastOrNull()?.distanceFromStartMeters?.coerceAtLeast(0.1) ?: 0.1

        init {
            if (projected.size >= 2) {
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
                scale = min((artRight - artLeft) / spanX, (artBottom - artTop) / spanY).toFloat()
                wx = (minX + maxX) / 2.0
                wy = (minY + maxY) / 2.0
                sx = FloatArray(projected.size) { i -> cx + ((projected[i].xMeters - wx) * scale).toFloat() }
                sy = FloatArray(projected.size) { i -> cy - ((projected[i].yMeters - wy) * scale).toFloat() }
                for (i in projected.indices) {
                    if (i == 0 || session.points[i].segmentIndex != session.points[i - 1].segmentIndex) {
                        fullPath.moveTo(sx[i], sy[i])
                    } else {
                        fullPath.lineTo(sx[i], sy[i])
                    }
                }
            } else {
                scale = 1f
                wx = 0.0
                wy = 0.0
                sx = FloatArray(0)
                sy = FloatArray(0)
            }
        }

        fun drawFrame(canvas: Canvas, progress: Float, frameIdx: Int) {
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

            val inset = 30f
            canvas.drawRect(inset, inset, WIDTH - inset, HEIGHT - inset, framePaint)

            if (session.renderOptions.showGrid && palette.gridMajor != androidx.compose.ui.graphics.Color.Transparent) {
                val step = 42f
                var x = inset + step
                while (x < WIDTH - inset) {
                    if (palette.gridIsDots) {
                        var y = inset + step
                        while (y < HEIGHT - inset) {
                            canvas.drawCircle(x, y, 1.8f, gridPaint)
                            y += step
                        }
                    } else {
                        canvas.drawLine(x, inset, x, HEIGHT - inset, gridPaint)
                    }
                    x += step
                }
                if (!palette.gridIsDots) {
                    var y = inset + step
                    while (y < HEIGHT - inset) {
                        canvas.drawLine(inset, y, WIDTH - inset, y, gridPaint)
                        y += step
                    }
                }
            }

            // Header
            canvas.drawText("STRVAA · ${session.mode.label.uppercase()}", 58f, 92f, brandPaint)
            canvas.drawText(Formatters.formatDateShort(session.startedAtMs), WIDTH - 58f, 92f, datePaint)

            if (sx.size >= 2) {
                // Subtle silhouette preview of full route
                canvas.drawPath(fullPath, ghostPaint)

                val targetDist = totalDist * progress
                val activePath = Path()
                var tipX = sx[0]
                var tipY = sy[0]
                activePath.moveTo(sx[0], sy[0])

                val segEndIdx: Int
                var foundEnd = sx.lastIndex
                for (i in 1 until sx.size) {
                    val prevDist = session.points[i - 1].distanceFromStartMeters
                    val currDist = session.points[i].distanceFromStartMeters
                    if (currDist <= targetDist) {
                        if (session.points[i].segmentIndex != session.points[i - 1].segmentIndex) {
                            activePath.moveTo(sx[i], sy[i])
                        } else {
                            activePath.lineTo(sx[i], sy[i])
                        }
                        tipX = sx[i]
                        tipY = sy[i]
                    } else {
                        val span = (currDist - prevDist).coerceAtLeast(0.01)
                        val partialT = ((targetDist - prevDist) / span).toFloat().coerceIn(0f, 1f)
                        if (session.points[i].segmentIndex == session.points[i - 1].segmentIndex) {
                            tipX = sx[i - 1] + (sx[i] - sx[i - 1]) * partialT
                            tipY = sy[i - 1] + (sy[i] - sy[i - 1]) * partialT
                            activePath.lineTo(tipX, tipY)
                        }
                        foundEnd = i
                        break
                    }
                }
                segEndIdx = foundEnd

                canvas.drawPath(activePath, glowPaint)

                val totalSegs = (sx.size - 1).coerceAtLeast(1)
                for (i in 1..segEndIdx) {
                    if (session.points[i].segmentIndex != session.points[i - 1].segmentIndex) continue
                    val prevDist = session.points[i - 1].distanceFromStartMeters
                    val currDist = session.points[i].distanceFromStartMeters
                    if (prevDist > targetDist) break
                    val color = if (session.style == PathStyle.PACE) {
                        speedToColor(session.points[i].speedMps, session.mode)
                    } else {
                        sampleGradient(palette, i.toFloat() / totalSegs)
                    }
                    segPaint.color = color.toArgb()
                    if (currDist <= targetDist) {
                        canvas.drawLine(sx[i - 1], sy[i - 1], sx[i], sy[i], segPaint)
                    } else {
                        val span = (currDist - prevDist).coerceAtLeast(0.01)
                        val t = ((targetDist - prevDist) / span).toFloat().coerceIn(0f, 1f)
                        val ex = sx[i - 1] + (sx[i] - sx[i - 1]) * t
                        val ey = sy[i - 1] + (sy[i] - sy[i - 1]) * t
                        canvas.drawLine(sx[i - 1], sy[i - 1], ex, ey, segPaint)
                    }
                }

                // Pins revealed progressively
                if (session.renderOptions.showPins && session.pins.isNotEmpty()) {
                    val origin = session.points.first()
                    for (pin in session.pins) {
                        if (pin.distanceFromStartMeters > targetDist) continue
                        val lp = GeoMath.projectPointRelativeTo(pin.latitude, pin.longitude, origin.latitude, origin.longitude)
                        val px = cx + ((lp.xMeters - wx) * scale).toFloat()
                        val py = cy - ((lp.yMeters - wy) * scale).toFloat()
                        canvas.drawCircle(px, py, 11f, ringPaint)
                        canvas.drawCircle(px, py, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pinColor(pin.type).toArgb() })
                    }
                }

                // Start dot + animated live beacon tip
                canvas.drawCircle(sx[0], sy[0], 13f, ringPaint)
                canvas.drawCircle(sx[0], sy[0], 8f, startPaint)

                val pulse = 1f + 0.35f * kotlin.math.sin(frameIdx * 0.25f)
                canvas.drawCircle(tipX, tipY, 20f * pulse, tipPulsePaint)
                canvas.drawCircle(tipX, tipY, 13f, ringPaint)
                canvas.drawCircle(tipX, tipY, 8.5f, endPaint)
            }

            // Footer with live ticking stats + replay progress bar
            val baseLineY = HEIGHT - 206f
            canvas.drawLine(58f, baseLineY - 34f, WIDTH - 58f, baseLineY - 34f, dividerPaint)

            if (session.renderOptions.showTitleOnPoster) {
                canvas.drawText(session.title.take(26), 58f, baseLineY + 12f, titlePaint)
            }

            val liveDist = session.distanceMeters * progress
            val liveDur = (session.durationMs * progress).toLong()
            val liveSteps = (session.steps * progress).toInt()
            val thirdVal = if (showSteps) {
                if (liveSteps > 0) NumberFormat.getIntegerInstance(Locale.getDefault()).format(liveSteps) else "--"
            } else {
                "${Formatters.formatPace(session.avgSpeedMps, unit)} ${unit.paceLabel}"
            }
            val thirdLabel = if (showSteps) "STEPS" else "AVG PACE"

            val cols = listOf(
                Triple(58f, Formatters.formatDistance(liveDist, unit), "DISTANCE"),
                Triple(282f, Formatters.formatDuration(liveDur), "DURATION"),
                Triple(486f, thirdVal, thirdLabel),
            )
            for (col in cols) {
                canvas.drawText(col.second, col.first, baseLineY + 72f, statValuePaint)
                canvas.drawText(col.third, col.first, baseLineY + 96f, statLabelPaint)
            }

            val barY = HEIGHT - 72f
            canvas.drawLine(58f, barY, WIDTH - 58f, barY, progressTrackPaint)
            val barEnd = 58f + (WIDTH - 116f) * progress
            canvas.drawLine(58f, barY, barEnd, barY, progressBarPaint)
        }
    }
}
