package com.example.strvaa.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.strvaa.domain.DemoRouteGenerator
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.ActivityMood
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.PaceZone
import com.example.strvaa.model.PathRenderOptions
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.PersonalRecords
import com.example.strvaa.model.PrivacyZone
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.WeatherTag
import com.example.strvaa.ui.components.ConfirmDeleteDialog
import com.example.strvaa.ui.components.CustomizeDesignDialog
import com.example.strvaa.ui.components.EditMetadataDialog
import com.example.strvaa.ui.components.ExportPosterDialog
import com.example.strvaa.ui.components.PathDesignCanvas
import com.example.strvaa.ui.components.PathPosterExporter
import com.example.strvaa.ui.components.RenameSessionDialog
import com.example.strvaa.ui.components.RouteReplayVideoExporter
import com.example.strvaa.ui.components.StrvaaIcons
import com.example.strvaa.ui.components.SyncedProfileChart
import com.example.strvaa.ui.components.TrimRouteDialog
import com.example.strvaa.ui.components.pinColor
import com.example.strvaa.ui.components.styleSwatchColor
import com.example.strvaa.ui.theme.StrvaaColors
import com.example.strvaa.ui.theme.StrvaaTheme
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunDetailScreen(
    session: RunSession,
    unit: DistanceUnit,
    personalRecords: PersonalRecords,
    onBack: () -> Unit,
    onUpdateStyle: (PathStyle) -> Unit,
    onUpdateRenderOptions: (PathRenderOptions) -> Unit,
    onRename: (String) -> Unit,
    onUpdateMetadata: (notes: String, mood: ActivityMood?, weather: WeatherTag?) -> Unit,
    onDeletePin: (String) -> Unit,
    onFollowRoute: () -> Unit,
    onDelete: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    privacyZone: PrivacyZone = PrivacyZone(),
    weightKg: Float = 70f,
    onTrimRoute: (Float, Float) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val scope = rememberCoroutineScope()
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val overlayBg = if (isDark) Color(0xC20E141D) else Color(0xD9FFFFFF)
    val overlayFg = if (isDark) Color(0xFFF1F5F9) else Color(0xFF0F172A)

    val insights = remember(session.points, session.mode) {
        GeoMath.analyzeRoute(session.points, session.mode)
    }
    val elevation = remember(session.points) {
        GeoMath.computeElevation(session.points)
    }
    val splits = remember(session.points, unit) {
        GeoMath.computeSplits(session.points, unit)
    }
    val speedSeries = remember(session.points, unit) {
        val factor = if (unit == DistanceUnit.KM) 3.6f else 2.2369363f
        session.points.map { (it.speedMps * factor).coerceAtLeast(0f) }
    }
    val prBadges = remember(session.id, personalRecords) {
        buildList {
            if (personalRecords.longestDistance?.sessionId == session.id) add("Longest")
            if (personalRecords.fastestAvgSpeed?.sessionId == session.id) add("Fastest pace")
            if (personalRecords.fastest1KmMs?.sessionId == session.id) add("Best 1 km")
            if (personalRecords.fastest5KmMs?.sessionId == session.id) add("Best 5 km")
            if (personalRecords.mostSteps?.sessionId == session.id) add("Most steps")
        }
    }

    var replayProgress by remember(session.id) { mutableFloatStateOf(1f) }
    var isReplaying by remember(session.id) { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showCustomize by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var showMetadata by remember { mutableStateOf(false) }
    var showTrim by remember { mutableStateOf(false) }
    var selectedPhotoUri by remember(session.id) { mutableStateOf<Uri?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var videoProgress by remember { mutableStateOf<Float?>(null) }
    var pendingSaveAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun exportTarget(applyPrivacy: Boolean): RunSession {
        if (!applyPrivacy || session.isIndoor) return session
        val effectiveZone = privacyZone.copy(enabled = true)
        return GeoMath.applyPrivacyZone(session, effectiveZone)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri != null) {
            selectedPhotoUri = uri
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingSaveAction
        pendingSaveAction = null
        if (granted && action != null) {
            action()
        } else if (!granted) {
            onShowMessage("Storage permission is needed to save media on Android 9 and below")
        }
    }

    fun runWithGalleryPermission(block: () -> Unit) {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingSaveAction = block
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            block()
        }
    }

    LaunchedEffect(isReplaying) {
        if (!isReplaying) return@LaunchedEffect
        if (replayProgress >= 0.995f) replayProgress = 0f
        var lastNanos = 0L
        val durationSeconds = 7.5f
        while (isReplaying && replayProgress < 1f) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = (frameNanos - lastNanos) / 1_000_000_000f
                    replayProgress = (replayProgress + dt / durationSeconds).coerceAtMost(1f)
                }
                lastNanos = frameNanos
            }
        }
        isReplaying = false
    }

    val activeSlice = remember(session.points, replayProgress) {
        if (replayProgress >= 0.999f) session.points else GeoMath.sliceByProgress(session.points, replayProgress)
    }
    val tipPoint = activeSlice.lastOrNull()
    val scrubElapsedMs = if (replayProgress >= 0.999f) {
        session.durationMs
    } else if (tipPoint != null) {
        (tipPoint.timestampMs - session.startedAtMs).coerceIn(0L, session.durationMs)
    } else {
        0L
    }
    val calories = if (session.calories > 0) {
        session.calories
    } else {
        GeoMath.estimateCalories(session.distanceMeters, session.mode)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = StrvaaIcons.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                title = {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showRename = true }
                            .padding(vertical = 2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Icon(
                                imageVector = StrvaaIcons.Edit,
                                contentDescription = "Rename",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = "${session.mode.label}${if (session.isIndoor) " · Indoor" else ""} · ${Formatters.formatDateTime(session.startedAtMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(
                        enabled = session.points.isNotEmpty(),
                        onClick = { showExport = true },
                    ) {
                        Icon(
                            imageVector = StrvaaIcons.Share,
                            contentDescription = "Export or share path",
                        )
                    }
                    IconButton(onClick = { showDelete = true }) {
                        Icon(
                            imageVector = StrvaaIcons.Delete,
                            contentDescription = "Delete activity",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 6.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Interactive Path Design Artwork
            PathDesignCanvas(
                points = session.points,
                style = session.style,
                mode = session.mode,
                unit = unit,
                options = session.renderOptions,
                pins = session.pins,
                isIndoor = session.isIndoor,
                replayProgress = replayProgress,
                interactive = true,
                emptyTitle = "No GPS path recorded",
                emptySubtitle = "This session didn't capture enough movement points",
                topEndOverlay = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!session.isIndoor) {
                            val mapOn = session.renderOptions.showStreetMap
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (mapOn) StrvaaColors.Blaze else overlayBg)
                                    .clickable {
                                        onUpdateRenderOptions(session.renderOptions.copy(showStreetMap = !mapOn))
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = StrvaaIcons.MapLayer,
                                    contentDescription = if (mapOn) "Hide street map" else "Show street map",
                                    tint = if (mapOn) Color.White else overlayFg,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(overlayBg)
                                .clickable { showCustomize = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = StrvaaIcons.Sliders,
                                contentDescription = "Customize design",
                                tint = overlayFg,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(350.dp),
            )

            // 8-Style Design Switcher
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(PathStyle.entries, key = { it.name }) { option ->
                    val selected = option == session.style
                    val shape = RoundedCornerShape(14.dp)
                    Row(
                        modifier = Modifier
                            .clip(shape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.surface
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.outlineVariant,
                                shape = shape,
                            )
                            .clickable { onUpdateStyle(option) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(styleSwatchColor(option))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) {
                                MaterialTheme.colorScheme.background
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                        )
                    }
                }
            }

            // Quick Action Row
            if (session.points.size >= 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onFollowRoute,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(StrvaaIcons.Route, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Follow", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    }
                    FilledTonalButton(
                        onClick = { showExport = true },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(StrvaaIcons.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Export", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        enabled = !isExporting && session.points.size >= 3,
                        onClick = { showTrim = true },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(0.9f),
                    ) {
                        Icon(StrvaaIcons.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Trim", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Path Replay Card
            if (session.points.size >= 2) {
                DetailCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        IconButton(
                            onClick = { isReplaying = !isReplaying },
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(StrvaaColors.Blaze),
                        ) {
                            Icon(
                                imageVector = if (isReplaying) StrvaaIcons.Pause else StrvaaIcons.Play,
                                contentDescription = if (isReplaying) "Pause replay" else "Replay path",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (isReplaying || replayProgress < 0.999f) {
                                        "REPLAY · ${Formatters.formatDuration(scrubElapsedMs)}"
                                    } else {
                                        "REPLAY YOUR PATH"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = tipPoint?.let {
                                        "${Formatters.formatDistance(it.distanceFromStartMeters, unit)} · ${Formatters.formatSpeed(it.speedMps, unit)} ${unit.speedLabel}"
                                    } ?: "",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = StrvaaColors.Blaze,
                                )
                            }
                            Slider(
                                value = replayProgress,
                                onValueChange = {
                                    isReplaying = false
                                    replayProgress = it
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = StrvaaColors.Blaze,
                                    activeTrackColor = StrvaaColors.Blaze,
                                ),
                                modifier = Modifier.height(28.dp),
                            )
                        }
                    }
                }
            }

            // Stats Grid Card (+ PR Badges)
            DetailCard {
                if (prBadges.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (badge in prBadges) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(StrvaaColors.ZoneSteady.copy(alpha = 0.18f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = StrvaaIcons.Trophy,
                                    contentDescription = null,
                                    tint = StrvaaColors.ZoneSteady,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "PR · $badge",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = StrvaaColors.ZoneSteady,
                                )
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    DetailStat("DISTANCE", Formatters.formatDistance(session.distanceMeters, unit), Modifier.weight(1f))
                    DetailStat("DURATION", Formatters.formatDuration(session.durationMs), Modifier.weight(1f))
                    DetailStat("AVG PACE", "${Formatters.formatPace(session.avgSpeedMps, unit)} ${unit.paceLabel}", Modifier.weight(1f))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.fillMaxWidth()) {
                    DetailStat("AVG SPEED", "${Formatters.formatSpeed(session.avgSpeedMps, unit)} ${unit.speedLabel}", Modifier.weight(1f))
                    DetailStat("TOP SPEED", "${Formatters.formatSpeed(session.maxSpeedMps, unit)} ${unit.speedLabel}", Modifier.weight(1f))
                    DetailStat("CALORIES", if (calories > 0) "${numberFmt.format(calories)} kcal" else "--", Modifier.weight(1f))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.fillMaxWidth()) {
                    DetailStat("STEPS", if (session.steps > 0) numberFmt.format(session.steps) else "--", Modifier.weight(1f))
                    DetailStat("CADENCE", if (session.cadenceSpm > 0) "${session.cadenceSpm} spm" else "--", Modifier.weight(1f))
                    if (elevation.hasData) {
                        DetailStat("ELEV GAIN", "+${formatElevValue(elevation.gainMeters, unit)}", Modifier.weight(1f))
                    } else {
                        DetailStat("POINTS", session.points.size.toString(), Modifier.weight(1f))
                    }
                }
            }

            // Pace & Speed Profile Chart
            if (speedSeries.size >= 4) {
                DetailCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Speed Profile",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = tipPoint?.let {
                                "${Formatters.formatSpeed(it.speedMps, unit)} ${unit.speedLabel} · ${Formatters.formatPace(it.speedMps, unit)}${unit.paceLabel}"
                            } ?: "",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = StrvaaColors.Blaze,
                        )
                    }
                    SyncedProfileChart(
                        values = speedSeries,
                        progress = replayProgress,
                        lineColor = StrvaaColors.Blaze,
                        onScrub = { p ->
                            isReplaying = false
                            replayProgress = p
                        },
                    )
                    Text(
                        text = "Drag chart to scrub path replay",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Elevation Profile Chart
            if (elevation.hasData && elevation.smoothedProfile.size >= 4) {
                DetailCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Elevation Profile",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "+${formatElevValue(elevation.gainMeters, unit)} / -${formatElevValue(elevation.lossMeters, unit)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = StrvaaColors.StartMint,
                        )
                    }
                    SyncedProfileChart(
                        values = elevation.smoothedProfile,
                        progress = replayProgress,
                        lineColor = StrvaaColors.StartMint,
                        onScrub = { p ->
                            isReplaying = false
                            replayProgress = p
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Min ${formatElevValue(elevation.minMeters, unit)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Max ${formatElevValue(elevation.maxMeters, unit)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Splits Card
            if (splits.isNotEmpty()) {
                val maxSpeed = splits.maxOf { it.avgSpeedMps }.coerceAtLeast(0.5f)
                DetailCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Splits (per ${unit.shortLabel})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (splits.any { it.isFastest }) {
                            Text(
                                text = "★ Fastest",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = StrvaaColors.StartMint,
                            )
                        }
                    }

                    for (split in splits) {
                        val barFrac = (split.avgSpeedMps / maxSpeed).coerceIn(0.18f, 1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (split.isPartial) {
                                    Formatters.formatDistanceValue(split.distanceMeters, unit)
                                } else {
                                    "${split.index}"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (split.isFastest) StrvaaColors.StartMint else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(34.dp),
                                maxLines = 1,
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(barFrac)
                                        .clip(CircleShape)
                                        .background(if (split.isFastest) StrvaaColors.StartMint else StrvaaColors.Blaze),
                                )
                            }
                            Text(
                                text = "${if (split.isFastest) "★ " else ""}${Formatters.formatPace(split.avgSpeedMps, unit)}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.width(54.dp),
                                maxLines = 1,
                            )
                            if (elevation.hasData) {
                                val delta = split.elevationDeltaMeters
                                val sign = if (delta >= 0.0) "+" else "-"
                                Text(
                                    text = "$sign${formatElevValue(abs(delta), unit)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (delta >= 1.0) StrvaaColors.BlazeSoft else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(42.dp),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Pace / Effort Breakdown ("How you moved")
            DetailCard {
                Text(
                    text = "How You Moved",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                val hasZones = PaceZone.entries.any { insights.zoneBreakdown.fractionFor(it) > 0.001f }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (hasZones) {
                        for (zone in PaceZone.entries) {
                            val frac = insights.zoneBreakdown.fractionFor(zone)
                            if (frac > 0.01f) {
                                Box(
                                    modifier = Modifier
                                        .weight(frac)
                                        .fillMaxHeight()
                                        .background(StrvaaColors.forZone(zone))
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    for (zone in PaceZone.entries) {
                        val pct = (insights.zoneBreakdown.fractionFor(zone) * 100f).roundToInt()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(StrvaaColors.forZone(zone))
                            )
                            Column {
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = zone.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Route Insights ("Which way you went")
            DetailCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = StrvaaIcons.Compass,
                            contentDescription = null,
                            tint = StrvaaColors.Blaze,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column {
                        Text(
                            text = insights.shape.label,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = insights.shape.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                InsightRow(
                    label = "Furthest from start",
                    value = if (insights.maxDisplacementMeters >= 5.0) {
                        "${Formatters.formatShortMeters(insights.maxDisplacementMeters, unit)} ${GeoMath.compassCardinal(insights.maxDisplacementBearingDeg)}"
                    } else {
                        "--"
                    },
                )
                InsightRow(
                    label = "Main travel direction",
                    value = if (session.distanceMeters >= 15.0) {
                        "${GeoMath.compassFullName(insights.dominantHeadingDeg)} (${Formatters.formatBearing(insights.dominantHeadingDeg)})"
                    } else {
                        "--"
                    },
                )
                InsightRow(
                    label = "End to start gap",
                    value = if (session.points.size >= 2) {
                        Formatters.formatShortMeters(insights.endToStartMeters, unit)
                    } else {
                        "--"
                    },
                )
                InsightRow(
                    label = "Turns detected",
                    value = "${insights.turnCount}",
                )
            }

            // Pinned Spots Card
            if (session.pins.isNotEmpty()) {
                DetailCard {
                    Text(
                        text = "Pinned Spots (${session.pins.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    for (idx in session.pins.indices) {
                        val pin = session.pins[idx]
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(pinColor(pin.type))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pin.label,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (pin.distanceFromStartMeters > 1.0) {
                                        "${pin.type.label} · at ${Formatters.formatDistance(pin.distanceFromStartMeters, unit)}"
                                    } else {
                                        pin.type.label
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { onDeletePin(pin.id) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = StrvaaIcons.Close,
                                    contentDescription = "Remove pin",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Notes & Journal Card
            DetailCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Notes & Journal",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(onClick = { showMetadata = true }) {
                        Text("Edit")
                    }
                }
                if (session.mood != null || session.weather != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        session.mood?.let { mood ->
                            JournalPill("${mood.badge} ${mood.label}", StrvaaColors.Blaze)
                        }
                        session.weather?.let { weather ->
                            JournalPill(weather.label, Color(0xFF38BDF8))
                        }
                    }
                }
                Text(
                    text = session.notes.ifBlank { "Tap Edit to record how it felt, weather, or route notes." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (session.notes.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
    }

    if (showRename) {
        RenameSessionDialog(
            currentTitle = session.title,
            onConfirm = {
                showRename = false
                onRename(it)
            },
            onDismiss = { showRename = false },
        )
    }

    if (showDelete) {
        ConfirmDeleteDialog(
            title = session.title,
            onConfirm = {
                showDelete = false
                onDelete()
            },
            onDismiss = { showDelete = false },
        )
    }

    if (showCustomize) {
        CustomizeDesignDialog(
            selectedStyle = session.style,
            options = session.renderOptions,
            isIndoor = session.isIndoor,
            onSelectStyle = onUpdateStyle,
            onUpdateOptions = onUpdateRenderOptions,
            onDismiss = { showCustomize = false },
        )
    }

    if (showExport) {
        ExportPosterDialog(
            session = session,
            unit = unit,
            privacyZone = privacyZone,
            selectedPhotoUri = selectedPhotoUri,
            isBusy = isExporting,
            videoProgress = videoProgress,
            onPickPhoto = { photoPickerLauncher.launch("image/*") },
            onClearPhoto = { selectedPhotoUri = null },
            onShare = { format, showSteps, showStatsOnSticker, applyPrivacy ->
                scope.launch {
                    isExporting = true
                    val target = exportTarget(applyPrivacy)
                    val ok = PathPosterExporter.exportAndShare(
                        context = context,
                        session = target,
                        unit = unit,
                        isDark = isDark,
                        format = format,
                        showSteps = showSteps,
                        showStatsOnSticker = showStatsOnSticker,
                        photoUri = selectedPhotoUri,
                    )
                    isExporting = false
                    if (!ok) onShowMessage("Could not share image")
                }
            },
            onSaveToGallery = { format, showSteps, showStatsOnSticker, applyPrivacy ->
                runWithGalleryPermission {
                    scope.launch {
                        isExporting = true
                        val target = exportTarget(applyPrivacy)
                        val ok = PathPosterExporter.saveToGallery(
                            context = context,
                            session = target,
                            unit = unit,
                            isDark = isDark,
                            format = format,
                            showSteps = showSteps,
                            showStatsOnSticker = showStatsOnSticker,
                            photoUri = selectedPhotoUri,
                        )
                        isExporting = false
                        onShowMessage(if (ok) "Saved to Gallery" else "Could not save image")
                    }
                }
            },
            onShareVideo = { showSteps, applyPrivacy ->
                scope.launch {
                    isExporting = true
                    videoProgress = 0.02f
                    val target = exportTarget(applyPrivacy)
                    val ok = RouteReplayVideoExporter.exportAndShare(
                        context = context,
                        session = target,
                        unit = unit,
                        isDark = isDark,
                        showSteps = showSteps,
                        onProgress = { p -> videoProgress = p },
                    )
                    videoProgress = null
                    isExporting = false
                    if (!ok) onShowMessage("Could not export MP4 replay")
                }
            },
            onSaveVideo = { showSteps, applyPrivacy ->
                runWithGalleryPermission {
                    scope.launch {
                        isExporting = true
                        videoProgress = 0.02f
                        val target = exportTarget(applyPrivacy)
                        val ok = RouteReplayVideoExporter.saveToGallery(
                            context = context,
                            session = target,
                            unit = unit,
                            isDark = isDark,
                            showSteps = showSteps,
                            onProgress = { p -> videoProgress = p },
                        )
                        videoProgress = null
                        isExporting = false
                        onShowMessage(if (ok) "Saved MP4 to Movies/Strvaa" else "Could not save MP4 replay")
                    }
                }
            },
            onShareGpx = { applyPrivacy ->
                scope.launch {
                    isExporting = true
                    val target = exportTarget(applyPrivacy)
                    val ok = PathPosterExporter.shareGpx(context, target)
                    isExporting = false
                    if (!ok) onShowMessage("Could not export GPX")
                }
            },
            onDismiss = {
                if (!isExporting) showExport = false
            },
        )
    }

    if (showTrim) {
        TrimRouteDialog(
            session = session,
            unit = unit,
            weightKg = weightKg,
            onConfirmTrim = { startFrac, endFrac ->
                showTrim = false
                onTrimRoute(startFrac, endFrac)
            },
            onDismiss = { showTrim = false },
        )
    }

    if (showMetadata) {
        EditMetadataDialog(
            notes = session.notes,
            mood = session.mood,
            weather = session.weather,
            onConfirm = { notes, mood, weather ->
                showMetadata = false
                onUpdateMetadata(notes, mood, weather)
            },
            onDismiss = { showMetadata = false },
        )
    }
}

@Composable
private fun DetailCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun DetailStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun InsightRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun JournalPill(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

private fun formatElevValue(meters: Double, unit: DistanceUnit): String {
    return when (unit) {
        DistanceUnit.KM -> "${meters.roundToInt()} m"
        DistanceUnit.MI -> "${(meters * 3.28084).roundToInt()} ft"
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 880)
@Composable
private fun RunDetailPreview() {
    val sample = remember {
        DemoRouteGenerator.buildSampleSession(ActivityMode.RUN).copy(
            title = "Morning Park Loop",
            style = PathStyle.PACE,
        )
    }
    val records = remember(sample) { GeoMath.computePersonalRecords(listOf(sample)) }
    StrvaaTheme(darkTheme = true) {
        RunDetailScreen(
            session = sample,
            unit = DistanceUnit.KM,
            personalRecords = records,
            onBack = {},
            onUpdateStyle = {},
            onUpdateRenderOptions = {},
            onRename = {},
            onUpdateMetadata = { _, _, _ -> },
            onDeletePin = {},
            onFollowRoute = {},
            onDelete = {},
            onShowMessage = {},
        )
    }
}
