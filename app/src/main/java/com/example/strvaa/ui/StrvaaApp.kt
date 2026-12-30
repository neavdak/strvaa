package com.example.strvaa.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.strvaa.QuickStartRequest
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.CollageLayout
import com.example.strvaa.model.CollagePeriod
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.RunSession
import com.example.strvaa.tracking.HealthConnectAvailability
import com.example.strvaa.ui.components.CollagePosterDialog
import com.example.strvaa.ui.components.CustomizeDesignDialog
import com.example.strvaa.ui.components.DropPinDialog
import com.example.strvaa.ui.components.EditDailyStepGoalDialog
import com.example.strvaa.ui.components.EditGoalDialog
import com.example.strvaa.ui.components.PathPosterExporter
import com.example.strvaa.ui.components.SaveSessionDialog
import com.example.strvaa.ui.components.StrvaaIcons
import com.example.strvaa.ui.components.TrackingSettingsDialog
import com.example.strvaa.ui.components.WorkoutPlanDialog
import com.example.strvaa.ui.screens.HeatmapScreen
import com.example.strvaa.ui.screens.HistoryScreen
import com.example.strvaa.ui.screens.RunDetailScreen
import com.example.strvaa.ui.screens.StatsScreen
import com.example.strvaa.ui.screens.StepsScreen
import com.example.strvaa.ui.screens.StepsTrendsScreen
import com.example.strvaa.ui.screens.TrackScreen
import com.example.strvaa.ui.theme.StrvaaColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StrvaaApp(
    quickStartRequest: QuickStartRequest? = null,
    onQuickStartHandled: () -> Unit = {},
    openSessionIdRequested: String? = null,
    onOpenSessionHandled: () -> Unit = {},
    openStepsRequested: Boolean = false,
    onOpenStepsHandled: () -> Unit = {},
    viewModel: StrvaaViewModel = viewModel(),
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val trackingState by viewModel.trackingState.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val preferredStyle by viewModel.preferredStyle.collectAsStateWithLifecycle()
    val renderOptions by viewModel.renderOptions.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val weeklyGoal by viewModel.weeklyGoal.collectAsStateWithLifecycle()
    val dailySteps by viewModel.dailySteps.collectAsStateWithLifecycle()
    val autoDetectState by viewModel.autoDetectState.collectAsStateWithLifecycle()
    val healthConnectState by viewModel.healthConnectState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val showHeatmap by viewModel.showHeatmap.collectAsStateWithLifecycle()
    val stepTrendsRequest by viewModel.stepTrendsRequest.collectAsStateWithLifecycle()
    val selectedSession by viewModel.selectedSession.collectAsStateWithLifecycle()
    val pendingDraft by viewModel.pendingDraft.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var pendingStartLive by remember { mutableStateOf(false) }
    var pendingStartIndoor by remember { mutableStateOf(false) }
    var showDesignDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showDropPinDialog by remember { mutableStateOf(false) }
    var showEditGoalDialog by remember { mutableStateOf(false) }
    var showEditDailyStepGoalDialog by remember { mutableStateOf(false) }
    var showWorkoutPlanDialog by remember { mutableStateOf(false) }
    var showCollageDialog by remember { mutableStateOf(false) }
    var isExportingCollage by remember { mutableStateOf(false) }
    var pendingCollageSave by remember {
        mutableStateOf<(() -> Unit)?>(null)
    }

    val personalRecords = remember(sessions) { GeoMath.computePersonalRecords(sessions) }

    // Keep screen on during active tracking when user enables the setting
    val keepOn = trackingState.isActive && settings.keepScreenOn
    DisposableEffect(context, keepOn) {
        val window = context.findActivity()?.window
        if (keepOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.startDailySteps()
                    viewModel.refreshAutoDetect()
                    viewModel.refreshHealthConnect()
                }
                Lifecycle.Event.ON_PAUSE -> viewModel.stopDailySteps()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopDailySteps()
        }
    }

    val launchHealthConnectPerms = rememberHealthConnectPermissionLauncher { granted ->
        viewModel.refreshHealthConnect()
        if (granted.containsAll(viewModel.healthConnectPermissions) && granted.isNotEmpty()) {
            viewModel.syncHealthConnect()
        } else {
            viewModel.postStatus("Health Connect permissions were not granted")
        }
    }

    val collageStoragePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingCollageSave
        pendingCollageSave = null
        if (granted) {
            action?.invoke()
        } else {
            viewModel.postStatus("Storage permission is needed to save collage posters on Android 9 and below")
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = runCatching {
                val json = viewModel.buildBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    } ?: error("Output stream unavailable")
                }
                true
            }.getOrDefault(false)
            viewModel.postStatus(if (ok) "Backup saved" else "Could not write backup file")
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        it.bufferedReader(Charsets.UTF_8).readText()
                    }
                }.getOrNull()
            }
            if (raw != null) {
                viewModel.restoreBackupJson(raw)
            } else {
                viewModel.postStatus("Could not open selected backup file")
            }
        }
    }

    val autoDetectBackgroundPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.setAutoDetectEnabled(true)
        } else {
            viewModel.refreshAutoDetect()
            scope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = "Choose Location → Allow all the time so GPS can start automatically.",
                    actionLabel = "Settings",
                    duration = SnackbarDuration.Long,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    openAppSettings(context)
                }
            }
        }
    }

    val autoDetectForegroundPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        val hasActivityNow = hasActivityRecognitionPermission(context)
        if (hasActivityNow) {
            viewModel.startDailySteps()
        }
        if (hasActivityNow && hasLocationPermission(context)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasBackgroundLocationPermission(context)) {
                autoDetectBackgroundPermLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            } else {
                viewModel.setAutoDetectEnabled(true)
            }
        } else {
            viewModel.refreshAutoDetect()
            scope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = "Location and physical activity permissions are required for auto-detect.",
                    actionLabel = "Settings",
                    duration = SnackbarDuration.Long,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    openAppSettings(context)
                }
            }
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshAutoDetect()
        if (!granted) {
            scope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = "Enable notifications in Settings to see auto-saved walks and runs.",
                    actionLabel = "Settings",
                    duration = SnackbarDuration.Long,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    openAppSettings(context)
                }
            }
        }
    }

    fun requestAutoDetectPermissions() {
        val hasActivity = hasActivityRecognitionPermission(context)
        val hasLoc = hasLocationPermission(context)

        if (!hasActivity || !hasLoc) {
            val toRequest = buildList {
                if (!hasLoc) {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasActivity) {
                    add(Manifest.permission.ACTIVITY_RECOGNITION)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission(context)) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            autoDetectForegroundPermLauncher.launch(toRequest)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasBackgroundLocationPermission(context)) {
            autoDetectBackgroundPermLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            viewModel.setAutoDetectEnabled(true)
        }
    }

    val dailyStepPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startDailySteps()
            viewModel.postStatus("All-day step counter enabled")
        } else {
            scope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = "Physical activity permission is needed for all-day step counting.",
                    actionLabel = "Settings",
                    duration = SnackbarDuration.Long,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    openAppSettings(context)
                }
            }
        }
    }

    val livePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            results[Manifest.permission.ACTIVITY_RECOGNITION] == true
        ) {
            viewModel.startDailySteps()
        }
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasLocationPermission(context)
        if (granted) {
            if (pendingStartLive) {
                pendingStartLive = false
                viewModel.startLiveWithCountdown()
            }
        } else {
            pendingStartLive = false
            viewModel.markPermissionMissing()
            scope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = "Location permission is needed to trace your GPS path.",
                    actionLabel = "Settings",
                    duration = SnackbarDuration.Long,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    openAppSettings(context)
                }
            }
        }
    }

    val activityRecLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startDailySteps()
        }
        if (pendingStartIndoor) {
            pendingStartIndoor = false
            if (!granted) {
                viewModel.postStatus("Physical activity permission denied; indoor steps won't be counted.")
            }
            viewModel.startIndoorWithCountdown()
        }
    }

    val gpxPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val xml = context.contentResolver.openInputStream(uri)?.use {
                        it.bufferedReader(Charsets.UTF_8).readText()
                    }
                    val name = queryDisplayName(context, uri)
                        ?.substringBeforeLast('.')
                        ?.ifBlank { null }
                        ?: "Imported Route"
                    xml?.let { it to name }
                }.getOrNull()
            }
            if (loaded != null) {
                viewModel.importGpx(loaded.first, loaded.second)
            } else {
                viewModel.postStatus("Could not open selected file")
            }
        }
    }

    fun requestStart(overrideIndoor: Boolean = trackingState.isIndoor) {
        if (overrideIndoor) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACTIVITY_RECOGNITION,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                pendingStartIndoor = true
                activityRecLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            } else {
                viewModel.startIndoorWithCountdown()
            }
            return
        }

        viewModel.startWithCountdown(
            hasLocationPermission = hasLocationPermission(context),
            requestLocationPermission = {
                pendingStartLive = true
                val permissions = buildList {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        add(Manifest.permission.ACTIVITY_RECOGNITION)
                    }
                }.toTypedArray()
                livePermissionLauncher.launch(permissions)
            },
        )
    }

    fun runSaveCollage(
        matched: List<RunSession>,
        period: CollagePeriod,
        layout: CollageLayout,
        style: PathStyle,
    ) {
        val saveAction = {
            scope.launch {
                isExportingCollage = true
                val ok = PathPosterExporter.saveCollageToGallery(
                    context = context,
                    sessions = matched,
                    period = period,
                    layout = layout,
                    style = style,
                    unit = unit,
                    isDark = isDark,
                )
                isExportingCollage = false
                viewModel.postStatus(if (ok) "Collage saved to Gallery" else "Could not save collage")
            }
            Unit
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingCollageSave = saveAction
            collageStoragePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            saveAction()
        }
    }

    LaunchedEffect(quickStartRequest) {
        val req = quickStartRequest ?: return@LaunchedEffect
        onQuickStartHandled()
        viewModel.closeSession()
        viewModel.closeHeatmap()
        viewModel.closeStepTrends()
        viewModel.selectTab(AppTab.TRACK)
        if (!trackingState.isActive && trackingState.countdownSeconds == null) {
            req.mode?.let(viewModel::setMode)
            req.indoor?.let(viewModel::setIndoor)
            val targetIndoor = req.indoor ?: trackingState.isIndoor
            requestStart(overrideIndoor = targetIndoor)
        }
    }

    LaunchedEffect(openSessionIdRequested) {
        val sessionId = openSessionIdRequested ?: return@LaunchedEffect
        onOpenSessionHandled()
        viewModel.closeHeatmap()
        viewModel.closeStepTrends()
        viewModel.selectTab(AppTab.HISTORY)
        viewModel.openSession(sessionId)
    }

    LaunchedEffect(openStepsRequested) {
        if (!openStepsRequested) return@LaunchedEffect
        onOpenStepsHandled()
        viewModel.closeSession()
        viewModel.closeHeatmap()
        viewModel.closeStepTrends()
        viewModel.selectTab(AppTab.STEPS)
    }

    LaunchedEffect(trackingState.errorMessage) {
        val msg = trackingState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearError()
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatus()
    }

    val connectHealthConnectAction: () -> Unit = {
        when (healthConnectState.availability) {
            HealthConnectAvailability.UPDATE_REQUIRED -> openHealthConnectStore(context)
            HealthConnectAvailability.AVAILABLE -> {
                val perms = viewModel.healthConnectPermissions
                if (perms.isNotEmpty()) {
                    launchHealthConnectPerms(perms)
                }
            }
            HealthConnectAvailability.UNAVAILABLE -> {
                viewModel.postStatus("Health Connect is not available on this device")
            }
        }
    }

    val requestDailyStepsPermissionAction: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            dailyStepPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        } else {
            viewModel.startDailySteps()
        }
    }

    val activeDetail = selectedSession
    val activeTrends = stepTrendsRequest
    when {
        activeDetail != null -> {
            BackHandler { viewModel.closeSession() }
            RunDetailScreen(
                session = activeDetail,
                unit = unit,
                personalRecords = personalRecords,
                onBack = viewModel::closeSession,
                onUpdateStyle = { viewModel.updateSessionStyle(activeDetail.id, it) },
                onUpdateRenderOptions = { viewModel.updateSessionRenderOptions(activeDetail.id, it) },
                onRename = { viewModel.renameSession(activeDetail.id, it) },
                onUpdateMetadata = { notes, mood, weather ->
                    viewModel.updateSessionMetadata(activeDetail.id, notes, mood, weather)
                },
                onDeletePin = { pinId -> viewModel.deletePin(activeDetail.id, pinId) },
                onFollowRoute = { viewModel.followSession(activeDetail) },
                onDelete = { viewModel.deleteSession(activeDetail.id) },
                onShowMessage = viewModel::postStatus,
                privacyZone = settings.privacyZone,
                weightKg = settings.weightKg,
                onTrimRoute = { startFrac, endFrac ->
                    viewModel.trimSession(activeDetail.id, startFrac, endFrac)
                },
            )
        }

        activeTrends != null -> {
            BackHandler { viewModel.closeStepTrends() }
            StepsTrendsScreen(
                dailySteps = dailySteps,
                sessions = sessions,
                unit = unit,
                walkStrideMeters = settings.walkStrideMeters,
                weightKg = settings.weightKg,
                initialTab = activeTrends.initialTab,
                initialAnchorDayKey = activeTrends.anchorDayKey,
                healthConnectState = healthConnectState,
                onBack = viewModel::closeStepTrends,
                onEditDailyStepGoal = { showEditDailyStepGoalDialog = true },
                onSyncHealthConnect = viewModel::syncHealthConnect,
                onConnectHealthConnect = connectHealthConnectAction,
                onOpenSession = { id ->
                    viewModel.closeStepTrends()
                    viewModel.openSession(id)
                },
                onOpenHistory = {
                    viewModel.closeStepTrends()
                    viewModel.selectTab(AppTab.HISTORY)
                },
            )
        }

        showHeatmap -> {
            BackHandler { viewModel.closeHeatmap() }
            HeatmapScreen(
                sessions = sessions,
                initialStyle = preferredStyle,
                onBack = viewModel::closeHeatmap,
            )
        }

        else -> {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                    ) {
                        for (tab in AppTab.entries) {
                            val isSelected = tab == selectedTab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = when (tab) {
                                            AppTab.TRACK -> StrvaaIcons.Route
                                            AppTab.STEPS -> StrvaaIcons.Footsteps
                                            AppTab.HISTORY -> StrvaaIcons.History
                                            AppTab.STATS -> StrvaaIcons.Stats
                                        },
                                        contentDescription = tab.label,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (tab == AppTab.HISTORY && sessions.isNotEmpty()) {
                                            "${tab.label} (${sessions.size})"
                                        } else {
                                            tab.label
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = StrvaaColors.Blaze,
                                    selectedTextColor = StrvaaColors.Blaze,
                                    indicatorColor = StrvaaColors.Blaze.copy(alpha = 0.14f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Crossfade(targetState = selectedTab, label = "tabCrossfade") { tab ->
                    when (tab) {
                        AppTab.TRACK -> TrackScreen(
                            state = trackingState,
                            unit = unit,
                            style = preferredStyle,
                            renderOptions = renderOptions,
                            autoDetectActive = autoDetectState.isEnabled && autoDetectState.isRegistered,
                            onOpenWorkoutPlan = { showWorkoutPlanDialog = true },
                            onSelectMode = viewModel::setMode,
                            onSetIndoor = viewModel::setIndoor,
                            onToggleUnit = viewModel::toggleUnit,
                            onToggleStreetMap = viewModel::toggleStreetMap,
                            onOpenDesign = { showDesignDialog = true },
                            onOpenSettings = { showSettingsDialog = true },
                            onOpenDropPin = { showDropPinDialog = true },
                            onClearGhost = { viewModel.setGhostSession(null) },
                            onSetPocketLocked = viewModel::setPocketLocked,
                            onStart = { requestStart() },
                            onStartDemo = viewModel::startDemoTracking,
                            onSkipCountdown = viewModel::skipCountdown,
                            onCancelCountdown = viewModel::cancelCountdown,
                            onPause = viewModel::pauseTracking,
                            onResume = viewModel::resumeTracking,
                            onFinish = viewModel::requestFinish,
                            modifier = Modifier
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding),
                        )

                        AppTab.STEPS -> StepsScreen(
                            dailySteps = dailySteps,
                            sessions = sessions,
                            unit = unit,
                            walkStrideMeters = settings.walkStrideMeters,
                            weightKg = settings.weightKg,
                            healthConnectState = healthConnectState,
                            contentPadding = innerPadding,
                            onEditDailyStepGoal = { showEditDailyStepGoalDialog = true },
                            onRequestStepPermission = requestDailyStepsPermissionAction,
                            onOpenTrends = { trendTab, anchorDay ->
                                viewModel.openStepTrends(trendTab, anchorDay)
                            },
                            onConnectHealthConnect = connectHealthConnectAction,
                            onSyncHealthConnect = viewModel::syncHealthConnect,
                            modifier = Modifier.consumeWindowInsets(innerPadding),
                        )

                        AppTab.HISTORY -> HistoryScreen(
                            sessions = sessions,
                            filter = historyFilter,
                            searchQuery = searchQuery,
                            unit = unit,
                            contentPadding = innerPadding,
                            onSelectFilter = viewModel::setHistoryFilter,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onImportGpx = {
                                gpxPickerLauncher.launch(arrayOf("application/gpx+xml", "application/xml", "text/xml", "*/*"))
                            },
                            onOpenHeatmap = viewModel::openHeatmap,
                            onOpenSession = viewModel::openSession,
                            onGoTrack = { viewModel.selectTab(AppTab.TRACK) },
                            modifier = Modifier.consumeWindowInsets(innerPadding),
                        )

                        AppTab.STATS -> StatsScreen(
                            sessions = sessions,
                            weeklyGoal = weeklyGoal,
                            dailySteps = dailySteps,
                            unit = unit,
                            preferredStyle = preferredStyle,
                            contentPadding = innerPadding,
                            onEditGoal = { showEditGoalDialog = true },
                            onRequestStepPermission = requestDailyStepsPermissionAction,
                            onEditDailyStepGoal = { showEditDailyStepGoalDialog = true },
                            onOpenSteps = { viewModel.selectTab(AppTab.STEPS) },
                            onOpenSession = viewModel::openSession,
                            onOpenHeatmap = viewModel::openHeatmap,
                            healthConnectState = healthConnectState,
                            onOpenCollage = { showCollageDialog = true },
                            onConnectHealthConnect = connectHealthConnectAction,
                            onSyncHealthConnect = viewModel::syncHealthConnect,
                            onExportBackup = {
                                val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                backupExportLauncher.launch("Strvaa_Backup_$stamp.json")
                            },
                            onRestoreBackup = {
                                backupRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            modifier = Modifier.consumeWindowInsets(innerPadding),
                        )
                    }
                }
            }
        }
    }

    val draft = pendingDraft
    if (draft != null) {
        SaveSessionDialog(
            draft = draft,
            unit = unit,
            onSave = viewModel::confirmSaveDraft,
            onDiscard = viewModel::discardDraft,
            onResume = viewModel::cancelFinishAndResume,
        )
    }

    if (showDesignDialog) {
        CustomizeDesignDialog(
            selectedStyle = preferredStyle,
            options = renderOptions,
            isIndoor = trackingState.isIndoor,
            onSelectStyle = viewModel::setPreferredStyle,
            onUpdateOptions = viewModel::updateRenderOptions,
            onDismiss = { showDesignDialog = false },
        )
    }

    if (showSettingsDialog) {
        TrackingSettingsDialog(
            settings = settings,
            autoDetectState = autoDetectState,
            unit = unit,
            sessions = sessions,
            activeGhostId = trackingState.ghostSessionId,
            onUpdateSettings = viewModel::updateSettings,
            onToggleAutoDetect = { enabled ->
                if (!enabled) {
                    viewModel.setAutoDetectEnabled(false)
                } else if (!autoDetectState.permissions.hasPlayServices) {
                    viewModel.postStatus("Google Play services is required for auto-detect.")
                } else {
                    viewModel.setAutoDetectEnabled(true, announce = false)
                    requestAutoDetectPermissions()
                }
            },
            onFixAutoDetectPermissions = ::requestAutoDetectPermissions,
            onRequestNotifications = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onOpenBatterySettings = { openBatterySettings(context) },
            onSelectGhost = viewModel::setGhostSession,
            onDismiss = { showSettingsDialog = false },
        )
    }

    if (showDropPinDialog) {
        DropPinDialog(
            onDrop = { label, type ->
                showDropPinDialog = false
                viewModel.dropPin(label, type)
            },
            onDismiss = { showDropPinDialog = false },
        )
    }

    if (showEditGoalDialog) {
        EditGoalDialog(
            goal = weeklyGoal,
            unit = unit,
            onConfirm = { goal ->
                showEditGoalDialog = false
                viewModel.updateWeeklyGoal(goal)
            },
            onDismiss = { showEditGoalDialog = false },
        )
    }

    if (showEditDailyStepGoalDialog) {
        EditDailyStepGoalDialog(
            currentGoal = dailySteps.dailyGoal,
            onConfirm = { goal ->
                showEditDailyStepGoalDialog = false
                viewModel.setDailyStepGoal(goal)
            },
            onDismiss = { showEditDailyStepGoalDialog = false },
        )
    }

    if (showWorkoutPlanDialog) {
        WorkoutPlanDialog(
            currentPlan = trackingState.workoutPlan,
            unit = unit,
            onConfirm = { plan ->
                showWorkoutPlanDialog = false
                viewModel.setWorkoutPlan(plan)
            },
            onDismiss = { showWorkoutPlanDialog = false },
        )
    }

    if (showCollageDialog) {
        CollagePosterDialog(
            sessions = sessions,
            initialStyle = preferredStyle,
            unit = unit,
            isBusy = isExportingCollage,
            onSave = { matched, period, layout, style ->
                runSaveCollage(matched, period, layout, style)
            },
            onShare = { matched, period, layout, style ->
                scope.launch {
                    isExportingCollage = true
                    val ok = PathPosterExporter.exportCollageAndShare(
                        context = context,
                        sessions = matched,
                        period = period,
                        layout = layout,
                        style = style,
                        unit = unit,
                        isDark = isDark,
                    )
                    isExportingCollage = false
                    if (!ok) {
                        viewModel.postStatus("Could not share collage")
                    }
                }
            },
            onDismiss = { showCollageDialog = false },
        )
    }
}

@Composable
private fun rememberHealthConnectPermissionLauncher(
    onResult: (Set<String>) -> Unit,
): (Set<String>) -> Unit {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        rememberHealthConnectPermissionLauncherApi26(onResult)
    } else {
        { _ -> }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
private fun rememberHealthConnectPermissionLauncherApi26(
    onResult: (Set<String>) -> Unit,
): (Set<String>) -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
        onResult = onResult,
    )
    return { permissions -> launcher.launch(permissions) }
}

private fun openHealthConnectStore(context: Context) {
    val pkg = "com.google.android.apps.healthdata"
    val market = Intent(Intent.ACTION_VIEW, "market://details?id=$pkg".toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(market) }.onFailure {
        val web = Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$pkg".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(web) }
    }
}

private fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

private fun hasActivityRecognitionPermission(context: Context): Boolean {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACTIVITY_RECOGNITION,
        ) == PackageManager.PERMISSION_GRANTED
}

private fun hasBackgroundLocationPermission(context: Context): Boolean {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
}

private fun hasNotificationPermission(context: Context): Boolean {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

private fun openBatterySettings(context: Context) {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure { openAppSettings(context) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}
