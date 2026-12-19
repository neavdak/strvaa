package com.example.strvaa.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.strvaa.data.OsmTileStore
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.LocalPoint
import com.example.strvaa.model.PathRenderOptions
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.PinType
import com.example.strvaa.model.RoutePin
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.TrackPoint
import com.example.strvaa.ui.theme.StrvaaColors
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal data class CanvasPalette(
    val bgTop: Color,
    val bgBottom: Color,
    val gridMajor: Color,
    val gridMinor: Color,
    val gridIsDots: Boolean,
    val hasPosterFrame: Boolean,
    val frameColor: Color,
    val strokeStart: Color,
    val strokeMid: Color?,
    val strokeEnd: Color,
    val glowColor: Color,
    val ghostColor: Color,
    val arrowColor: Color,
    val startColor: Color,
    val endColor: Color,
    val haloRingColor: Color,
    val badgeBg: Color,
    val badgeText: Color,
    val milestoneFill: Color,
    val milestoneRing: Color,
)

internal fun styleSwatchColor(style: PathStyle): Color = when (style) {
    PathStyle.TRAIL -> StrvaaColors.Blaze
    PathStyle.PACE -> StrvaaColors.StartMint
    PathStyle.BLUEPRINT -> Color(0xFF1D9BF0)
    PathStyle.POSTER -> Color(0xFFD6CBB5)
    PathStyle.NEON -> Color(0xFF00F5D4)
    PathStyle.FOREST -> Color(0xFF4ADE80)
    PathStyle.SUNSET -> Color(0xFFFF6B9D)
    PathStyle.INK -> Color(0xFF64748B)
}

internal fun paletteFor(style: PathStyle, isDark: Boolean): CanvasPalette = when (style) {
    PathStyle.TRAIL -> if (isDark) {
        CanvasPalette(
            bgTop = Color(0xFF0E141C), bgBottom = Color(0xFF090D12),
            gridMajor = Color(0xFF222E3D), gridMinor = Color(0xFF17202B),
            gridIsDots = true, hasPosterFrame = false, frameColor = Color.Transparent,
            strokeStart = Color(0xFF00D68F), strokeMid = Color(0xFFFFB703), strokeEnd = Color(0xFFFF5A1F),
            glowColor = Color(0x55FF5A1F), ghostColor = Color(0x38FFFFFF),
            arrowColor = Color(0xEEFFFFFF), startColor = StrvaaColors.StartMint,
            endColor = StrvaaColors.Blaze, haloRingColor = Color.White,
            badgeBg = Color(0xB810161F), badgeText = Color(0xFFE2E8F0),
            milestoneFill = Color(0xFF0E141C), milestoneRing = Color(0xFFFFB86C),
        )
    } else {
        CanvasPalette(
            bgTop = Color(0xFFFDFEFE), bgBottom = Color(0xFFF1F4F8),
            gridMajor = Color(0xFFD2DBE6), gridMinor = Color(0xFFE4EAF1),
            gridIsDots = true, hasPosterFrame = false, frameColor = Color.Transparent,
            strokeStart = Color(0xFF00B87C), strokeMid = Color(0xFFFF9F1C), strokeEnd = Color(0xFFFF5216),
            glowColor = Color(0x38FF5A1F), ghostColor = Color(0x300F172A),
            arrowColor = Color(0xF0FFFFFF), startColor = Color(0xFF00B87C),
            endColor = StrvaaColors.Blaze, haloRingColor = Color.White,
            badgeBg = Color(0xCCFFFFFF), badgeText = Color(0xFF0F172A),
            milestoneFill = Color.White, milestoneRing = StrvaaColors.Blaze,
        )
    }

    PathStyle.PACE -> if (isDark) {
        CanvasPalette(
            bgTop = Color(0xFF10131A), bgBottom = Color(0xFF0A0C11),
            gridMajor = Color(0xFF232938), gridMinor = Color(0xFF171B26),
            gridIsDots = false, hasPosterFrame = false, frameColor = Color.Transparent,
            strokeStart = StrvaaColors.ZoneEasy, strokeMid = StrvaaColors.ZoneSteady, strokeEnd = StrvaaColors.ZoneFast,
            glowColor = Color(0x33FFFFFF), ghostColor = Color(0x2EFFFFFF),
            arrowColor = Color(0xF0FFFFFF), startColor = StrvaaColors.StartMint,
            endColor = StrvaaColors.FinishCoral, haloRingColor = Color.White,
            badgeBg = Color(0xB811151E), badgeText = Color(0xFFE2E8F0),
            milestoneFill = Color(0xFF10131A), milestoneRing = Color.White,
        )
    } else {
        CanvasPalette(
            bgTop = Color(0xFFFFFFFF), bgBottom = Color(0xFFF3F5F9),
            gridMajor = Color(0xFFD6DCE5), gridMinor = Color(0xFFE7ECF2),
            gridIsDots = false, hasPosterFrame = false, frameColor = Color.Transparent,
            strokeStart = StrvaaColors.ZoneEasy, strokeMid = StrvaaColors.ZoneSteady, strokeEnd = StrvaaColors.ZoneFast,
            glowColor = Color(0x220F172A), ghostColor = Color(0x260F172A),
            arrowColor = Color(0xF0FFFFFF), startColor = Color(0xFF00B87C),
            endColor = StrvaaColors.FinishCoral, haloRingColor = Color.White,
            badgeBg = Color(0xCCFFFFFF), badgeText = Color(0xFF0F172A),
            milestoneFill = Color.White, milestoneRing = Color(0xFF0F172A),
        )
    }

    PathStyle.BLUEPRINT -> CanvasPalette(
        bgTop = Color(0xFF0A1E3D), bgBottom = Color(0xFF061329),
        gridMajor = Color(0xFF1D4B86), gridMinor = Color(0xFF102E57),
        gridIsDots = false, hasPosterFrame = true, frameColor = Color(0x8053C9FF),
        strokeStart = Color(0xFF7BE8FF), strokeMid = null, strokeEnd = Color(0xFFFFFFFF),
        glowColor = Color(0x6638D9FF), ghostColor = Color(0x407BE8FF),
        arrowColor = Color(0xFF0A1E3D), startColor = Color(0xFF4DFFBE),
        endColor = Color(0xFFFFD166), haloRingColor = Color(0xFF0A1E3D),
        badgeBg = Color(0xB8081832), badgeText = Color(0xFFC8F3FF),
        milestoneFill = Color(0xFF0A1E3D), milestoneRing = Color(0xFF7BE8FF),
    )

    PathStyle.POSTER -> if (isDark) {
        CanvasPalette(
            bgTop = Color(0xFF151513), bgBottom = Color(0xFF10100E),
            gridMajor = Color.Transparent, gridMinor = Color.Transparent,
            gridIsDots = false, hasPosterFrame = true, frameColor = Color(0x4DF3EFE6),
            strokeStart = Color(0xFFF3EFE6), strokeMid = null, strokeEnd = Color(0xFFF3EFE6),
            glowColor = Color(0x18F3EFE6), ghostColor = Color(0x2EF3EFE6),
            arrowColor = Color(0xFFFF5A1F), startColor = StrvaaColors.StartMint,
            endColor = StrvaaColors.Blaze, haloRingColor = Color(0xFF151513),
            badgeBg = Color(0xB8181816), badgeText = Color(0xFFF3EFE6),
            milestoneFill = Color(0xFF151513), milestoneRing = Color(0xFFF3EFE6),
        )
    } else {
        CanvasPalette(
            bgTop = Color(0xFFF7F2E8), bgBottom = Color(0xFFEFE8DA),
            gridMajor = Color.Transparent, gridMinor = Color.Transparent,
            gridIsDots = false, hasPosterFrame = true, frameColor = Color(0x55181816),
            strokeStart = Color(0xFF181816), strokeMid = null, strokeEnd = Color(0xFF181816),
            glowColor = Color(0x14181816), ghostColor = Color(0x26181816),
            arrowColor = Color(0xFFFF5A1F), startColor = Color(0xFF009966),
            endColor = StrvaaColors.Blaze, haloRingColor = Color(0xFFF7F2E8),
            badgeBg = Color(0xCCF7F2E8), badgeText = Color(0xFF181816),
            milestoneFill = Color(0xFFF7F2E8), milestoneRing = Color(0xFF181816),
        )
    }

    PathStyle.NEON -> CanvasPalette(
        bgTop = Color(0xFF06040D), bgBottom = Color(0xFF0F0520),
        gridMajor = Color(0xFF2B124C), gridMinor = Color(0xFF190A2E),
        gridIsDots = true, hasPosterFrame = false, frameColor = Color.Transparent,
        strokeStart = Color(0xFF00F5D4), strokeMid = Color(0xFF7B2CBF), strokeEnd = Color(0xFFFF2A85),
        glowColor = Color(0x88FF2A85), ghostColor = Color(0x3800F5D4),
        arrowColor = Color(0xFFFFFFFF), startColor = Color(0xFF00F5D4),
        endColor = Color(0xFFFF2A85), haloRingColor = Color.White,
        badgeBg = Color(0xC20C0618), badgeText = Color(0xFFE9D8FD),
        milestoneFill = Color(0xFF090414), milestoneRing = Color(0xFF00F5D4),
    )

    PathStyle.FOREST -> if (isDark) {
        CanvasPalette(
            bgTop = Color(0xFF0C1A14), bgBottom = Color(0xFF07110D),
            gridMajor = Color(0xFF1F3D2F), gridMinor = Color(0xFF142920),
            gridIsDots = false, hasPosterFrame = false, frameColor = Color.Transparent,
            strokeStart = Color(0xFFA7F3D0), strokeMid = Color(0xFF34D399), strokeEnd = Color(0xFFFBBF24),
            glowColor = Color(0x4D34D399), ghostColor = Color(0x33A7F3D0),
            arrowColor = Color(0xFF07110D), startColor = Color(0xFF34D399),
            endColor = Color(0xFFFBBF24), haloRingColor = Color(0xFF0C1A14),
            badgeBg = Color(0xC0091611), badgeText = Color(0xFFD1FAE5),
            milestoneFill = Color(0xFF0C1A14), milestoneRing = Color(0xFFA7F3D0),
        )
    } else {
        CanvasPalette(
            bgTop = Color(0xFFF2F6F1), bgBottom = Color(0xFFE4ECE2),
            gridMajor = Color(0xFFC2D2BF), gridMinor = Color(0xFFD5E1D2),
            gridIsDots = false, hasPosterFrame = false, frameColor = Color.Transparent,
            strokeStart = Color(0xFF047857), strokeMid = Color(0xFF16A34A), strokeEnd = Color(0xFFD97706),
            glowColor = Color(0x3316A34A), ghostColor = Color(0x2E064E3B),
            arrowColor = Color(0xFFFFFFFF), startColor = Color(0xFF047857),
            endColor = Color(0xFFD97706), haloRingColor = Color.White,
            badgeBg = Color(0xCCF2F6F1), badgeText = Color(0xFF064E3B),
            milestoneFill = Color.White, milestoneRing = Color(0xFF047857),
        )
    }

    PathStyle.SUNSET -> CanvasPalette(
        bgTop = Color(0xFF1E1028), bgBottom = Color(0xFF0D0816),
        gridMajor = Color(0xFF3B204A), gridMinor = Color(0xFF261333),
        gridIsDots = true, hasPosterFrame = false, frameColor = Color.Transparent,
        strokeStart = Color(0xFFFFD166), strokeMid = Color(0xFFFF6B6B), strokeEnd = Color(0xFFC77DFF),
        glowColor = Color(0x66FF6B6B), ghostColor = Color(0x33FFD166),
        arrowColor = Color(0xFFFFFFFF), startColor = Color(0xFFFFD166),
        endColor = Color(0xFFC77DFF), haloRingColor = Color.White,
        badgeBg = Color(0xC2170B22), badgeText = Color(0xFFFFE8D6),
        milestoneFill = Color(0xFF190C24), milestoneRing = Color(0xFFFFD166),
    )

    PathStyle.INK -> if (isDark) {
        CanvasPalette(
            bgTop = Color(0xFF0B0B0C), bgBottom = Color(0xFF050506),
            gridMajor = Color(0xFF222225), gridMinor = Color(0xFF161618),
            gridIsDots = false, hasPosterFrame = true, frameColor = Color(0x40FFFFFF),
            strokeStart = Color(0xFFCBD5E1), strokeMid = null, strokeEnd = Color(0xFFFFFFFF),
            glowColor = Color(0x28FFFFFF), ghostColor = Color(0x28FFFFFF),
            arrowColor = Color(0xFF0B0B0C), startColor = Color(0xFFE2E8F0),
            endColor = Color(0xFFFFFFFF), haloRingColor = Color(0xFF0B0B0C),
            badgeBg = Color(0xC00E0E10), badgeText = Color(0xFFF8FAFC),
            milestoneFill = Color(0xFF0B0B0C), milestoneRing = Color(0xFFFFFFFF),
        )
    } else {
        CanvasPalette(
            bgTop = Color(0xFFFFFFFF), bgBottom = Color(0xFFF8FAFC),
            gridMajor = Color(0xFFE2E8F0), gridMinor = Color(0xFFF1F5F9),
            gridIsDots = false, hasPosterFrame = true, frameColor = Color(0x400F172A),
            strokeStart = Color(0xFF334155), strokeMid = null, strokeEnd = Color(0xFF020617),
            glowColor = Color(0x180F172A), ghostColor = Color(0x260F172A),
            arrowColor = Color(0xFFFFFFFF), startColor = Color(0xFF334155),
            endColor = Color(0xFF020617), haloRingColor = Color.White,
            badgeBg = Color(0xCCFFFFFF), badgeText = Color(0xFF020617),
            milestoneFill = Color.White, milestoneRing = Color(0xFF020617),
        )
    }
}

internal fun sampleGradient(palette: CanvasPalette, t: Float): Color {
    val c = t.coerceIn(0f, 1f)
    val mid = palette.strokeMid ?: return lerp(palette.strokeStart, palette.strokeEnd, c)
    return if (c < 0.5f) {
        lerp(palette.strokeStart, mid, c * 2f)
    } else {
        lerp(mid, palette.strokeEnd, (c - 0.5f) * 2f)
    }
}

internal fun speedToColor(speedMps: Float, mode: ActivityMode): Color {
    val low = if (mode == ActivityMode.WALK) 0.9f else 2.1f
    val high = if (mode == ActivityMode.WALK) 1.9f else 4.1f
    val t = ((speedMps - low) / (high - low)).coerceIn(0f, 1f)
    return when {
        t < 0.33f -> lerp(StrvaaColors.ZoneEasy, StrvaaColors.ZoneSteady, t / 0.33f)
        t < 0.66f -> lerp(StrvaaColors.ZoneSteady, StrvaaColors.ZoneBrisk, (t - 0.33f) / 0.33f)
        else -> lerp(StrvaaColors.ZoneBrisk, StrvaaColors.ZoneFast, (t - 0.66f) / 0.34f)
    }
}

internal fun pinColor(type: PinType): Color = when (type) {
    PinType.CHECKPOINT -> Color(0xFFFFC107)
    PinType.WATER -> Color(0xFF38BDF8)
    PinType.VIEW -> Color(0xFF34D399)
    PinType.REST -> Color(0xFFA78BFA)
    PinType.HILL -> Color(0xFFFF6B35)
    PinType.NOTE -> Color(0xFFF472B6)
}

@Composable
fun PathDesignCanvas(
    points: List<TrackPoint>,
    style: PathStyle,
    mode: ActivityMode,
    unit: DistanceUnit,
    modifier: Modifier = Modifier,
    options: PathRenderOptions = PathRenderOptions(),
    pins: List<RoutePin> = emptyList(),
    ghostPoints: List<TrackPoint> = emptyList(),
    isIndoor: Boolean = false,
    isLive: Boolean = false,
    liveBearingDeg: Float = 0f,
    hasLiveBearing: Boolean = false,
    replayProgress: Float = 1f,
    interactive: Boolean = false,
    isThumbnail: Boolean = false,
    showOverlays: Boolean = !isThumbnail,
    emptyTitle: String = "Ready to trace your path",
    emptySubtitle: String = "Start moving to watch your route design appear",
    topStartOverlay: (@Composable () -> Unit)? = null,
    topEndOverlay: (@Composable () -> Unit)? = null,
    bottomEndOverlay: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val palette = remember(style, isDark) { paletteFor(style, isDark) }

    val anchorPoint = points.firstOrNull() ?: ghostPoints.firstOrNull()
    val originLat = anchorPoint?.latitude ?: 0.0
    val originLon = anchorPoint?.longitude ?: 0.0

    val projectedFull = remember(points, originLat, originLon) {
        if (points.isEmpty()) emptyList() else GeoMath.projectRelativeTo(points, originLat, originLon)
    }
    val projectedGhost = remember(ghostPoints, originLat, originLon, points.isEmpty()) {
        if (ghostPoints.isEmpty()) {
            emptyList()
        } else {
            val gFirst = ghostPoints.first()
            val gap = GeoMath.distanceMeters(originLat, originLon, gFirst.latitude, gFirst.longitude)
            if (gap <= 1_500.0) {
                GeoMath.projectRelativeTo(ghostPoints, originLat, originLon)
            } else {
                // Align at start if ghost route was recorded in another location
                GeoMath.projectToLocalMeters(ghostPoints)
            }
        }
    }
    val projectedPins = remember(pins, originLat, originLon) {
        pins.map { pin -> pin to GeoMath.projectPointRelativeTo(pin.latitude, pin.longitude, originLat, originLon) }
    }

    val activePoints = remember(points, replayProgress) {
        if (replayProgress >= 0.999f) points else GeoMath.sliceByProgress(points, replayProgress)
    }
    val projectedActive = remember(activePoints, points, originLat, originLon) {
        if (activePoints === points) {
            projectedFull
        } else if (activePoints.isEmpty()) {
            emptyList()
        } else {
            GeoMath.projectRelativeTo(activePoints, originLat, originLon)
        }
    }

    val framingPoints = remember(projectedFull, projectedGhost) {
        if (projectedGhost.isEmpty()) projectedFull else projectedFull + projectedGhost
    }

    var userZoom by remember { mutableFloatStateOf(1f) }
    var userPan by remember { mutableStateOf(Offset.Zero) }
    val isTransformed = userZoom > 1.02f || userZoom < 0.98f || userPan.getDistance() > 4f
    var tileTick by remember { mutableIntStateOf(0) }

    val pulsePhase = if (isLive || (points.isEmpty() && !isThumbnail)) {
        val transition = rememberInfiniteTransition(label = "radarPulse")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pulsePhase",
        )
        value
    } else {
        0f
    }

    val shape = RoundedCornerShape(if (isThumbnail) 16.dp else 26.dp)
    val canShowOsm = options.showStreetMap && !isThumbnail && !isIndoor && anchorPoint != null

    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom)))
            .border(
                width = 1.dp,
                color = if (isDark) Color(0x22FFFFFF) else Color(0x160F172A),
                shape = shape,
            )
            .then(
                if (interactive && framingPoints.isNotEmpty()) {
                    Modifier.pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            userZoom = (userZoom * zoom).coerceIn(0.55f, 10f)
                            userPan += pan
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        val transform = remember(framingPoints, widthPx, heightPx, userZoom, userPan, isThumbnail) {
            computeCamera(
                points = framingPoints,
                widthPx = widthPx,
                heightPx = heightPx,
                paddingFraction = if (isThumbnail) 0.16f else 0.17f,
                userZoom = userZoom,
                userPan = userPan,
            )
        }

        // Optional OSM tile coordinate computation
        val tilePlan = remember(canShowOsm, transform, originLat, originLon, widthPx, heightPx) {
            if (!canShowOsm) {
                null
            } else {
                val centerLL = GeoMath.offsetLatLon(originLat, originLon, transform.centerWorldX, transform.centerWorldY)
                val cosLat = cos(Math.toRadians(centerLL.first)).coerceAtLeast(0.1)
                val z = log2((transform.pxPerMeter * 156543.03392 * cosLat).coerceAtLeast(1.0))
                    .roundToInt()
                    .coerceIn(11, 18)
                val frac = GeoMath.latLonToTileFraction(centerLL.first, centerLL.second, z)
                val metersPerTile = 156543.03392 * cosLat * 256.0 / (1 shl z).toDouble()
                val tilePx = (metersPerTile * transform.pxPerMeter).toFloat().coerceAtLeast(64f)
                val minTx = floor(frac.first - widthPx / (2f * tilePx)).toInt()
                val maxTx = floor(frac.first + widthPx / (2f * tilePx)).toInt()
                val minTy = floor(frac.second - heightPx / (2f * tilePx)).toInt()
                val maxTy = floor(frac.second + heightPx / (2f * tilePx)).toInt()
                val maxIdx = (1 shl z) - 1
                val tiles = mutableListOf<Pair<Int, Int>>()
                for (tx in minTx..maxTx) {
                    val wrappedX = ((tx % (1 shl z)) + (1 shl z)) % (1 shl z)
                    for (ty in minTy.coerceAtLeast(0)..maxTy.coerceAtMost(maxIdx)) {
                        if (tiles.size < 25) tiles.add(wrappedX to ty)
                    }
                }
                TilePlan(z, frac.first, frac.second, tilePx, tiles)
            }
        }

        LaunchedEffect(tilePlan) {
            val plan = tilePlan ?: return@LaunchedEffect
            for (coord in plan.tiles) {
                if (OsmTileStore.peek(plan.zoom, coord.first, coord.second) == null) {
                    launch {
                        if (OsmTileStore.load(context, plan.zoom, coord.first, coord.second) != null) {
                            tileTick++
                        }
                    }
                }
            }
        }

        val scaleBarMeters = remember(transform.pxPerMeter) {
            val targetPx = with(density) { 64.dp.toPx() }
            GeoMath.niceScaleMeters((targetPx / transform.pxPerMeter).toDouble())
        }
        val scaleBarWidthDp = with(density) {
            (scaleBarMeters * transform.pxPerMeter).toFloat().coerceIn(28f, widthPx * 0.35f).toDp()
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read tileTick to invalidate canvas as tiles stream in
            if (tileTick < 0) return@Canvas

            if (tilePlan != null) {
                val n = 1 shl tilePlan.zoom
                val tileSizeInt = IntSize(ceil(tilePlan.tilePx).toInt() + 1, ceil(tilePlan.tilePx).toInt() + 1)
                for (coord in tilePlan.tiles) {
                    val bmp = OsmTileStore.peek(tilePlan.zoom, coord.first, coord.second) ?: continue
                    var dxTiles = coord.first - tilePlan.centerTileX
                    if (dxTiles > n / 2) dxTiles -= n
                    if (dxTiles < -n / 2) dxTiles += n
                    val dyTiles = coord.second - tilePlan.centerTileY
                    val left = (size.width / 2f + dxTiles * tilePlan.tilePx).roundToInt()
                    val top = (size.height / 2f + dyTiles * tilePlan.tilePx).roundToInt()
                    drawImage(
                        image = bmp.asImageBitmap(),
                        dstOffset = IntOffset(left, top),
                        dstSize = tileSizeInt,
                    )
                }
                drawRect(if (isDark) Color(0x66090D12) else Color(0x28FFFFFF))
            } else if (options.showGrid) {
                drawBackgroundGrid(
                    palette = palette,
                    transform = transform,
                    isThumbnail = isThumbnail,
                )
            }

            if (palette.hasPosterFrame && tilePlan == null) {
                drawPosterFrame(palette = palette, isThumbnail = isThumbnail)
            }

            // Ghost reference route (follow-again)
            if (projectedGhost.size >= 2) {
                val ghostScreen = projectedGhost.map { transform.toScreen(it) }
                drawDashedGhostRoute(
                    screenPoints = ghostScreen,
                    trackPoints = ghostPoints,
                    color = palette.ghostColor.copy(alpha = 0.65f),
                    strokeWidth = (if (isThumbnail) 2.2.dp else 4.2.dp).toPx(),
                )
            }

            if (points.isEmpty()) {
                if (!isThumbnail) {
                    drawIdleRadar(center = center, palette = palette, phase = pulsePhase)
                }
                return@Canvas
            }

            val fullScreen = projectedFull.map { transform.toScreen(it) }
            val activeScreen = projectedActive.map { transform.toScreen(it) }
            val strokeScale = options.strokeWeight.multiplier
            val showReplayGhost = replayProgress < 0.999f && fullScreen.size >= 2

            if (showReplayGhost) {
                drawGhostRoute(
                    screenPoints = fullScreen,
                    trackPoints = points,
                    color = palette.ghostColor,
                    strokeWidth = (if (isThumbnail) 2.5.dp else 4.dp).toPx() * strokeScale,
                )
            }

            drawRoutePath(
                screenPoints = activeScreen,
                trackPoints = activePoints,
                style = style,
                mode = mode,
                palette = palette,
                isThumbnail = isThumbnail,
                strokeScale = strokeScale,
            )

            if (options.showArrows && activeScreen.size >= 2) {
                drawDirectionArrows(
                    screenPoints = activeScreen,
                    trackPoints = activePoints,
                    color = palette.arrowColor,
                    isThumbnail = isThumbnail,
                )
            }

            if (options.showMilestones && !isThumbnail && activePoints.size >= 2) {
                drawMilestones(
                    screenPoints = activeScreen,
                    trackPoints = activePoints,
                    unit = unit,
                    palette = palette,
                )
            }

            if (options.showPins && !isThumbnail && projectedPins.isNotEmpty()) {
                drawPins(
                    pins = projectedPins,
                    transform = transform,
                    ringColor = palette.haloRingColor,
                )
            }

            if (activeScreen.isNotEmpty()) {
                drawStartMarker(
                    position = activeScreen.first(),
                    palette = palette,
                    isThumbnail = isThumbnail,
                )
            }

            if (activeScreen.size >= 2 || isLive) {
                val tip = activeScreen.last()
                val tipBearing = when {
                    isLive && hasLiveBearing -> liveBearingDeg
                    activeScreen.size >= 2 -> {
                        val prev = activeScreen[activeScreen.lastIndex - 1]
                        GeoMath.normalizeAngle(
                            Math.toDegrees(atan2((tip.x - prev.x).toDouble(), (prev.y - tip.y).toDouble())).toFloat()
                        )
                    }
                    else -> 0f
                }
                drawEndMarker(
                    position = tip,
                    bearingDeg = tipBearing,
                    showHeadingCone = isLive && (hasLiveBearing || activeScreen.size >= 2),
                    pulsePhase = if (isLive) pulsePhase else null,
                    palette = palette,
                    isThumbnail = isThumbnail,
                    isReplay = replayProgress < 0.999f,
                )
            }
        }

        if (points.isEmpty() && !isThumbnail) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp)
                    .padding(top = 112.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = emptyTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.badgeText,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = emptySubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.badgeText.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (topStartOverlay != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            ) {
                topStartOverlay()
            }
        }

        if (topEndOverlay != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                topEndOverlay()
            }
        } else if (showOverlays) {
            CompassBadge(
                palette = palette,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
            )
        }

        if (showOverlays) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (framingPoints.size >= 2) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.badgeBg)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = Formatters.formatShortMeters(scaleBarMeters, unit),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.badgeText,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Box(modifier = Modifier.width(1.5.dp).height(5.dp).background(palette.badgeText.copy(alpha = 0.8f)))
                            Box(modifier = Modifier.width(scaleBarWidthDp).height(1.5.dp).background(palette.badgeText.copy(alpha = 0.8f)))
                            Box(modifier = Modifier.width(1.5.dp).height(5.dp).background(palette.badgeText.copy(alpha = 0.8f)))
                        }
                    }
                }
                if (style == PathStyle.PACE && points.isNotEmpty()) {
                    PaceLegendBadge(palette = palette)
                }
                if (canShowOsm) {
                    Text(
                        text = "© OSM",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.badgeText.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.badgeBg)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (interactive && isTransformed) {
                    IconButton(
                        onClick = {
                            userZoom = 1f
                            userPan = Offset.Zero
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(palette.badgeBg),
                    ) {
                        Icon(
                            imageVector = StrvaaIcons.Recenter,
                            contentDescription = "Fit route",
                            tint = palette.badgeText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else if (framingPoints.isNotEmpty() && topEndOverlay != null && bottomEndOverlay == null) {
                    CompassBadge(palette = palette)
                }
                if (bottomEndOverlay != null) {
                    bottomEndOverlay()
                }
            }
        }
    }
}

@Composable
fun HeatmapCanvas(
    sessions: List<RunSession>,
    alignAtStart: Boolean,
    style: PathStyle,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
) {
    val isDark = isSystemInDarkTheme()
    val palette = remember(style, isDark) { paletteFor(style, isDark) }
    val valid = remember(sessions, alignAtStart) {
        if (alignAtStart) {
            sessions.filter { it.points.size >= 2 }
        } else {
            GeoMath.dominantGeographicCluster(sessions)
        }
    }
    val projectedRoutes = remember(valid, alignAtStart) {
        if (valid.isEmpty()) {
            emptyList()
        } else if (alignAtStart) {
            valid.map { GeoMath.projectToLocalMeters(it.points) to it.points }
        } else {
            val anchor = valid.first().points.first()
            valid.map { GeoMath.projectRelativeTo(it.points, anchor.latitude, anchor.longitude) to it.points }
        }
    }
    val allLocal = remember(projectedRoutes) { projectedRoutes.flatMap { it.first } }

    var userZoom by remember { mutableFloatStateOf(1f) }
    var userPan by remember { mutableStateOf(Offset.Zero) }
    val shape = RoundedCornerShape(22.dp)

    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom)))
            .border(1.dp, if (isDark) Color(0x22FFFFFF) else Color(0x160F172A), shape)
            .then(
                if (interactive && allLocal.isNotEmpty()) {
                    Modifier.pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            userZoom = (userZoom * zoom).coerceIn(0.6f, 10f)
                            userPan += pan
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val h = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val transform = remember(allLocal, w, h, userZoom, userPan) {
            computeCamera(allLocal, w, h, 0.14f, userZoom, userPan)
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawBackgroundGrid(palette, transform, isThumbnail = !interactive)
            if (projectedRoutes.isEmpty()) return@Canvas

            val glowAlpha = (0.36f / projectedRoutes.size.coerceAtLeast(1).toFloat().coerceAtMost(4f)).coerceAtLeast(0.12f)
            val coreAlpha = (0.85f / (1f + projectedRoutes.size * 0.08f)).coerceAtLeast(0.32f)

            for (entry in projectedRoutes) {
                val screen = entry.first.map { transform.toScreen(it) }
                val segs = splitSegments(screen, entry.second)
                for (seg in segs) {
                    if (seg.size < 2) continue
                    val p = buildSmoothPath(seg)
                    drawPath(
                        path = p,
                        color = palette.strokeEnd.copy(alpha = glowAlpha),
                        style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = p,
                        color = palette.strokeStart.copy(alpha = coreAlpha),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
    }
}

private data class TilePlan(
    val zoom: Int,
    val centerTileX: Double,
    val centerTileY: Double,
    val tilePx: Float,
    val tiles: List<Pair<Int, Int>>,
)

@Composable
private fun CompassBadge(
    palette: CanvasPalette,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(CircleShape)
            .background(palette.badgeBg)
            .size(34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "▲", fontSize = 7.sp, lineHeight = 7.sp, color = StrvaaColors.Blaze)
        Text(text = "N", fontSize = 11.sp, lineHeight = 11.sp, fontWeight = FontWeight.ExtraBold, color = palette.badgeText)
    }
}

@Composable
private fun PaceLegendBadge(palette: CanvasPalette) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.badgeBg)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(text = "Slow", style = MaterialTheme.typography.labelSmall, color = palette.badgeText.copy(alpha = 0.78f))
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(5.dp)
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(StrvaaColors.ZoneEasy, StrvaaColors.ZoneSteady, StrvaaColors.ZoneBrisk, StrvaaColors.ZoneFast)
                    )
                )
        )
        Text(text = "Fast", style = MaterialTheme.typography.labelSmall, color = palette.badgeText.copy(alpha = 0.78f))
    }
}

private data class CameraTransform(
    val centerWorldX: Double,
    val centerWorldY: Double,
    val centerScreenX: Float,
    val centerScreenY: Float,
    val pxPerMeter: Float,
) {
    fun toScreen(pt: LocalPoint): Offset {
        val sx = centerScreenX + ((pt.xMeters - centerWorldX) * pxPerMeter).toFloat()
        val sy = centerScreenY - ((pt.yMeters - centerWorldY) * pxPerMeter).toFloat()
        return Offset(sx, sy)
    }
}

private fun computeCamera(
    points: List<LocalPoint>,
    widthPx: Float,
    heightPx: Float,
    paddingFraction: Float,
    userZoom: Float,
    userPan: Offset,
): CameraTransform {
    if (points.isEmpty()) {
        return CameraTransform(
            centerWorldX = 0.0,
            centerWorldY = 0.0,
            centerScreenX = widthPx / 2f,
            centerScreenY = heightPx / 2f,
            pxPerMeter = (min(widthPx, heightPx) / 140f).coerceAtLeast(1f),
        )
    }
    var minX = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    for (pt in points) {
        minX = min(minX, pt.xMeters)
        maxX = max(maxX, pt.xMeters)
        minY = min(minY, pt.yMeters)
        maxY = max(maxY, pt.yMeters)
    }
    val spanX = max(maxX - minX, 32.0)
    val spanY = max(maxY - minY, 32.0)
    val usableW = widthPx * (1f - paddingFraction * 2f)
    val usableH = heightPx * (1f - paddingFraction * 2f)
    val fitScale = min(usableW / spanX.toFloat(), usableH / spanY.toFloat()).coerceIn(0.02f, 22f)

    return CameraTransform(
        centerWorldX = (minX + maxX) / 2.0,
        centerWorldY = (minY + maxY) / 2.0,
        centerScreenX = widthPx / 2f + userPan.x,
        centerScreenY = heightPx / 2f + userPan.y,
        pxPerMeter = fitScale * userZoom,
    )
}

private fun DrawScope.drawBackgroundGrid(
    palette: CanvasPalette,
    transform: CameraTransform,
    isThumbnail: Boolean,
) {
    if (palette.gridMajor == Color.Transparent) return
    val targetPx = if (isThumbnail) 18.dp.toPx() else 42.dp.toPx()
    val worldStep = GeoMath.niceScaleMeters((targetPx / transform.pxPerMeter).toDouble())
    val pxStep = (worldStep * transform.pxPerMeter).toFloat()
    if (pxStep < 10f) return

    val leftWorld = transform.centerWorldX - transform.centerScreenX / transform.pxPerMeter
    val rightWorld = transform.centerWorldX + (size.width - transform.centerScreenX) / transform.pxPerMeter
    val bottomWorld = transform.centerWorldY - (size.height - transform.centerScreenY) / transform.pxPerMeter
    val topWorld = transform.centerWorldY + transform.centerScreenY / transform.pxPerMeter

    val startX = floor(leftWorld / worldStep).toInt()
    val endX = ceil(rightWorld / worldStep).toInt()
    val startY = floor(bottomWorld / worldStep).toInt()
    val endY = ceil(topWorld / worldStep).toInt()

    if (endX - startX > 80 || endY - startY > 80) return

    if (palette.gridIsDots) {
        val radius = if (isThumbnail) 1.dp.toPx() else 1.35.dp.toPx()
        for (ix in startX..endX) {
            val sx = transform.centerScreenX + ((ix * worldStep - transform.centerWorldX) * transform.pxPerMeter).toFloat()
            for (iy in startY..endY) {
                val sy = transform.centerScreenY - ((iy * worldStep - transform.centerWorldY) * transform.pxPerMeter).toFloat()
                val isMajor = ix % 4 == 0 && iy % 4 == 0
                drawCircle(
                    color = if (isMajor) palette.gridMajor else palette.gridMinor,
                    radius = if (isMajor) radius * 1.45f else radius,
                    center = Offset(sx, sy),
                )
            }
        }
    } else {
        for (ix in startX..endX) {
            val sx = transform.centerScreenX + ((ix * worldStep - transform.centerWorldX) * transform.pxPerMeter).toFloat()
            val isMajor = ix % 4 == 0
            drawLine(
                color = if (isMajor) palette.gridMajor else palette.gridMinor,
                start = Offset(sx, 0f),
                end = Offset(sx, size.height),
                strokeWidth = if (isMajor) 1.dp.toPx() else 0.6.dp.toPx(),
            )
        }
        for (iy in startY..endY) {
            val sy = transform.centerScreenY - ((iy * worldStep - transform.centerWorldY) * transform.pxPerMeter).toFloat()
            val isMajor = iy % 4 == 0
            drawLine(
                color = if (isMajor) palette.gridMajor else palette.gridMinor,
                start = Offset(0f, sy),
                end = Offset(size.width, sy),
                strokeWidth = if (isMajor) 1.dp.toPx() else 0.6.dp.toPx(),
            )
        }
    }
}

private fun DrawScope.drawPosterFrame(palette: CanvasPalette, isThumbnail: Boolean) {
    val inset = if (isThumbnail) 5.dp.toPx() else 10.dp.toPx()
    drawRect(
        color = palette.frameColor,
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2f, size.height - inset * 2f),
        style = Stroke(width = if (isThumbnail) 0.8.dp.toPx() else 1.dp.toPx()),
    )
    if (!isThumbnail) {
        val tick = 10.dp.toPx()
        val inner = inset + 4.dp.toPx()
        val c = palette.frameColor
        val w = 1.6.dp.toPx()
        drawLine(c, Offset(inner, inner), Offset(inner + tick, inner), w)
        drawLine(c, Offset(inner, inner), Offset(inner, inner + tick), w)
        drawLine(c, Offset(size.width - inner, inner), Offset(size.width - inner - tick, inner), w)
        drawLine(c, Offset(size.width - inner, inner), Offset(size.width - inner, inner + tick), w)
        drawLine(c, Offset(inner, size.height - inner), Offset(inner + tick, size.height - inner), w)
        drawLine(c, Offset(inner, size.height - inner), Offset(inner, size.height - inner - tick), w)
        drawLine(c, Offset(size.width - inner, size.height - inner), Offset(size.width - inner - tick, size.height - inner), w)
        drawLine(c, Offset(size.width - inner, size.height - inner), Offset(size.width - inner, size.height - inner - tick), w)
    }
}

private fun DrawScope.drawIdleRadar(center: Offset, palette: CanvasPalette, phase: Float) {
    val maxR = min(size.width, size.height) * 0.24f
    for (ring in 0..2) {
        val p = (phase + ring / 3f) % 1f
        val r = 14.dp.toPx() + maxR * p
        drawCircle(
            color = palette.endColor.copy(alpha = (1f - p) * 0.35f),
            radius = r,
            center = center,
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
    drawCircle(color = palette.endColor.copy(alpha = 0.2f), radius = 16.dp.toPx(), center = center)
    drawCircle(color = palette.haloRingColor, radius = 9.dp.toPx(), center = center)
    drawCircle(color = palette.endColor, radius = 6.dp.toPx(), center = center)
}

private fun DrawScope.drawGhostRoute(
    screenPoints: List<Offset>,
    trackPoints: List<TrackPoint>,
    color: Color,
    strokeWidth: Float,
) {
    for (seg in splitSegments(screenPoints, trackPoints)) {
        if (seg.size < 2) continue
        drawPath(
            path = buildSmoothPath(seg),
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawDashedGhostRoute(
    screenPoints: List<Offset>,
    trackPoints: List<TrackPoint>,
    color: Color,
    strokeWidth: Float,
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 7.dp.toPx()), 0f)
    for (seg in splitSegments(screenPoints, trackPoints)) {
        if (seg.size < 2) continue
        drawPath(
            path = buildSmoothPath(seg),
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash),
        )
    }
}

private fun DrawScope.drawRoutePath(
    screenPoints: List<Offset>,
    trackPoints: List<TrackPoint>,
    style: PathStyle,
    mode: ActivityMode,
    palette: CanvasPalette,
    isThumbnail: Boolean,
    strokeScale: Float,
) {
    if (screenPoints.size < 2) return
    val strokeW = (if (isThumbnail) 3.6.dp else 6.dp).toPx() * strokeScale
    val glowW = strokeW * 2.4f

    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()), 0f)
    for (i in 1 until screenPoints.size) {
        if (trackPoints[i].segmentIndex != trackPoints[i - 1].segmentIndex) {
            drawLine(
                color = palette.ghostColor.copy(alpha = 0.55f),
                start = screenPoints[i - 1],
                end = screenPoints[i],
                strokeWidth = strokeW * 0.45f,
                pathEffect = dashEffect,
                cap = StrokeCap.Round,
            )
        }
    }

    val segments = splitSegments(screenPoints, trackPoints)
    for (seg in segments) {
        if (seg.size < 2) continue
        drawPath(
            path = buildSmoothPath(seg),
            color = palette.glowColor,
            style = Stroke(width = glowW, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    val total = (screenPoints.size - 1).coerceAtLeast(1)
    for (i in 1 until screenPoints.size) {
        if (trackPoints[i].segmentIndex != trackPoints[i - 1].segmentIndex) continue
        val c1 = if (style == PathStyle.PACE) {
            speedToColor(trackPoints[i - 1].speedMps, mode)
        } else {
            sampleGradient(palette, (i - 1).toFloat() / total)
        }
        val c2 = if (style == PathStyle.PACE) {
            speedToColor(trackPoints[i].speedMps, mode)
        } else {
            sampleGradient(palette, i.toFloat() / total)
        }
        drawLine(
            brush = Brush.linearGradient(listOf(c1, c2), start = screenPoints[i - 1], end = screenPoints[i]),
            start = screenPoints[i - 1],
            end = screenPoints[i],
            strokeWidth = strokeW,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawDirectionArrows(
    screenPoints: List<Offset>,
    trackPoints: List<TrackPoint>,
    color: Color,
    isThumbnail: Boolean,
) {
    val spacing = (if (isThumbnail) 28.dp else 56.dp).toPx()
    val margin = (if (isThumbnail) 14.dp else 28.dp).toPx()
    val arrowSize = (if (isThumbnail) 3.2.dp else 4.6.dp).toPx()
    val arrowStroke = (if (isThumbnail) 1.5.dp else 2.dp).toPx()

    var totalLen = 0f
    for (i in 1 until screenPoints.size) {
        if (trackPoints[i].segmentIndex == trackPoints[i - 1].segmentIndex) {
            totalLen += (screenPoints[i] - screenPoints[i - 1]).getDistance()
        }
    }
    if (totalLen < margin * 2.2f) return

    var walked = 0f
    var nextAt = spacing * 0.7f
    val arrowPath = Path()

    for (i in 1 until screenPoints.size) {
        if (trackPoints[i].segmentIndex != trackPoints[i - 1].segmentIndex) continue
        val a = screenPoints[i - 1]
        val b = screenPoints[i]
        val dx = b.x - a.x
        val dy = b.y - a.y
        val segLen = hypot(dx, dy)
        if (segLen < 0.5f) continue
        val ux = dx / segLen
        val uy = dy / segLen
        val px = -uy
        val py = ux

        while (nextAt <= walked + segLen) {
            if (nextAt >= margin && nextAt <= totalLen - margin) {
                val local = nextAt - walked
                val cx = a.x + ux * local
                val cy = a.y + uy * local
                val tipX = cx + ux * arrowSize * 0.65f
                val tipY = cy + uy * arrowSize * 0.65f
                val backX = cx - ux * arrowSize * 0.55f
                val backY = cy - uy * arrowSize * 0.55f
                val wing = arrowSize * 0.78f

                arrowPath.reset()
                arrowPath.moveTo(backX + px * wing, backY + py * wing)
                arrowPath.lineTo(tipX, tipY)
                arrowPath.lineTo(backX - px * wing, backY - py * wing)
                drawPath(
                    path = arrowPath,
                    color = color,
                    style = Stroke(width = arrowStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            nextAt += spacing
        }
        walked += segLen
    }
}

private fun DrawScope.drawMilestones(
    screenPoints: List<Offset>,
    trackPoints: List<TrackPoint>,
    unit: DistanceUnit,
    palette: CanvasPalette,
) {
    val total = trackPoints.last().distanceFromStartMeters
    val stepMeters = when (unit) {
        DistanceUnit.KM -> when {
            total < 350.0 -> return
            total < 1_400.0 -> 250.0
            total < 4_000.0 -> 500.0
            total < 12_000.0 -> 1_000.0
            total < 30_000.0 -> 2_000.0
            else -> 5_000.0
        }
        DistanceUnit.MI -> when {
            total < 600.0 -> return
            total < 3_500.0 -> GeoMath.METERS_PER_MILE * 0.5
            total < 14_000.0 -> GeoMath.METERS_PER_MILE
            else -> GeoMath.METERS_PER_MILE * 2.0
        }
    }

    var target = stepMeters
    val outerR = 4.2.dp.toPx()
    val innerR = 2.2.dp.toPx()
    var lastScreen: Offset? = screenPoints.first()

    for (i in 1 until trackPoints.size) {
        val prev = trackPoints[i - 1]
        val curr = trackPoints[i]
        if (curr.segmentIndex != prev.segmentIndex) continue
        while (target < total - stepMeters * 0.25 && curr.distanceFromStartMeters >= target) {
            val span = (curr.distanceFromStartMeters - prev.distanceFromStartMeters).coerceAtLeast(0.01)
            val t = ((target - prev.distanceFromStartMeters) / span).toFloat().coerceIn(0f, 1f)
            val pos = Offset(
                x = screenPoints[i - 1].x + (screenPoints[i].x - screenPoints[i - 1].x) * t,
                y = screenPoints[i - 1].y + (screenPoints[i].y - screenPoints[i - 1].y) * t,
            )
            val prevPos = lastScreen
            if (prevPos == null || (pos - prevPos).getDistance() > 26.dp.toPx()) {
                drawCircle(color = palette.milestoneRing, radius = outerR, center = pos)
                drawCircle(color = palette.milestoneFill, radius = innerR, center = pos)
                lastScreen = pos
            }
            target += stepMeters
        }
    }
}

private fun DrawScope.drawPins(
    pins: List<Pair<RoutePin, LocalPoint>>,
    transform: CameraTransform,
    ringColor: Color,
) {
    val outer = 7.dp.toPx()
    val inner = 4.6.dp.toPx()
    for (entry in pins) {
        val pos = transform.toScreen(entry.second)
        val c = pinColor(entry.first.type)
        drawCircle(color = c.copy(alpha = 0.28f), radius = outer * 1.5f, center = pos)
        drawCircle(color = ringColor, radius = outer, center = pos)
        drawCircle(color = c, radius = inner, center = pos)
    }
}

private fun DrawScope.drawStartMarker(
    position: Offset,
    palette: CanvasPalette,
    isThumbnail: Boolean,
) {
    val outer = (if (isThumbnail) 4.8.dp else 7.8.dp).toPx()
    val inner = (if (isThumbnail) 3.dp else 4.8.dp).toPx()
    drawCircle(color = palette.startColor.copy(alpha = 0.26f), radius = outer * 1.55f, center = position)
    drawCircle(color = palette.haloRingColor, radius = outer, center = position)
    drawCircle(color = palette.startColor, radius = inner, center = position)
}

private fun DrawScope.drawEndMarker(
    position: Offset,
    bearingDeg: Float,
    showHeadingCone: Boolean,
    pulsePhase: Float?,
    palette: CanvasPalette,
    isThumbnail: Boolean,
    isReplay: Boolean,
) {
    if (showHeadingCone && !isThumbnail) {
        val coneRadius = 30.dp.toPx()
        val sweep = 48f
        drawArc(
            brush = Brush.radialGradient(
                colors = listOf(palette.endColor.copy(alpha = 0.42f), Color.Transparent),
                center = position,
                radius = coneRadius,
            ),
            startAngle = bearingDeg - 90f - sweep / 2f,
            sweepAngle = sweep,
            useCenter = true,
            topLeft = Offset(position.x - coneRadius, position.y - coneRadius),
            size = Size(coneRadius * 2f, coneRadius * 2f),
        )
    }

    if (pulsePhase != null && !isThumbnail) {
        drawCircle(
            color = palette.endColor.copy(alpha = (1f - pulsePhase) * 0.45f),
            radius = 9.dp.toPx() + 20.dp.toPx() * pulsePhase,
            center = position,
        )
    }

    val outer = (if (isThumbnail) 4.8.dp else if (isReplay) 9.dp else 8.2.dp).toPx()
    val inner = (if (isThumbnail) 3.dp else if (isReplay) 5.5.dp else 5.2.dp).toPx()
    drawCircle(color = palette.endColor.copy(alpha = 0.28f), radius = outer * 1.6f, center = position)
    drawCircle(color = palette.haloRingColor, radius = outer, center = position)
    drawCircle(color = palette.endColor, radius = inner, center = position)
}

private fun splitSegments(
    screenPoints: List<Offset>,
    trackPoints: List<TrackPoint>,
): List<List<Offset>> {
    if (screenPoints.isEmpty()) return emptyList()
    val result = ArrayList<MutableList<Offset>>()
    var current = mutableListOf(screenPoints.first())
    for (i in 1 until screenPoints.size) {
        if (trackPoints[i].segmentIndex != trackPoints[i - 1].segmentIndex) {
            result.add(current)
            current = mutableListOf()
        }
        current.add(screenPoints[i])
    }
    if (current.isNotEmpty()) result.add(current)
    return result
}

private fun buildSmoothPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    if (points.size == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }
    for (i in 1 until points.size - 1) {
        val midX = (points[i].x + points[i + 1].x) * 0.5f
        val midY = (points[i].y + points[i + 1].y) * 0.5f
        path.quadraticTo(points[i].x, points[i].y, midX, midY)
    }
    path.lineTo(points.last().x, points.last().y)
    return path
}
