package com.example.strvaa.tracking

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.strvaa.domain.DemoRouteGenerator
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.domain.LocationFilter
import com.example.strvaa.domain.WorkoutCoachLogic
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.ActivityMood
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.GpsSignalStatus
import com.example.strvaa.model.IntervalPhase
import com.example.strvaa.model.PathRenderOptions
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.PinType
import com.example.strvaa.model.RoutePin
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.TrackPoint
import com.example.strvaa.model.TrackingSettings
import com.example.strvaa.model.TrackingState
import com.example.strvaa.model.TrackingStatus
import com.example.strvaa.model.VoiceCueInterval
import com.example.strvaa.model.VoiceEvent
import com.example.strvaa.model.WeatherTag
import com.example.strvaa.model.WorkoutPlan
import com.example.strvaa.model.WorkoutPlanType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

class TrackingSessionManager(
    context: Context,
    private val settingsProvider: () -> TrackingSettings,
    private val unitProvider: () -> DistanceUnit,
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val filter = LocationFilter()
    private val voiceCoach = VoiceCoach(appContext)
    private val stepAndCompass = StepAndCompassTracker(
        context = appContext,
        onStep = ::onStepDetected,
        onHeading = ::onCompassHeading,
    )

    private val _state = MutableStateFlow(TrackingState())
    val state: StateFlow<TrackingState> = _state.asStateFlow()

    private var timerJob: Job? = null
    private var demoJob: Job? = null
    private var countdownJob: Job? = null

    private var accumulatedElapsedMs: Long = 0L
    private var resumedRealtimeMs: Long = 0L
    private var lastMovementRealtimeMs: Long = 0L
    private var lastStepRealtimeMs: Long = 0L
    private var currentSegmentIndex: Int = 0
    private var pendingNewSegment: Boolean = false
    private var lastAnnouncedUnit: Int = 0
    private var lastAnnounced5Min: Int = 0

    // Synthetic local coordinate state for indoor step+compass mode
    private var indoorEastMeters: Double = 0.0
    private var indoorNorthMeters: Double = 0.0
    private var indoorStepsSinceLastPoint: Int = 0
    private var liveCompassHeadingDeg: Float = 0f
    private var hasCompassHeading: Boolean = false
    private var lastAutoPauseAnchorLat: Double? = null
    private var lastAutoPauseAnchorLon: Double? = null

    // Workout coaching cue state
    private var announcedGoalHalfway: Boolean = false
    private var announcedGoalComplete: Boolean = false
    private var lastAnnouncedIntervalKey: String? = null
    private var lastPaceCueElapsedMs: Long = 0L

    val hasStepSensor: Boolean
        get() = stepAndCompass.hasStepSensor

    fun setMode(mode: ActivityMode) {
        if (_state.value.status != TrackingStatus.IDLE) return
        _state.update { it.copy(mode = mode) }
    }

    fun setIndoor(indoor: Boolean) {
        if (_state.value.status != TrackingStatus.IDLE) return
        _state.update {
            it.copy(
                isIndoor = indoor,
                gpsStatus = if (indoor) GpsSignalStatus.INDOOR else GpsSignalStatus.WAITING,
            )
        }
    }

    fun setGhostSession(session: RunSession?) {
        _state.update {
            it.copy(
                ghostSessionId = session?.id,
                ghostTitle = session?.title,
                ghostPoints = session?.points ?: emptyList(),
            )
        }
    }

    fun setWorkoutPlan(plan: WorkoutPlan) {
        resetWorkoutCueTracking()
        _state.update { s ->
            val eval = if (s.isActive) {
                WorkoutCoachLogic.evaluate(
                    plan = plan,
                    distanceMeters = s.distanceMeters,
                    elapsedMs = s.elapsedMs,
                    currentSpeedMps = s.currentSpeedMps,
                    avgSpeedMps = s.avgSpeedMps,
                    unit = unitProvider(),
                )
            } else {
                null
            }
            s.copy(workoutPlan = plan, workoutStatus = eval)
        }
    }

    private fun resetWorkoutCueTracking() {
        announcedGoalHalfway = false
        announcedGoalComplete = false
        lastAnnouncedIntervalKey = null
        lastPaceCueElapsedMs = 0L
    }

    fun setPocketLocked(locked: Boolean) {
        _state.update { it.copy(isPocketLocked = locked) }
    }

    fun setPermissionMissing() {
        if (_state.value.status == TrackingStatus.IDLE) {
            _state.update { it.copy(gpsStatus = GpsSignalStatus.NO_PERMISSION) }
        }
    }

    fun setError(message: String?) {
        _state.update { it.copy(errorMessage = message) }
    }

    fun startCountdown(onComplete: () -> Unit) {
        countdownJob?.cancel()
        if (!settingsProvider().countdownEnabled) {
            onComplete()
            return
        }
        countdownJob = scope.launch {
            for (sec in 3 downTo 1) {
                _state.update { it.copy(countdownSeconds = sec) }
                if (settingsProvider().voiceCueInterval != VoiceCueInterval.OFF) {
                    voiceCoach.speak(sec.toString())
                }
                delay(850.milliseconds)
            }
            _state.update { it.copy(countdownSeconds = null) }
            onComplete()
        }
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _state.update { it.copy(countdownSeconds = null) }
    }

    fun startRecording(mode: ActivityMode, isAutoDetected: Boolean = false) {
        val ghost = if (isAutoDetected) {
            Triple(null, null, emptyList())
        } else {
            Triple(_state.value.ghostSessionId, _state.value.ghostTitle, _state.value.ghostPoints)
        }
        stopJobs()
        filter.reset()
        accumulatedElapsedMs = 0L
        resumedRealtimeMs = SystemClock.elapsedRealtime()
        lastMovementRealtimeMs = resumedRealtimeMs
        lastStepRealtimeMs = 0L
        currentSegmentIndex = 0
        pendingNewSegment = false
        lastAnnouncedUnit = 0
        lastAnnounced5Min = 0
        lastAutoPauseAnchorLat = null
        lastAutoPauseAnchorLon = null

        val plan = if (isAutoDetected) WorkoutPlan() else _state.value.workoutPlan
        resetWorkoutCueTracking()

        _state.value = TrackingState(
            status = TrackingStatus.RECORDING,
            mode = mode,
            isIndoor = false,
            startedAtMs = System.currentTimeMillis(),
            gpsStatus = GpsSignalStatus.WAITING,
            isDemo = false,
            isAutoDetected = isAutoDetected,
            ghostSessionId = ghost.first,
            ghostTitle = ghost.second,
            ghostPoints = ghost.third,
            workoutPlan = plan,
            workoutStatus = WorkoutCoachLogic.evaluate(plan, 0.0, 0L, 0f, 0f, unitProvider()),
        )
        stepAndCompass.start(includeSteps = canReadSteps(), includeCompass = true)
        startTimer()
        StrvaaQuickTileService.requestUpdate(appContext)
        if (!isAutoDetected) {
            announceIfEnabled(VoiceEvent.STARTED)
        }
    }

    fun updateAutoDetectedMode(mode: ActivityMode) {
        val current = _state.value
        if (!current.isActive || !current.isAutoDetected || current.mode == mode) return
        _state.update { it.copy(mode = mode) }
    }

    fun startIndoor(mode: ActivityMode) {
        val ghost = Triple(_state.value.ghostSessionId, _state.value.ghostTitle, _state.value.ghostPoints)
        stopJobs()
        filter.reset()
        accumulatedElapsedMs = 0L
        resumedRealtimeMs = SystemClock.elapsedRealtime()
        lastMovementRealtimeMs = resumedRealtimeMs
        lastStepRealtimeMs = 0L
        currentSegmentIndex = 0
        pendingNewSegment = false
        lastAnnouncedUnit = 0
        lastAnnounced5Min = 0
        indoorEastMeters = 0.0
        indoorNorthMeters = 0.0
        indoorStepsSinceLastPoint = 0

        val startedAt = System.currentTimeMillis()
        val origin = TrackPoint(
            latitude = INDOOR_ORIGIN_LAT,
            longitude = INDOOR_ORIGIN_LON,
            timestampMs = startedAt,
            bearingDeg = liveCompassHeadingDeg,
            distanceFromStartMeters = 0.0,
            segmentIndex = 0,
        )
        val plan = _state.value.workoutPlan
        resetWorkoutCueTracking()
        _state.value = TrackingState(
            status = TrackingStatus.RECORDING,
            mode = mode,
            isIndoor = true,
            points = listOf(origin),
            startedAtMs = startedAt,
            gpsStatus = GpsSignalStatus.INDOOR,
            hasBearing = hasCompassHeading,
            currentBearingDeg = liveCompassHeadingDeg,
            isDemo = false,
            ghostSessionId = ghost.first,
            ghostTitle = ghost.second,
            ghostPoints = ghost.third,
            workoutPlan = plan,
            workoutStatus = WorkoutCoachLogic.evaluate(plan, 0.0, 0L, 0f, 0f, unitProvider()),
            errorMessage = if (!stepAndCompass.hasStepSensor) {
                "No hardware step sensor detected on this device. Distance won't advance indoors."
            } else {
                null
            },
        )
        stepAndCompass.start(includeSteps = canReadSteps(), includeCompass = true)
        startTimer()
        StrvaaQuickTileService.requestUpdate(appContext)
        announceIfEnabled(VoiceEvent.STARTED)
    }

    fun startDemo(mode: ActivityMode) {
        val ghost = Triple(_state.value.ghostSessionId, _state.value.ghostTitle, _state.value.ghostPoints)
        stopJobs()
        filter.reset()
        accumulatedElapsedMs = 0L
        currentSegmentIndex = 0
        pendingNewSegment = false
        lastAnnouncedUnit = 0
        lastAnnounced5Min = 0
        val startedAt = System.currentTimeMillis()
        val stride = if (mode == ActivityMode.RUN) 1.05 else 0.72

        val plan = _state.value.workoutPlan
        resetWorkoutCueTracking()
        _state.value = TrackingState(
            status = TrackingStatus.RECORDING,
            mode = mode,
            isIndoor = false,
            startedAtMs = startedAt,
            gpsStatus = GpsSignalStatus.DEMO,
            isDemo = true,
            ghostSessionId = ghost.first,
            ghostTitle = ghost.second,
            ghostPoints = ghost.third,
            workoutPlan = plan,
            workoutStatus = WorkoutCoachLogic.evaluate(plan, 0.0, 0L, 0f, 0f, unitProvider()),
        )

        val waypoints = DemoRouteGenerator.generateWaypoints(mode, totalSteps = 84)
        demoJob = scope.launch {
            var cumulativeDist = 0.0
            var simulatedElapsedMs = 0L
            for (i in waypoints.indices) {
                while (isActive && _state.value.status == TrackingStatus.PAUSED) {
                    delay(120.milliseconds)
                }
                if (!isActive || _state.value.status == TrackingStatus.IDLE) break

                val east = waypoints[i].first
                val north = waypoints[i].second
                val ll = DemoRouteGenerator.toLatLon(east, north)
                val progress = i.toFloat() / waypoints.lastIndex.coerceAtLeast(1)
                val speed = DemoRouteGenerator.speedForProgress(progress, mode)
                val currentPoints = _state.value.points

                val bearing = if (i == 0) {
                    GeoMath.normalizeAngle(
                        Math.toDegrees(atan2(waypoints[1].first - east, waypoints[1].second - north)).toFloat()
                    )
                } else {
                    val step = hypot(east - waypoints[i - 1].first, north - waypoints[i - 1].second)
                    cumulativeDist += step
                    simulatedElapsedMs += ((step / speed.coerceAtLeast(0.5f)) * 1000.0).toLong()
                    GeoMath.bearingDegrees(currentPoints.last().latitude, currentPoints.last().longitude, ll.first, ll.second)
                }

                val nextPoint = TrackPoint(
                    latitude = ll.first,
                    longitude = ll.second,
                    timestampMs = startedAt + simulatedElapsedMs,
                    speedMps = speed,
                    bearingDeg = bearing,
                    accuracyMeters = 3.5f,
                    altitudeMeters = DemoRouteGenerator.altitudeForProgress(progress),
                    distanceFromStartMeters = cumulativeDist,
                    segmentIndex = 0,
                )

                _state.update { s ->
                    val nextElapsed = simulatedElapsedMs
                    val avgSpd = if (nextElapsed >= 1_000L) (cumulativeDist / (nextElapsed / 1000.0)).toFloat() else 0f
                    val eval = WorkoutCoachLogic.evaluate(
                        plan = s.workoutPlan,
                        distanceMeters = cumulativeDist,
                        elapsedMs = nextElapsed,
                        currentSpeedMps = speed,
                        avgSpeedMps = avgSpd,
                        unit = unitProvider(),
                    )
                    s.copy(
                        points = s.points + nextPoint,
                        elapsedMs = nextElapsed,
                        distanceMeters = cumulativeDist,
                        steps = (cumulativeDist / stride).roundToInt(),
                        currentSpeedMps = speed,
                        maxSpeedMps = max(s.maxSpeedMps, speed),
                        currentBearingDeg = bearing,
                        hasBearing = true,
                        lastAccuracyMeters = 3.5f,
                        workoutStatus = eval,
                    )
                }
                delay(145.milliseconds)
            }
            if (isActive && _state.value.status == TrackingStatus.RECORDING && _state.value.isDemo) {
                _state.update { it.copy(status = TrackingStatus.PAUSED, currentSpeedMps = 0f) }
            }
        }
    }

    fun pause(isAuto: Boolean = false) {
        val current = _state.value
        if (current.status != TrackingStatus.RECORDING) return
        if (!current.isDemo) {
            accumulatedElapsedMs += SystemClock.elapsedRealtime() - resumedRealtimeMs
            timerJob?.cancel()
            timerJob = null
        }
        val last = current.points.lastOrNull()
        lastAutoPauseAnchorLat = last?.latitude
        lastAutoPauseAnchorLon = last?.longitude
        _state.update {
            it.copy(
                status = TrackingStatus.PAUSED,
                isAutoPaused = isAuto,
                elapsedMs = if (it.isDemo) it.elapsedMs else accumulatedElapsedMs,
                currentSpeedMps = 0f,
            )
        }
        if (!current.isDemo) {
            announceIfEnabled(if (isAuto) VoiceEvent.AUTO_PAUSED else VoiceEvent.PAUSED)
        }
    }

    fun resume() {
        val current = _state.value
        if (current.status != TrackingStatus.PAUSED) return
        if (current.isDemo) {
            if (demoJob?.isActive != true) {
                startDemo(current.mode)
                return
            }
        } else {
            currentSegmentIndex += 1
            pendingNewSegment = !current.isIndoor
            resumedRealtimeMs = SystemClock.elapsedRealtime()
            lastMovementRealtimeMs = resumedRealtimeMs
            lastAutoPauseAnchorLat = null
            lastAutoPauseAnchorLon = null
            startTimer()
        }
        _state.update { it.copy(status = TrackingStatus.RECORDING, isAutoPaused = false) }
        if (!current.isDemo) {
            announceIfEnabled(VoiceEvent.RESUMED)
        }
    }

    fun dropPin(label: String, type: PinType) {
        val current = _state.value
        val tip = current.points.lastOrNull()
        val pin = RoutePin(
            id = UUID.randomUUID().toString(),
            label = label.trim().ifEmpty { type.label },
            type = type,
            latitude = tip?.latitude ?: INDOOR_ORIGIN_LAT,
            longitude = tip?.longitude ?: INDOOR_ORIGIN_LON,
            timestampMs = System.currentTimeMillis(),
            distanceFromStartMeters = current.distanceMeters,
        )
        _state.update { it.copy(pins = it.pins + pin) }
    }

    fun onLocationUpdate(
        latitude: Double,
        longitude: Double,
        timestampMs: Long,
        reportedSpeedMps: Float?,
        reportedBearingDeg: Float?,
        accuracyMeters: Float,
        altitudeMeters: Double,
    ) {
        val current = _state.value
        if (current.isDemo || current.isIndoor) return
        if (current.status == TrackingStatus.PAUSED && !current.isAutoPaused) return
        if (current.status == TrackingStatus.IDLE) return

        val signal = when {
            accuracyMeters <= 20f -> GpsSignalStatus.GOOD
            accuracyMeters <= 50f -> GpsSignalStatus.WEAK
            else -> GpsSignalStatus.WAITING
        }

        val resumeSpeedThreshold = if (current.mode == ActivityMode.WALK) 0.72f else 1.05f
        if (current.status == TrackingStatus.PAUSED) {
            val anchorLat = lastAutoPauseAnchorLat
            val anchorLon = lastAutoPauseAnchorLon
            val moved = if (anchorLat != null && anchorLon != null && accuracyMeters <= 28f) {
                GeoMath.distanceMeters(anchorLat, anchorLon, latitude, longitude)
            } else {
                0.0
            }
            val fastEnough = reportedSpeedMps != null && reportedSpeedMps >= resumeSpeedThreshold && accuracyMeters <= 28f
            if (moved >= 4.5 || fastEnough) {
                resume()
            } else {
                _state.update { it.copy(gpsStatus = signal, lastAccuracyMeters = accuracyMeters) }
                return
            }
        }

        val active = _state.value
        val accepted = filter.accept(
            latitude = latitude,
            longitude = longitude,
            timestampMs = timestampMs,
            reportedSpeedMps = reportedSpeedMps,
            reportedBearingDeg = reportedBearingDeg,
            accuracyMeters = accuracyMeters,
            altitudeMeters = altitudeMeters,
            lastPoint = active.points.lastOrNull(),
            segmentIndex = currentSegmentIndex,
            isNewSegment = pendingNewSegment,
        )

        val nowRt = SystemClock.elapsedRealtime()
        if (accepted == null) {
            val moving = reportedSpeedMps != null && reportedSpeedMps >= resumeSpeedThreshold && accuracyMeters <= 30f
            if (moving) lastMovementRealtimeMs = nowRt
            _state.update {
                it.copy(
                    gpsStatus = signal,
                    lastAccuracyMeters = accuracyMeters,
                    currentBearingDeg = if (reportedBearingDeg != null && accuracyMeters <= 25f) {
                        GeoMath.normalizeAngle(reportedBearingDeg)
                    } else {
                        it.currentBearingDeg
                    },
                    hasBearing = it.hasBearing || (reportedBearingDeg != null && accuracyMeters <= 25f),
                )
            }
            return
        }

        pendingNewSegment = false
        lastMovementRealtimeMs = nowRt
        _state.update { s ->
            s.copy(
                points = s.points + accepted,
                distanceMeters = accepted.distanceFromStartMeters,
                currentSpeedMps = accepted.speedMps,
                maxSpeedMps = max(s.maxSpeedMps, accepted.speedMps),
                currentBearingDeg = accepted.bearingDeg,
                hasBearing = true,
                lastAccuracyMeters = accuracyMeters,
                gpsStatus = signal,
                errorMessage = null,
            )
        }
        checkVoiceMilestones()
    }

    private fun onStepDetected() {
        val current = _state.value
        if (current.status != TrackingStatus.RECORDING || current.isDemo) return
        val nowRt = SystemClock.elapsedRealtime()
        val settings = settingsProvider()
        val stride = (if (current.mode == ActivityMode.RUN) settings.runStrideMeters else settings.walkStrideMeters).toDouble()
        val dtSec = if (lastStepRealtimeMs > 0L) ((nowRt - lastStepRealtimeMs) / 1000.0).coerceIn(0.25, 4.0) else 0.7
        lastStepRealtimeMs = nowRt

        if (!current.isIndoor) {
            _state.update { it.copy(steps = it.steps + 1) }
            return
        }

        val headingRad = Math.toRadians(liveCompassHeadingDeg.toDouble())
        indoorEastMeters += sin(headingRad) * stride
        indoorNorthMeters += cos(headingRad) * stride
        indoorStepsSinceLastPoint++
        val newDist = current.distanceMeters + stride
        val instantSpeed = (stride / dtSec).toFloat().coerceIn(0.3f, 7.5f)
        val smoothedSpeed = if (current.currentSpeedMps <= 0.1f) {
            instantSpeed
        } else {
            current.currentSpeedMps * 0.65f + instantSpeed * 0.35f
        }

        val newPoints = if (indoorStepsSinceLastPoint >= 2) {
            indoorStepsSinceLastPoint = 0
            val ll = GeoMath.offsetLatLon(INDOOR_ORIGIN_LAT, INDOOR_ORIGIN_LON, indoorEastMeters, indoorNorthMeters)
            current.points + TrackPoint(
                latitude = ll.first,
                longitude = ll.second,
                timestampMs = System.currentTimeMillis(),
                speedMps = smoothedSpeed,
                bearingDeg = liveCompassHeadingDeg,
                accuracyMeters = 3f,
                distanceFromStartMeters = newDist,
                segmentIndex = currentSegmentIndex,
            )
        } else {
            current.points
        }

        lastMovementRealtimeMs = nowRt
        _state.update { s ->
            s.copy(
                points = newPoints,
                distanceMeters = newDist,
                steps = s.steps + 1,
                currentSpeedMps = smoothedSpeed,
                maxSpeedMps = max(s.maxSpeedMps, smoothedSpeed),
                currentBearingDeg = liveCompassHeadingDeg,
                hasBearing = true,
            )
        }
        checkVoiceMilestones()
    }

    private fun onCompassHeading(deg: Float) {
        liveCompassHeadingDeg = deg
        hasCompassHeading = true
        val current = _state.value
        if (current.isIndoor || (current.status == TrackingStatus.RECORDING && current.currentSpeedMps < 0.8f)) {
            _state.update { it.copy(currentBearingDeg = deg, hasBearing = true) }
        }
    }

    fun buildDraftSession(
        style: PathStyle,
        renderOptions: PathRenderOptions,
        notes: String = "",
        mood: ActivityMood? = null,
        weather: WeatherTag? = null,
    ): RunSession {
        val current = _state.value
        val finalElapsed = if (current.status == TrackingStatus.RECORDING && !current.isDemo) {
            accumulatedElapsedMs + (SystemClock.elapsedRealtime() - resumedRealtimeMs)
        } else {
            current.elapsedMs
        }
        val startedAt = if (current.startedAtMs > 0L) current.startedAtMs else System.currentTimeMillis()
        val avgSpeed = if (finalElapsed >= 1_000L && current.distanceMeters > 0.0) {
            (current.distanceMeters / (finalElapsed / 1000.0)).toFloat()
        } else {
            0f
        }
        val resolvedMode = if (current.isAutoDetected) {
            AutoDetectLogic.resolveModeForAutoSession(current.mode, avgSpeed, current.distanceMeters)
        } else {
            current.mode
        }
        val settings = settingsProvider()
        val stride = if (resolvedMode == ActivityMode.RUN) settings.runStrideMeters else settings.walkStrideMeters
        val resolvedSteps = if (current.steps > 0) {
            current.steps
        } else if (current.distanceMeters >= 15.0) {
            (current.distanceMeters / stride).roundToInt()
        } else {
            0
        }
        return RunSession(
            id = UUID.randomUUID().toString(),
            title = Formatters.defaultSessionTitle(resolvedMode, startedAt, current.isDemo),
            mode = resolvedMode,
            startedAtMs = startedAt,
            endedAtMs = startedAt + finalElapsed,
            durationMs = finalElapsed,
            distanceMeters = current.distanceMeters,
            avgSpeedMps = avgSpeed,
            maxSpeedMps = current.maxSpeedMps,
            points = current.points,
            style = style,
            isDemo = current.isDemo,
            isIndoor = current.isIndoor,
            isAutoDetected = current.isAutoDetected,
            steps = resolvedSteps,
            calories = GeoMath.estimateCalories(current.distanceMeters, resolvedMode, settings.weightKg),
            notes = notes,
            mood = mood,
            weather = weather,
            pins = current.pins,
            renderOptions = renderOptions,
        )
    }

    fun announceFinished() {
        announceIfEnabled(VoiceEvent.FINISHED)
    }

    fun resetToIdle() {
        val mode = _state.value.mode
        val isIndoor = _state.value.isIndoor
        val ghost = Triple(_state.value.ghostSessionId, _state.value.ghostTitle, _state.value.ghostPoints)
        val plan = _state.value.workoutPlan
        stopJobs()
        filter.reset()
        resetWorkoutCueTracking()
        accumulatedElapsedMs = 0L
        currentSegmentIndex = 0
        pendingNewSegment = false
        lastAutoPauseAnchorLat = null
        lastAutoPauseAnchorLon = null
        _state.value = TrackingState(
            mode = mode,
            isIndoor = isIndoor,
            gpsStatus = if (isIndoor) GpsSignalStatus.INDOOR else GpsSignalStatus.WAITING,
            ghostSessionId = ghost.first,
            ghostTitle = ghost.second,
            ghostPoints = ghost.third,
            workoutPlan = plan,
        )
        StrvaaQuickTileService.requestUpdate(appContext)
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                val elapsed = accumulatedElapsedMs + (now - resumedRealtimeMs)
                _state.update { s ->
                    val avgSpd = if (elapsed >= 1_000L && s.distanceMeters > 0.0) {
                        (s.distanceMeters / (elapsed / 1000.0)).toFloat()
                    } else {
                        0f
                    }
                    val eval = WorkoutCoachLogic.evaluate(
                        plan = s.workoutPlan,
                        distanceMeters = s.distanceMeters,
                        elapsedMs = elapsed,
                        currentSpeedMps = s.currentSpeedMps,
                        avgSpeedMps = avgSpd,
                        unit = unitProvider(),
                    )
                    s.copy(elapsedMs = elapsed, workoutStatus = eval)
                }

                val s = _state.value
                val settings = settingsProvider()
                if (settings.autoPauseEnabled &&
                    !s.isDemo &&
                    !s.isIndoor &&
                    s.status == TrackingStatus.RECORDING &&
                    s.points.size >= 2 &&
                    elapsed >= 10_000L &&
                    now - lastMovementRealtimeMs >= AUTO_PAUSE_IDLE_MS
                ) {
                    pause(isAuto = true)
                    break
                }
                checkVoiceMilestones()
                checkWorkoutPlanCues()
                delay(500.milliseconds)
            }
        }
    }

    private fun checkWorkoutPlanCues() {
        val s = _state.value
        if (s.status != TrackingStatus.RECORDING || s.isDemo || s.isAutoDetected) return
        val status = s.workoutStatus ?: return
        val plan = status.plan

        when (plan.type) {
            WorkoutPlanType.NONE -> Unit

            WorkoutPlanType.DISTANCE_GOAL -> {
                if (!announcedGoalHalfway && status.progressFraction >= 0.5f && !status.isComplete) {
                    announcedGoalHalfway = true
                    voiceCoach.speak("Halfway to your distance goal.")
                }
                if (!announcedGoalComplete && status.isComplete) {
                    announcedGoalComplete = true
                    voiceCoach.speak("Distance goal reached. Great work.")
                }
            }

            WorkoutPlanType.PACE_TARGET -> {
                val delta = status.paceDeltaSec ?: return
                val tol = plan.paceToleranceSec
                if (s.elapsedMs >= 20_000L && s.elapsedMs - lastPaceCueElapsedMs >= 45_000L) {
                    if (delta > tol) {
                        lastPaceCueElapsedMs = s.elapsedMs
                        voiceCoach.speak("Speed up slightly to reach target pace.")
                    } else if (delta < -tol) {
                        lastPaceCueElapsedMs = s.elapsedMs
                        voiceCoach.speak("Ease off slightly, ahead of target pace.")
                    }
                }
            }

            WorkoutPlanType.INTERVALS -> {
                val phase = status.intervalPhase ?: return
                val key = "${phase.name}_${status.currentRound}"
                if (key != lastAnnouncedIntervalKey) {
                    lastAnnouncedIntervalKey = key
                    val spoken = when (phase) {
                        IntervalPhase.RUN -> "Run now. Round ${status.currentRound} of ${plan.intervalRounds}."
                        IntervalPhase.WALK -> "Walk now to recover."
                        IntervalPhase.COMPLETE -> "All intervals complete."
                    }
                    voiceCoach.speak(spoken)
                }
            }
        }
    }

    private fun checkVoiceMilestones() {
        val s = _state.value
        if (s.status != TrackingStatus.RECORDING || s.isDemo) return
        val interval = settingsProvider().voiceCueInterval
        when (interval) {
            VoiceCueInterval.OFF -> Unit
            VoiceCueInterval.EVERY_UNIT -> {
                val unitMeters = if (unitProvider() == DistanceUnit.KM) GeoMath.METERS_PER_KM else GeoMath.METERS_PER_MILE
                val reached = (s.distanceMeters / unitMeters).toInt()
                if (reached > lastAnnouncedUnit && reached >= 1) {
                    lastAnnouncedUnit = reached
                    announceIfEnabled(VoiceEvent.MILESTONE)
                }
            }
            VoiceCueInterval.EVERY_5_MIN -> {
                val reached = (s.elapsedMs / 300_000L).toInt()
                if (reached > lastAnnounced5Min && reached >= 1) {
                    lastAnnounced5Min = reached
                    announceIfEnabled(VoiceEvent.MILESTONE)
                }
            }
        }
    }

    private fun announceIfEnabled(event: VoiceEvent) {
        if (settingsProvider().voiceCueInterval == VoiceCueInterval.OFF) return
        val s = _state.value
        if (s.isDemo || s.isAutoDetected) return
        voiceCoach.announce(
            event = event,
            mode = s.mode,
            distanceMeters = s.distanceMeters,
            elapsedMs = s.elapsedMs,
            avgSpeedMps = s.avgSpeedMps,
            unit = unitProvider(),
        )
    }

    private fun canReadSteps(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED
    }

    private fun stopJobs() {
        timerJob?.cancel()
        timerJob = null
        demoJob?.cancel()
        demoJob = null
        countdownJob?.cancel()
        countdownJob = null
        stepAndCompass.stop()
    }

    companion object {
        private const val AUTO_PAUSE_IDLE_MS = 8_000L
        private const val INDOOR_ORIGIN_LAT = 0.0
        private const val INDOOR_ORIGIN_LON = 0.0
    }
}
