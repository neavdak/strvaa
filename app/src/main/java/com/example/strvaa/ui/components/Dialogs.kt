package com.example.strvaa.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.ActivityMood
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.GpsPowerMode
import com.example.strvaa.model.PathRenderOptions
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.PinType
import com.example.strvaa.model.PosterFormat
import com.example.strvaa.model.PrivacyZone
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.StrokeWeightOption
import com.example.strvaa.model.TrackingSettings
import com.example.strvaa.model.VoiceCueInterval
import com.example.strvaa.model.WeatherTag
import com.example.strvaa.model.WeeklyGoal
import com.example.strvaa.tracking.AutoDetectState
import com.example.strvaa.ui.theme.StrvaaColors
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SaveSessionDialog(
    draft: RunSession,
    unit: DistanceUnit,
    onSave: (title: String, notes: String, mood: ActivityMood?, weather: WeatherTag?) -> Unit,
    onDiscard: () -> Unit,
    onResume: () -> Unit,
) {
    var title by remember(draft.id) { mutableStateOf(draft.title) }
    var notes by remember(draft.id) { mutableStateOf(draft.notes) }
    var mood by remember(draft.id) { mutableStateOf(draft.mood) }
    var weather by remember(draft.id) { mutableStateOf(draft.weather) }
    val insights = remember(draft.points, draft.mode) {
        GeoMath.analyzeRoute(draft.points, draft.mode)
    }

    AlertDialog(
        onDismissRequest = onResume,
        title = {
            Text(
                text = "Save ${draft.mode.label}",
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PathDesignCanvas(
                    points = draft.points,
                    style = draft.style,
                    mode = draft.mode,
                    unit = unit,
                    options = draft.renderOptions.copy(showStreetMap = false),
                    pins = draft.pins,
                    isIndoor = draft.isIndoor,
                    isThumbnail = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(136.dp),
                )

                val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        CompactStat("Distance", Formatters.formatDistance(draft.distanceMeters, unit))
                        CompactStat("Time", Formatters.formatDuration(draft.durationMs))
                        if (draft.steps <= 0) {
                            CompactStat("Shape", insights.shape.label)
                        }
                    }
                    if (draft.steps > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            CompactStat("Steps", numberFmt.format(draft.steps))
                            CompactStat("Shape", insights.shape.label)
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Activity title") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                SectionLabel("How did it feel?")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (option in ActivityMood.entries) {
                        SelectableChip(
                            label = "${option.badge} ${option.label}",
                            selected = mood == option,
                            onClick = { mood = if (mood == option) null else option },
                        )
                    }
                }

                SectionLabel("Weather")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (option in WeatherTag.entries) {
                        SelectableChip(
                            label = option.label,
                            selected = weather == option,
                            onClick = { weather = if (weather == option) null else option },
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (draft.points.size < 2) {
                    Text(
                        text = "Only ${draft.points.size} position point recorded so far. You can still save it or resume moving to trace a longer path.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.ifBlank { draft.title }, notes, mood, weather) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onDiscard,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text("Discard")
                }
                TextButton(onClick = onResume) {
                    Text("Keep going")
                }
            }
        },
    )
}

@Composable
fun ExportPosterDialog(
    session: RunSession,
    unit: DistanceUnit,
    privacyZone: PrivacyZone,
    selectedPhotoUri: Uri?,
    isBusy: Boolean,
    videoProgress: Float?,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onShare: (PosterFormat, Boolean, Boolean, Boolean) -> Unit,
    onSaveToGallery: (PosterFormat, Boolean, Boolean, Boolean) -> Unit,
    onShareVideo: (Boolean, Boolean) -> Unit,
    onSaveVideo: (Boolean, Boolean) -> Unit,
    onShareGpx: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedFormat by remember { mutableStateOf(PosterFormat.PORTRAIT) }
    var includeSteps by remember(session.id) {
        mutableStateOf(
            session.renderOptions.showStepsOnPoster ||
                (session.mode == ActivityMode.WALK && session.steps > 0)
        )
    }
    var showStatsOnSticker by remember(session.id) { mutableStateOf(true) }
    var applyPrivacy by remember(session.id, privacyZone.enabled) { mutableStateOf(privacyZone.enabled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export & Share") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "${session.title} · ${Formatters.formatDistance(session.distanceMeters, unit)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                SectionLabel("Image poster / sticker")
                val rows = PosterFormat.entries.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (pair in rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (format in pair) {
                                val selected = format == selectedFormat && selectedPhotoUri == null
                                val shape = RoundedCornerShape(14.dp)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(shape)
                                        .background(
                                            if (selected) StrvaaColors.Blaze.copy(alpha = 0.14f)
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) StrvaaColors.Blaze
                                            else MaterialTheme.colorScheme.outlineVariant,
                                            shape = shape,
                                        )
                                        .clickable {
                                            if (selectedPhotoUri != null) onClearPhoto()
                                            selectedFormat = format
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = if (format.transparent) "Sticker PNG" else format.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) StrvaaColors.Blaze else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (format.transparent) "Transparent overlay" else "${format.ratioLabel} · ${format.width}×${format.height}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // Photo overlay picker row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onPickPhoto,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(StrvaaIcons.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (selectedPhotoUri != null) "Photo selected · Change" else "Stamp on gallery photo",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (selectedPhotoUri != null) {
                        TextButton(onClick = onClearPhoto, enabled = !isBusy) {
                            Text("Clear")
                        }
                    }
                }

                if (selectedFormat.transparent || selectedPhotoUri != null) {
                    ToggleRow(
                        title = "Include stats overlay",
                        subtitle = if (selectedPhotoUri != null) "Shows title & stats at bottom of photo" else "Uncheck for pure route path sticker",
                        checked = showStatsOnSticker,
                        onCheckedChange = { showStatsOnSticker = it },
                    )
                }

                ToggleRow(
                    title = "Show steps on export",
                    subtitle = "Replaces avg pace in the 3rd column",
                    checked = includeSteps,
                    onCheckedChange = { includeSteps = it },
                )

                if (!session.isIndoor) {
                    ToggleRow(
                        title = "Hide start & end (${privacyZone.radiusMeters} m)",
                        subtitle = if (privacyZone.hasHomeAnchor) {
                            "Masks points near your Home privacy zone"
                        } else {
                            "Trims first & last ${privacyZone.radiusMeters} m from exports"
                        },
                        checked = applyPrivacy,
                        onCheckedChange = { applyPrivacy = it },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = { onSaveToGallery(selectedFormat, includeSteps, showStatsOnSticker, applyPrivacy) },
                        enabled = !isBusy && session.points.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(StrvaaIcons.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save", maxLines = 1)
                    }
                    Button(
                        onClick = { onShare(selectedFormat, includeSteps, showStatsOnSticker, applyPrivacy) },
                        enabled = !isBusy && session.points.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(StrvaaIcons.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share", maxLines = 1)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SectionLabel("Animated replay video (9:16 MP4)")
                if (videoProgress != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { videoProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = StrvaaColors.Blaze,
                        )
                        Text(
                            text = "Encoding offline MP4… ${(videoProgress * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = { onSaveVideo(includeSteps, applyPrivacy) },
                        enabled = !isBusy && session.points.size >= 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(StrvaaIcons.Play, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save MP4", maxLines = 1)
                    }
                    Button(
                        onClick = { onShareVideo(includeSteps, applyPrivacy) },
                        enabled = !isBusy && session.points.size >= 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(StrvaaIcons.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share MP4", maxLines = 1)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                OutlinedButton(
                    onClick = { onShareGpx(applyPrivacy) },
                    enabled = !isBusy && session.points.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(StrvaaIcons.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (applyPrivacy && !session.isIndoor) "Export privacy-masked GPX" else "Export GPX 1.1 route file")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
fun DropPinDialog(
    onDrop: (label: String, type: PinType) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedType by remember { mutableStateOf(PinType.CHECKPOINT) }
    var label by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Drop a pin") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel("Pin type")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (type in PinType.entries) {
                        SelectableChip(
                            label = "${type.shortTag} ${type.label}",
                            selected = selectedType == type,
                            accent = pinColor(type),
                            onClick = { selectedType = type },
                        )
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Custom label (optional)") },
                    placeholder = { Text(selectedType.label) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onDrop(label.trim().ifEmpty { selectedType.label }, selectedType) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Drop pin")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun CustomizeDesignDialog(
    selectedStyle: PathStyle,
    options: PathRenderOptions,
    isIndoor: Boolean = false,
    onSelectStyle: (PathStyle) -> Unit,
    onUpdateOptions: (PathRenderOptions) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Path Design") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SectionLabel("Theme")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (pair in PathStyle.entries.chunked(2)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (style in pair) {
                                val selected = style == selectedStyle
                                val shape = RoundedCornerShape(12.dp)
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(shape)
                                        .background(
                                            if (selected) StrvaaColors.Blaze.copy(alpha = 0.14f)
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) StrvaaColors.Blaze else MaterialTheme.colorScheme.outlineVariant,
                                            shape = shape,
                                        )
                                        .clickable { onSelectStyle(style) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(styleSwatchColor(style))
                                    )
                                    Column {
                                        Text(
                                            text = style.label,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (selected) StrvaaColors.Blaze else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = style.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SectionLabel("Stroke weight")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (weight in StrokeWeightOption.entries) {
                        val selected = options.strokeWeight == weight
                        val shape = RoundedCornerShape(12.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { onUpdateOptions(options.copy(strokeWeight = weight)) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = weight.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ToggleRow(
                    title = "Direction arrows",
                    checked = options.showArrows,
                    onCheckedChange = { onUpdateOptions(options.copy(showArrows = it)) },
                )
                ToggleRow(
                    title = "Background grid",
                    checked = options.showGrid,
                    onCheckedChange = { onUpdateOptions(options.copy(showGrid = it)) },
                )
                ToggleRow(
                    title = "Distance milestones",
                    checked = options.showMilestones,
                    onCheckedChange = { onUpdateOptions(options.copy(showMilestones = it)) },
                )
                ToggleRow(
                    title = "Route pins",
                    checked = options.showPins,
                    onCheckedChange = { onUpdateOptions(options.copy(showPins = it)) },
                )
                ToggleRow(
                    title = "Title on poster",
                    checked = options.showTitleOnPoster,
                    onCheckedChange = { onUpdateOptions(options.copy(showTitleOnPoster = it)) },
                )
                ToggleRow(
                    title = "Steps on poster",
                    subtitle = "Show steps instead of avg pace",
                    checked = options.showStepsOnPoster,
                    onCheckedChange = { onUpdateOptions(options.copy(showStepsOnPoster = it)) },
                )
                if (!isIndoor) {
                    ToggleRow(
                        title = "Street map (OSM · online)",
                        subtitle = "Fetches OpenStreetMap tiles when on",
                        checked = options.showStreetMap,
                        onCheckedChange = { onUpdateOptions(options.copy(showStreetMap = it)) },
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                Text("Done")
            }
        },
    )
}

@Composable
fun TrackingSettingsDialog(
    settings: TrackingSettings,
    autoDetectState: AutoDetectState,
    unit: DistanceUnit,
    sessions: List<RunSession>,
    activeGhostId: String?,
    onUpdateSettings: (TrackingSettings) -> Unit,
    onToggleAutoDetect: (Boolean) -> Unit,
    onFixAutoDetectPermissions: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onSelectGhost: (RunSession?) -> Unit,
    onDismiss: () -> Unit,
) {
    var draftWeight by remember(settings.weightKg) { mutableFloatStateOf(settings.weightKg) }
    var draftWalkStride by remember(settings.walkStrideMeters) { mutableFloatStateOf(settings.walkStrideMeters) }
    var draftRunStride by remember(settings.runStrideMeters) { mutableFloatStateOf(settings.runStrideMeters) }
    val perms = autoDetectState.permissions

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tracking Settings") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionLabel("Background auto-detect")
                ToggleRow(
                    title = "Auto-detect workouts",
                    subtitle = "Automatically track walks & runs in the background",
                    checked = settings.autoDetectEnabled,
                    onCheckedChange = onToggleAutoDetect,
                )

                if (!perms.hasPlayServices) {
                    Text(
                        text = "Google Play services is required for background auto-detect.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StrvaaColors.FinishCoral,
                    )
                } else if (settings.autoDetectEnabled) {
                    val statusColor = when {
                        perms.isReady && autoDetectState.isRegistered -> StrvaaColors.StartMint
                        autoDetectState.lastError != null -> StrvaaColors.FinishCoral
                        else -> StrvaaColors.ZoneSteady
                    }
                    val statusShape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(statusShape)
                            .background(statusColor.copy(alpha = 0.12f))
                            .border(1.dp, statusColor.copy(alpha = 0.35f), statusShape)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = when {
                                perms.isReady && autoDetectState.isRegistered ->
                                    "Active · GPS stays off until you walk or run"
                                perms.isReady && autoDetectState.lastError != null ->
                                    autoDetectState.lastError
                                perms.isReady ->
                                    "Activating background detection…"
                                !perms.hasForegroundRequirements ->
                                    "Setup needed: allow Physical Activity and Location."
                                else ->
                                    "Setup needed: set Location to \"Allow all the time\" so GPS can start while the screen is off."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (!perms.isReady || autoDetectState.lastError != null) {
                            FilledTonalButton(
                                onClick = onFixAutoDetectPermissions,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    when {
                                        !perms.hasForegroundRequirements -> "Grant activity & location"
                                        !perms.hasBackgroundLocation -> "Allow location all the time"
                                        else -> "Retry activation"
                                    }
                                )
                            }
                        } else {
                            if (!perms.isBatteryUnrestricted) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Tip: set battery to Unrestricted",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = onOpenBatterySettings) {
                                        Text("Open")
                                    }
                                }
                            }
                            if (!perms.hasNotifications) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Allow notifications to see auto-saved paths",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = onRequestNotifications) {
                                        Text("Allow")
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Minimum duration to save",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (min in listOf(2, 3, 5, 10)) {
                            SelectableChip(
                                label = "$min min",
                                selected = settings.autoDetectMinDurationMin == min,
                                onClick = {
                                    onUpdateSettings(settings.copy(autoDetectMinDurationMin = min))
                                },
                                accent = StrvaaColors.StartMint,
                            )
                        }
                    }

                    Text(
                        text = "Minimum distance to save",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val distanceOptions = remember(unit) {
                        if (unit == DistanceUnit.KM) {
                            listOf(100 to "100 m", 150 to "150 m", 300 to "300 m", 500 to "500 m")
                        } else {
                            listOf(150 to "0.1 mi", 300 to "0.2 mi", 500 to "0.3 mi", 800 to "0.5 mi")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (option in distanceOptions) {
                            SelectableChip(
                                label = option.second,
                                selected = settings.autoDetectMinDistanceMeters == option.first,
                                onClick = {
                                    onUpdateSettings(settings.copy(autoDetectMinDistanceMeters = option.first))
                                },
                                accent = StrvaaColors.StartMint,
                            )
                        }
                    }

                    Text(
                        text = "Stop after staying still",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (min in listOf(2, 3, 4, 5)) {
                            SelectableChip(
                                label = "$min min",
                                selected = settings.autoDetectStopAfterMin == min,
                                onClick = {
                                    onUpdateSettings(settings.copy(autoDetectStopAfterMin = min))
                                },
                                accent = StrvaaColors.StartMint,
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ToggleRow(
                    title = "Auto-pause",
                    subtitle = "Pauses when you stop, resumes automatically",
                    checked = settings.autoPauseEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoPauseEnabled = it)) },
                )
                ToggleRow(
                    title = "3-2-1 countdown",
                    subtitle = "Brief countdown before recording starts",
                    checked = settings.countdownEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(countdownEnabled = it)) },
                )
                ToggleRow(
                    title = "Keep screen on",
                    subtitle = "Prevents display sleep while tracking",
                    checked = settings.keepScreenOn,
                    onCheckedChange = { onUpdateSettings(settings.copy(keepScreenOn = it)) },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SectionLabel("GPS battery mode")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (mode in GpsPowerMode.entries) {
                        SelectableChip(
                            label = mode.label,
                            selected = settings.gpsPowerMode == mode,
                            onClick = { onUpdateSettings(settings.copy(gpsPowerMode = mode)) },
                            accent = StrvaaColors.StartMint,
                        )
                    }
                }
                Text(
                    text = settings.gpsPowerMode.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SectionLabel("Privacy zone (exports)")
                val pz = settings.privacyZone
                ToggleRow(
                    title = "Hide start & end on exports",
                    subtitle = if (pz.hasHomeAnchor) {
                        "Masks within ${pz.radiusMeters} m of your saved Home point"
                    } else {
                        "Masks first & last ${pz.radiusMeters} m of exported posters & GPX"
                    },
                    checked = pz.enabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings(settings.copy(privacyZone = pz.copy(enabled = enabled)))
                    },
                )
                if (pz.enabled) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (radius in listOf(100, 200, 350, 500)) {
                            SelectableChip(
                                label = "$radius m",
                                selected = pz.radiusMeters == radius,
                                onClick = {
                                    onUpdateSettings(settings.copy(privacyZone = pz.copy(radiusMeters = radius)))
                                },
                            )
                        }
                    }
                    val latestOutdoorStart = remember(sessions) {
                        sessions.firstOrNull { !it.isIndoor && !it.isDemo && it.points.isNotEmpty() }?.points?.firstOrNull()
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (latestOutdoorStart != null) {
                            FilledTonalButton(
                                onClick = {
                                    onUpdateSettings(
                                        settings.copy(
                                            privacyZone = pz.copy(
                                                latitude = latestOutdoorStart.latitude,
                                                longitude = latestOutdoorStart.longitude,
                                            )
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = if (pz.hasHomeAnchor) "Update Home pin" else "Use latest route start as Home",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (pz.hasHomeAnchor) {
                            TextButton(
                                onClick = {
                                    onUpdateSettings(
                                        settings.copy(privacyZone = pz.copy(latitude = 0.0, longitude = 0.0))
                                    )
                                },
                            ) {
                                Text("Clear pin")
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SectionLabel("Offline voice cues")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (interval in VoiceCueInterval.entries) {
                        val label = when (interval) {
                            VoiceCueInterval.OFF -> "Off"
                            VoiceCueInterval.EVERY_UNIT -> "Every ${unit.shortLabel}"
                            VoiceCueInterval.EVERY_5_MIN -> "Every 5 min"
                        }
                        SelectableChip(
                            label = label,
                            selected = settings.voiceCueInterval == interval,
                            onClick = { onUpdateSettings(settings.copy(voiceCueInterval = interval)) },
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SliderSettingRow(
                    label = "Body weight (calories)",
                    valueText = "${draftWeight.roundToInt()} kg",
                    value = draftWeight,
                    range = 35f..160f,
                    onValueChange = { draftWeight = it },
                    onValueChangeFinished = {
                        onUpdateSettings(settings.copy(weightKg = draftWeight.roundToInt().toFloat()))
                    },
                )
                SliderSettingRow(
                    label = "Walk stride length",
                    valueText = String.format(Locale.US, "%.2f m", draftWalkStride),
                    value = draftWalkStride,
                    range = 0.45f..1.15f,
                    onValueChange = { draftWalkStride = it },
                    onValueChangeFinished = {
                        val rounded = (draftWalkStride * 100f).roundToInt() / 100f
                        onUpdateSettings(settings.copy(walkStrideMeters = rounded))
                    },
                )
                SliderSettingRow(
                    label = "Run stride length",
                    valueText = String.format(Locale.US, "%.2f m", draftRunStride),
                    value = draftRunStride,
                    range = 0.65f..1.75f,
                    onValueChange = { draftRunStride = it },
                    onValueChangeFinished = {
                        val rounded = (draftRunStride * 100f).roundToInt() / 100f
                        onUpdateSettings(settings.copy(runStrideMeters = rounded))
                    },
                )

                val ghostCandidates = remember(sessions) {
                    sessions.filter { it.points.size >= 2 }.take(6)
                }
                if (ghostCandidates.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionLabel("Ghost route overlay")
                        if (activeGhostId != null) {
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = StrvaaColors.Blaze,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onSelectGhost(null) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (candidate in ghostCandidates) {
                            SelectableChip(
                                label = candidate.title.take(18),
                                selected = candidate.id == activeGhostId,
                                onClick = {
                                    onSelectGhost(if (candidate.id == activeGhostId) null else candidate)
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                Text("Done")
            }
        },
    )
}

@Composable
fun EditMetadataDialog(
    notes: String,
    mood: ActivityMood?,
    weather: WeatherTag?,
    onConfirm: (notes: String, mood: ActivityMood?, weather: WeatherTag?) -> Unit,
    onDismiss: () -> Unit,
) {
    var draftNotes by remember(notes) { mutableStateOf(notes) }
    var draftMood by remember(mood) { mutableStateOf(mood) }
    var draftWeather by remember(weather) { mutableStateOf(weather) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Activity Journal") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SectionLabel("Effort / mood")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (option in ActivityMood.entries) {
                        SelectableChip(
                            label = "${option.badge} ${option.label}",
                            selected = draftMood == option,
                            onClick = { draftMood = if (draftMood == option) null else option },
                        )
                    }
                }

                SectionLabel("Weather")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (option in WeatherTag.entries) {
                        SelectableChip(
                            label = option.label,
                            selected = draftWeather == option,
                            onClick = { draftWeather = if (draftWeather == option) null else option },
                        )
                    }
                }

                OutlinedTextField(
                    value = draftNotes,
                    onValueChange = { draftNotes = it },
                    label = { Text("Notes") },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(draftNotes, draftMood, draftWeather) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun EditGoalDialog(
    goal: WeeklyGoal,
    unit: DistanceUnit,
    onConfirm: (WeeklyGoal) -> Unit,
    onDismiss: () -> Unit,
) {
    val unitMeters = if (unit == DistanceUnit.KM) GeoMath.METERS_PER_KM else GeoMath.METERS_PER_MILE
    val initialDist = String.format(Locale.US, "%.1f", goal.distanceMeters / unitMeters)
        .removeSuffix(".0")
    var distanceText by remember(goal, unit) { mutableStateOf(initialDist) }
    var sessionsCount by remember(goal) { mutableIntStateOf(goal.sessionsCount) }

    val parsedUnits = distanceText.toDoubleOrNull()
    val valid = parsedUnits != null && parsedUnits > 0.5

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weekly Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = distanceText,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() || it == '.' }) {
                            distanceText = input.take(6)
                        }
                    },
                    label = { Text("Weekly distance (${unit.shortLabel})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Weekly activities",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "$sessionsCount",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = StrvaaColors.Blaze,
                        )
                    }
                    Slider(
                        value = sessionsCount.toFloat(),
                        onValueChange = { sessionsCount = it.roundToInt().coerceIn(1, 14) },
                        valueRange = 1f..14f,
                        steps = 12,
                        colors = SliderDefaults.colors(
                            thumbColor = StrvaaColors.Blaze,
                            activeTrackColor = StrvaaColors.Blaze,
                        ),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = {
                    val meters = ((parsedUnits ?: 15.0) * unitMeters).coerceIn(1_000.0, 200_000.0)
                    onConfirm(WeeklyGoal(distanceMeters = meters, sessionsCount = sessionsCount))
                },
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Save goal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun EditDailyStepGoalDialog(
    currentGoal: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val presets = remember { listOf(5_000, 8_000, 10_000, 12_000, 15_000) }
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    var goalText by remember(currentGoal) { mutableStateOf(currentGoal.toString()) }
    val parsed = goalText.toIntOrNull()
    val valid = parsed != null && parsed in 1_000..50_000

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily Step Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = goalText,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() }) {
                            goalText = input.take(5)
                        }
                    },
                    label = { Text("Steps per day") },
                    supportingText = { Text("1,000 – 50,000 steps") },
                    isError = goalText.isNotEmpty() && !valid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                SectionLabel("Quick presets")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (preset in presets) {
                        SelectableChip(
                            label = numberFmt.format(preset),
                            selected = parsed == preset,
                            onClick = { goalText = preset.toString() },
                            accent = StrvaaColors.StartMint,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = { onConfirm((parsed ?: currentGoal).coerceIn(1_000, 50_000)) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Save goal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Color = StrvaaColors.Blaze,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                if (selected) accent.copy(alpha = 0.18f)
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .border(
                width = 1.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun SliderSettingRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = StrvaaColors.Blaze,
                activeTrackColor = StrvaaColors.Blaze,
            ),
            modifier = Modifier.height(30.dp),
        )
    }
}

@Composable
internal fun CompactStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun RenameSessionDialog(
    currentTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(currentTitle) { mutableStateOf(currentTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename activity") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title.trim()) },
                enabled = title.trim().isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete activity?") },
        text = {
            Text("\"$title\" and its saved path design will be permanently removed from this device.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
