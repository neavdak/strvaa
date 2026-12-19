package com.example.strvaa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.strvaa.domain.DemoRouteGenerator
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.RunSession
import com.example.strvaa.ui.HistoryFilter
import com.example.strvaa.ui.components.PathDesignCanvas
import com.example.strvaa.ui.components.StrvaaIcons
import com.example.strvaa.ui.theme.StrvaaColors
import com.example.strvaa.ui.theme.StrvaaTheme
import java.text.NumberFormat
import java.util.Locale

@Composable
fun HistoryScreen(
    sessions: List<RunSession>,
    filter: HistoryFilter,
    searchQuery: String,
    unit: DistanceUnit,
    contentPadding: PaddingValues,
    onSelectFilter: (HistoryFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onImportGpx: () -> Unit,
    onOpenHeatmap: () -> Unit,
    onOpenSession: (String) -> Unit,
    onGoTrack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val query = searchQuery.trim()
    val filtered = remember(sessions, filter, query) {
        val byMode = when (filter) {
            HistoryFilter.ALL -> sessions
            HistoryFilter.RUNS -> sessions.filter { it.mode == ActivityMode.RUN }
            HistoryFilter.WALKS -> sessions.filter { it.mode == ActivityMode.WALK }
        }
        if (query.isEmpty()) {
            byMode
        } else {
            byMode.filter { s ->
                s.title.contains(query, ignoreCase = true) ||
                    s.notes.contains(query, ignoreCase = true) ||
                    (s.mood?.label?.contains(query, ignoreCase = true) == true) ||
                    (s.weather?.label?.contains(query, ignoreCase = true) == true)
            }
        }
    }
    val totalDistance = remember(filtered) { filtered.sumOf { it.distanceMeters } }
    val totalDuration = remember(filtered) { filtered.sumOf { it.durationMs } }
    val totalSteps = remember(filtered) { filtered.sumOf { it.steps.coerceAtLeast(0) } }
    val totalCalories = remember(filtered) {
        filtered.sumOf { s -> if (s.calories > 0) s.calories else GeoMath.estimateCalories(s.distanceMeters, s.mode) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 20.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Your Paths",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HeaderActionChip(
                            icon = StrvaaIcons.Upload,
                            label = "Import",
                            contentDescription = "Import GPX file",
                            onClick = onImportGpx,
                        )
                        HeaderActionChip(
                            icon = StrvaaIcons.Layers,
                            label = "Heatmap",
                            contentDescription = "Open personal heatmap",
                            enabled = sessions.any { it.points.size >= 2 },
                            onClick = onOpenHeatmap,
                        )
                    }
                }

                // Summary card (2x2)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(22.dp),
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            SummaryStat(
                                label = "TOTAL DISTANCE",
                                value = Formatters.formatDistance(totalDistance, unit),
                                accent = StrvaaColors.Blaze,
                                modifier = Modifier.weight(1f),
                            )
                            SummaryStat(
                                label = "TIME",
                                value = Formatters.formatDuration(totalDuration),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SummaryStat(
                                label = "ACTIVITIES",
                                value = filtered.size.toString(),
                                compact = true,
                                modifier = Modifier.weight(0.8f),
                            )
                            SummaryStat(
                                label = "STEPS",
                                value = numberFmt.format(totalSteps),
                                accent = if (totalSteps > 0) StrvaaColors.StartMint else null,
                                compact = true,
                                modifier = Modifier.weight(1.1f),
                            )
                            SummaryStat(
                                label = "CALORIES",
                                value = "${numberFmt.format(totalCalories)} kcal",
                                compact = true,
                                modifier = Modifier.weight(1.1f),
                            )
                        }
                    }
                }

                // Search bar
                if (sessions.isNotEmpty() || searchQuery.isNotEmpty()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search title, notes, mood, weather…") },
                        leadingIcon = {
                            Icon(
                                imageVector = StrvaaIcons.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(
                                        imageVector = StrvaaIcons.Close,
                                        contentDescription = "Clear search",
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Filter pills
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (option in HistoryFilter.entries) {
                        val selected = option == filter
                        Surface(
                            onClick = { onSelectFilter(option) },
                            shape = CircleShape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.background
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 52.dp, bottom = 32.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = StrvaaIcons.Route,
                            contentDescription = null,
                            tint = StrvaaColors.Blaze,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = when {
                            sessions.isEmpty() -> "No saved paths yet"
                            query.isNotEmpty() -> "No matches for \"$query\""
                            else -> "No matching ${filter.label.lowercase()}"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (sessions.isEmpty()) {
                            "Record a run or walk, or import a GPX file to build your personal gallery of path designs."
                        } else {
                            "Try clearing the search or choosing another filter."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (sessions.isEmpty()) {
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onGoTrack,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = StrvaaColors.Blaze),
                            ) {
                                Text("Start tracking")
                            }
                            OutlinedButton(
                                onClick = onImportGpx,
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Import GPX")
                            }
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { session ->
                SessionHistoryCard(
                    session = session,
                    unit = unit,
                    numberFmt = numberFmt,
                    onClick = { onOpenSession(session.id) },
                )
            }
        }
    }
}

@Composable
private fun HeaderActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) StrvaaColors.Blaze else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SummaryStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color? = null,
    compact: Boolean = false,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = (if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge).copy(
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum",
            ),
            color = accent ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SessionHistoryCard(
    session: RunSession,
    unit: DistanceUnit,
    numberFmt: NumberFormat,
    onClick: () -> Unit,
) {
    val insights = remember(session.points, session.mode) {
        GeoMath.analyzeRoute(session.points, session.mode)
    }
    val shape = RoundedCornerShape(22.dp)

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PathDesignCanvas(
                points = session.points,
                style = session.style,
                mode = session.mode,
                unit = unit,
                options = session.renderOptions.copy(showStreetMap = false),
                pins = session.pins,
                isIndoor = session.isIndoor,
                isThumbnail = true,
                modifier = Modifier.size(94.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = if (session.mode == ActivityMode.RUN) StrvaaIcons.Run else StrvaaIcons.Walk,
                        contentDescription = null,
                        tint = StrvaaColors.Blaze,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "${session.mode.label} · ${insights.shape.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (session.isDemo) {
                        MicroTag("DEMO", Color(0xFF38BDF8))
                    }
                    if (session.isIndoor) {
                        MicroTag("INDOOR", Color(0xFFA78BFA))
                    }
                    if (session.isAutoDetected) {
                        MicroTag("AUTO", StrvaaColors.StartMint)
                    }
                }

                Text(
                    text = session.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = Formatters.formatDateTime(session.startedAtMs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (session.notes.isNotBlank()) {
                    Text(
                        text = session.notes,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val metaParts = buildList {
                    session.mood?.let { add("${it.badge} ${it.label}") }
                    session.weather?.let { add(it.label) }
                    if (session.pins.isNotEmpty()) {
                        add("${session.pins.size} ${if (session.pins.size == 1) "pin" else "pins"}")
                    }
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(1.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = Formatters.formatDistance(session.distanceMeters, unit),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = Formatters.formatDuration(session.durationMs),
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Text(
                        text = "${Formatters.formatPace(session.avgSpeedMps, unit)}${unit.paceLabel}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    if (session.steps > 0) {
                        Text(
                            text = "${numberFmt.format(session.steps)} steps",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = StrvaaColors.StartMint,
                            maxLines = 1,
                        )
                    }
                }
            }

            Icon(
                imageVector = StrvaaIcons.ChevronRight,
                contentDescription = "Open path",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun MicroTag(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 780)
@Composable
private fun HistoryScreenPreview() {
    val samples = remember {
        listOf(
            DemoRouteGenerator.buildSampleSession(ActivityMode.RUN).copy(
                id = "1",
                title = "Morning Park Loop",
                style = PathStyle.TRAIL,
            ),
            DemoRouteGenerator.buildSampleSession(ActivityMode.WALK).copy(
                id = "2",
                title = "Evening Riverside Walk",
                style = PathStyle.BLUEPRINT,
                isIndoor = true,
                isDemo = false,
            ),
            DemoRouteGenerator.buildSampleSession(ActivityMode.RUN).copy(
                id = "3",
                title = "Tempo Circuit",
                style = PathStyle.PACE,
                isDemo = false,
                isAutoDetected = true,
            ),
        )
    }
    StrvaaTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            HistoryScreen(
                sessions = samples,
                filter = HistoryFilter.ALL,
                searchQuery = "",
                unit = DistanceUnit.KM,
                contentPadding = PaddingValues(0.dp),
                onSelectFilter = {},
                onSearchQueryChange = {},
                onImportGpx = {},
                onOpenHeatmap = {},
                onOpenSession = {},
                onGoTrack = {},
            )
        }
    }
}
