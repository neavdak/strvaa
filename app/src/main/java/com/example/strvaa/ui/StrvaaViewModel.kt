package com.example.strvaa.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.strvaa.StrvaaApplication
import com.example.strvaa.data.BackupManager
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.domain.GpxCodec
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.ActivityMood
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.PathRenderOptions
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.PinType
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.TrackingSettings
import com.example.strvaa.model.TrackingState
import com.example.strvaa.model.TrackingStatus
import com.example.strvaa.model.WeatherTag
import com.example.strvaa.model.WeeklyGoal
import com.example.strvaa.model.WorkoutPlan
import com.example.strvaa.tracking.AutoDetectState
import com.example.strvaa.tracking.DailyStepState
import com.example.strvaa.tracking.HealthConnectUiState
import com.example.strvaa.tracking.LocationTrackingService
import com.example.strvaa.tracking.StepTrendTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(val label: String) {
    TRACK("Track"),
    STEPS("Steps"),
    HISTORY("History"),
    STATS("Stats"),
}

data class StepTrendsRequest(
    val initialTab: StepTrendTab,
    val anchorDayKey: Long,
)

enum class HistoryFilter(val label: String) {
    ALL("All"),
    RUNS("Runs"),
    WALKS("Walks"),
}

class StrvaaViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as StrvaaApplication
    private val repository = app.repository
    private val trackingManager = app.trackingManager
    private val dailyStepTracker = app.dailyStepTracker
    private val autoDetectManager = app.autoDetectManager
    private val healthConnectManager = app.healthConnectManager

    val trackingState: StateFlow<TrackingState> = trackingManager.state
    val sessions: StateFlow<List<RunSession>> = repository.sessions
    val unit: StateFlow<DistanceUnit> = repository.unit
    val preferredStyle: StateFlow<PathStyle> = repository.preferredStyle
    val renderOptions: StateFlow<PathRenderOptions> = repository.renderOptions
    val settings: StateFlow<TrackingSettings> = repository.settings
    val weeklyGoal: StateFlow<WeeklyGoal> = repository.weeklyGoal
    val dailySteps: StateFlow<DailyStepState> = dailyStepTracker.state
    val autoDetectState: StateFlow<AutoDetectState> = autoDetectManager.state
    val healthConnectState: StateFlow<HealthConnectUiState> = healthConnectManager.state
    val healthConnectPermissions: Set<String>
        get() = healthConnectManager.requiredPermissions

    private val _selectedTab = MutableStateFlow(AppTab.TRACK)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _showHeatmap = MutableStateFlow(false)
    val showHeatmap: StateFlow<Boolean> = _showHeatmap.asStateFlow()

    private val _stepTrendsRequest = MutableStateFlow<StepTrendsRequest?>(null)
    val stepTrendsRequest: StateFlow<StepTrendsRequest?> = _stepTrendsRequest.asStateFlow()

    private val _selectedSessionId = MutableStateFlow<String?>(null)
    val selectedSession: StateFlow<RunSession?> = combine(
        repository.sessions,
        _selectedSessionId,
    ) { list, id ->
        if (id == null) null else list.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    private val _pendingDraft = MutableStateFlow<RunSession?>(null)
    val pendingDraft: StateFlow<RunSession?> = _pendingDraft.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var wasRecordingBeforeDraft = false

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun openStepTrends(tab: StepTrendTab, anchorDayKey: Long) {
        _stepTrendsRequest.value = StepTrendsRequest(initialTab = tab, anchorDayKey = anchorDayKey)
    }

    fun closeStepTrends() {
        _stepTrendsRequest.value = null
    }

    fun setHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openHeatmap() {
        _showHeatmap.value = true
    }

    fun closeHeatmap() {
        _showHeatmap.value = false
    }

    fun openSession(id: String) {
        _selectedSessionId.value = id
    }

    fun closeSession() {
        _selectedSessionId.value = null
    }

    fun setMode(mode: ActivityMode) {
        trackingManager.setMode(mode)
    }

    fun setIndoor(indoor: Boolean) {
        trackingManager.setIndoor(indoor)
    }

    fun toggleUnit() {
        repository.toggleUnit()
    }

    fun setPreferredStyle(style: PathStyle) {
        repository.setPreferredStyle(style)
    }

    fun updateRenderOptions(options: PathRenderOptions) {
        repository.updateRenderOptions(options)
    }

    fun toggleStreetMap() {
        val current = renderOptions.value
        repository.updateRenderOptions(current.copy(showStreetMap = !current.showStreetMap))
    }

    fun updateSettings(settings: TrackingSettings) {
        val prev = repository.settings.value
        repository.updateSettings(settings)
        if (prev.autoDetectEnabled != settings.autoDetectEnabled) {
            autoDetectManager.syncWithSettings(settings)
        }
        if (prev.gpsPowerMode != settings.gpsPowerMode) {
            val cur = trackingManager.state.value
            if (cur.isActive && !cur.isDemo && !cur.isIndoor) {
                LocationTrackingService.refreshPowerMode(app)
            }
        }
    }

    fun setWorkoutPlan(plan: WorkoutPlan) {
        trackingManager.setWorkoutPlan(plan)
    }

    fun refreshHealthConnect() {
        viewModelScope.launch {
            healthConnectManager.refreshStatus()
        }
    }

    fun syncHealthConnect() {
        viewModelScope.launch {
            val msg = healthConnectManager.syncNow(repository.sessions.value, dailyStepTracker)
            postStatus(msg)
        }
    }

    fun trimSession(id: String, startFraction: Float, endFraction: Float) {
        viewModelScope.launch {
            val existing = repository.sessions.value.firstOrNull { it.id == id } ?: return@launch
            val trimmed = withContext(Dispatchers.Default) {
                GeoMath.trimSession(existing, startFraction, endFraction, repository.settings.value.weightKg)
            }
            repository.saveSession(trimmed)
            postStatus("Route trimmed")
        }
    }

    suspend fun buildBackupJson(): String = withContext(Dispatchers.Default) {
        val bundle = BackupManager.buildFromLiveState(repository, dailyStepTracker.state.value)
        BackupManager.encode(bundle)
    }

    fun restoreBackupJson(rawJson: String) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.Default) {
                runCatching { BackupManager.decode(rawJson) }.getOrNull()
            }
            if (parsed == null) {
                postStatus("Could not read Strvaa backup file")
                return@launch
            }
            repository.setUnit(parsed.unit)
            repository.setPreferredStyle(parsed.preferredStyle)
            repository.updateRenderOptions(parsed.renderOptions)
            repository.updateSettings(parsed.settings)
            repository.updateWeeklyGoal(parsed.weeklyGoal)
            dailyStepTracker.mergeExternalSteps(parsed.stepsByDay, goalOverride = parsed.dailyStepGoal)
            val added = repository.importSessionsBatch(parsed.sessions)
            val total = parsed.sessions.size
            postStatus("Restored $total ${if (total == 1) "route" else "routes"} ($added new) & ${parsed.stepsByDay.size} step days")
        }
    }

    fun setAutoDetectEnabled(enabled: Boolean, announce: Boolean = true) {
        val updated = repository.settings.value.copy(autoDetectEnabled = enabled)
        repository.updateSettings(updated)
        autoDetectManager.syncWithSettings(updated) { ok, reason ->
            if (!announce) return@syncWithSettings
            if (enabled && ok) {
                postStatus("Auto-detect workouts is active")
            } else if (!enabled) {
                postStatus("Auto-detect workouts turned off")
            } else if (reason != null && autoDetectManager.state.value.lastError != null) {
                postStatus(reason)
            }
        }
    }

    fun refreshAutoDetect() {
        autoDetectManager.refreshStatus()
    }

    fun updateWeeklyGoal(goal: WeeklyGoal) {
        repository.updateWeeklyGoal(goal)
    }

    fun startDailySteps() {
        dailyStepTracker.startListening()
    }

    fun stopDailySteps() {
        dailyStepTracker.stopListening()
    }

    fun setDailyStepGoal(goal: Int) {
        dailyStepTracker.setDailyGoal(goal)
    }

    fun markPermissionMissing() {
        trackingManager.setPermissionMissing()
    }

    fun clearError() {
        trackingManager.setError(null)
    }

    fun postStatus(message: String) {
        _statusMessage.value = message
    }

    fun clearStatus() {
        _statusMessage.value = null
    }

    fun startWithCountdown(
        hasLocationPermission: Boolean,
        requestLocationPermission: () -> Unit,
    ) {
        val current = trackingManager.state.value
        if (current.isActive || current.countdownSeconds != null) return
        if (current.isIndoor) {
            trackingManager.startCountdown { startIndoorTracking() }
        } else if (hasLocationPermission) {
            trackingManager.startCountdown { startLiveTracking() }
        } else {
            requestLocationPermission()
        }
    }

    fun startLiveWithCountdown() {
        val current = trackingManager.state.value
        if (current.isActive || current.countdownSeconds != null) return
        trackingManager.startCountdown { startLiveTracking() }
    }

    fun startIndoorWithCountdown() {
        val current = trackingManager.state.value
        if (current.isActive || current.countdownSeconds != null) return
        trackingManager.startCountdown { startIndoorTracking() }
    }

    fun skipCountdown() {
        if (trackingManager.state.value.countdownSeconds == null) return
        val indoor = trackingManager.state.value.isIndoor
        trackingManager.cancelCountdown()
        if (indoor) startIndoorTracking() else startLiveTracking()
    }

    fun cancelCountdown() {
        trackingManager.cancelCountdown()
    }

    fun startLiveTracking() {
        val mode = trackingManager.state.value.mode
        LocationTrackingService.start(app, mode)
    }

    fun startIndoorTracking() {
        val mode = trackingManager.state.value.mode
        trackingManager.startIndoor(mode)
    }

    fun startDemoTracking() {
        val mode = trackingManager.state.value.mode
        trackingManager.startDemo(mode)
    }

    fun pauseTracking() {
        val current = trackingManager.state.value
        if (current.isDemo || current.isIndoor) {
            trackingManager.pause()
        } else {
            LocationTrackingService.pause(app)
        }
    }

    fun resumeTracking() {
        val current = trackingManager.state.value
        if (current.isDemo || current.isIndoor) {
            trackingManager.resume()
        } else {
            LocationTrackingService.resume(app)
        }
    }

    fun setPocketLocked(locked: Boolean) {
        trackingManager.setPocketLocked(locked)
    }

    fun dropPin(label: String, type: PinType) {
        val resolved = label.trim().ifEmpty { type.label }
        trackingManager.dropPin(resolved, type)
        postStatus("Pinned: $resolved")
    }

    fun setGhostSession(session: RunSession?) {
        trackingManager.setGhostSession(session)
    }

    fun followSession(session: RunSession) {
        trackingManager.setGhostSession(session)
        _selectedSessionId.value = null
        _showHeatmap.value = false
        _selectedTab.value = AppTab.TRACK
        postStatus("Following: ${session.title}")
    }

    fun requestFinish() {
        val current = trackingManager.state.value
        if (!current.isActive) return
        wasRecordingBeforeDraft = current.status == TrackingStatus.RECORDING
        val draft = trackingManager.buildDraftSession(preferredStyle.value, renderOptions.value)
        if (wasRecordingBeforeDraft) {
            pauseTracking()
        }
        _pendingDraft.value = draft
    }

    fun cancelFinishAndResume() {
        _pendingDraft.value = null
        if (wasRecordingBeforeDraft) {
            resumeTracking()
        }
    }

    fun confirmSaveDraft(
        title: String,
        notes: String,
        mood: ActivityMood?,
        weather: WeatherTag?,
    ) {
        val draft = _pendingDraft.value ?: return
        val toSave = draft.copy(
            title = title.trim().ifEmpty { draft.title },
            notes = notes.trim(),
            mood = mood,
            weather = weather,
        )
        _pendingDraft.value = null
        val current = trackingManager.state.value
        if (!current.isDemo) {
            trackingManager.announceFinished()
        }
        if (current.isAutoDetected) {
            autoDetectManager.recordManualDismiss()
        }
        trackingManager.resetToIdle()
        if (!current.isDemo && !current.isIndoor) {
            LocationTrackingService.stop(app)
        }
        viewModelScope.launch {
            repository.saveSession(toSave)
            _selectedSessionId.value = toSave.id
            if (!toSave.isDemo) {
                healthConnectManager.exportSessionIfConnected(toSave)
            }
        }
    }

    fun discardDraft() {
        _pendingDraft.value = null
        val current = trackingManager.state.value
        if (current.isAutoDetected) {
            autoDetectManager.recordManualDismiss()
        }
        trackingManager.resetToIdle()
        if (!current.isDemo && !current.isIndoor) {
            LocationTrackingService.stop(app)
        }
    }

    fun renameSession(id: String, newTitle: String) {
        viewModelScope.launch {
            repository.updateTitle(id, newTitle)
        }
    }

    fun updateSessionStyle(id: String, style: PathStyle) {
        viewModelScope.launch {
            repository.updateStyle(id, style)
        }
    }

    fun updateSessionRenderOptions(id: String, options: PathRenderOptions) {
        viewModelScope.launch {
            repository.updateSessionRenderOptions(id, options)
        }
    }

    fun updateSessionMetadata(
        id: String,
        notes: String,
        mood: ActivityMood?,
        weather: WeatherTag?,
    ) {
        viewModelScope.launch {
            repository.updateMetadata(id, notes, mood, weather)
        }
    }

    fun deletePin(sessionId: String, pinId: String) {
        viewModelScope.launch {
            repository.deletePin(sessionId, pinId)
        }
    }

    fun deleteSession(id: String) {
        if (_selectedSessionId.value == id) {
            _selectedSessionId.value = null
        }
        if (trackingManager.state.value.ghostSessionId == id) {
            trackingManager.setGhostSession(null)
        }
        viewModelScope.launch {
            repository.deleteSession(id)
        }
    }

    fun importGpx(xml: String, fallbackTitle: String) {
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.Default) {
                runCatching { GpxCodec.decode(xml, fallbackTitle) }.getOrNull()
            }
            if (decoded != null) {
                repository.saveSession(decoded)
                _selectedSessionId.value = decoded.id
                postStatus("Imported \"${decoded.title}\"")
            } else {
                postStatus("Could not read GPX file")
            }
        }
    }
}
