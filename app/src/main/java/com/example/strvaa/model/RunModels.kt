package com.example.strvaa.model

enum class ActivityMode(val label: String) {
    RUN("Run"),
    WALK("Walk"),
}

enum class PathStyle(val label: String, val subtitle: String) {
    TRAIL("Trail", "Glowing gradient"),
    PACE("Pace", "Speed zones"),
    BLUEPRINT("Blueprint", "Drafting grid"),
    POSTER("Poster", "Minimal print"),
    NEON("Neon", "Electric night"),
    FOREST("Forest", "Topo woodland"),
    SUNSET("Sunset", "Dusk gradient"),
    INK("Ink", "Monochrome art"),
}

enum class StrokeWeightOption(val label: String, val multiplier: Float) {
    THIN("Thin", 0.68f),
    MEDIUM("Medium", 1.0f),
    BOLD("Bold", 1.48f),
}

data class PathRenderOptions(
    val strokeWeight: StrokeWeightOption = StrokeWeightOption.MEDIUM,
    val showArrows: Boolean = true,
    val showGrid: Boolean = true,
    val showMilestones: Boolean = true,
    val showPins: Boolean = true,
    val showTitleOnPoster: Boolean = true,
    val showStepsOnPoster: Boolean = false,
    val showStreetMap: Boolean = false,
)

enum class PosterFormat(val label: String, val ratioLabel: String, val width: Int, val height: Int, val transparent: Boolean = false) {
    PORTRAIT("Portrait", "4:5", 1080, 1350),
    SQUARE("Square", "1:1", 1080, 1080),
    STORY("Story", "9:16", 1080, 1920),
    TRANSPARENT("Overlay", "PNG", 1080, 1080, transparent = true),
}

enum class DistanceUnit(val shortLabel: String, val speedLabel: String, val paceLabel: String) {
    KM("km", "km/h", "/km"),
    MI("mi", "mph", "/mi"),
}

enum class PaceZone(val label: String) {
    EASY("Easy"),
    STEADY("Steady"),
    BRISK("Brisk"),
    FAST("Fast"),
}

enum class PinType(val label: String, val shortTag: String) {
    CHECKPOINT("Checkpoint", "★"),
    WATER("Water", "💧"),
    VIEW("Viewpoint", "▲"),
    REST("Rest", "●"),
    HILL("Hill", "⛰"),
    NOTE("Note", "◆"),
}

data class RoutePin(
    val id: String,
    val label: String,
    val type: PinType,
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val distanceFromStartMeters: Double,
)

enum class ActivityMood(val label: String, val badge: String) {
    GREAT("Great", "⚡"),
    GOOD("Good", "✓"),
    OKAY("Okay", "•"),
    TOUGH("Tough", "▲"),
}

enum class WeatherTag(val label: String) {
    SUNNY("Sunny"),
    CLOUDY("Cloudy"),
    RAINY("Rainy"),
    WINDY("Windy"),
    COOL("Cool"),
    HOT("Hot"),
}

enum class VoiceCueInterval(val label: String) {
    OFF("Off"),
    EVERY_UNIT("Every km / mi"),
    EVERY_5_MIN("Every 5 min"),
}

enum class GpsPowerMode(
    val label: String,
    val subtitle: String,
    val intervalMs: Long,
    val minIntervalMs: Long,
    val minDistanceMeters: Float,
) {
    HIGH_ACCURACY("High Accuracy", "1.5 s · Crisp route art", 1_500L, 1_000L, 1.5f),
    BALANCED("Balanced", "3 s · Everyday battery", 3_000L, 2_000L, 3.0f),
    LONG_HIKE("Long Hike", "8 s · Multi-hour battery saver", 8_000L, 5_000L, 6.0f),
}

data class PrivacyZone(
    val enabled: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMeters: Int = 200,
) {
    val hasHomeAnchor: Boolean
        get() = latitude != 0.0 || longitude != 0.0
}

enum class WorkoutPlanType(val label: String) {
    NONE("Free"),
    DISTANCE_GOAL("Distance"),
    PACE_TARGET("Pace"),
    INTERVALS("Intervals"),
}

data class WorkoutPlan(
    val type: WorkoutPlanType = WorkoutPlanType.NONE,
    val targetDistanceMeters: Double = 5_000.0,
    val targetPaceSecPerUnit: Int = 360,
    val paceToleranceSec: Int = 20,
    val runIntervalSec: Int = 120,
    val walkIntervalSec: Int = 60,
    val intervalRounds: Int = 6,
) {
    val isActivePlan: Boolean
        get() = type != WorkoutPlanType.NONE
}

enum class IntervalPhase(val label: String) {
    RUN("Run"),
    WALK("Walk"),
    COMPLETE("Done"),
}

data class ActiveWorkoutStatus(
    val plan: WorkoutPlan,
    val progressFraction: Float = 0f,
    val headline: String = "",
    val detail: String = "",
    val intervalPhase: IntervalPhase? = null,
    val intervalRemainingSec: Int = 0,
    val currentRound: Int = 1,
    val paceDeltaSec: Int? = null,
    val isComplete: Boolean = false,
)

enum class CollagePeriod(val label: String) {
    THIS_MONTH("This Month"),
    LAST_30_DAYS("Last 30 Days"),
    THIS_YEAR("This Year"),
    ALL_TIME("All Time"),
}

enum class CollageLayout(val label: String) {
    GRID("Grid"),
    LAYERED("Layered"),
}

data class DailyStepDay(
    val dayKey: Long,
    val shortLabel: String,
    val steps: Int,
    val goal: Int,
    val isToday: Boolean,
)

data class DailyStepHistorySummary(
    val days: List<DailyStepDay>,
    val currentGoalStreakDays: Int,
    val averageSteps: Int,
    val bestSteps: Int,
    val totalSteps: Int,
)

data class TrackingSettings(
    val autoPauseEnabled: Boolean = true,
    val voiceCueInterval: VoiceCueInterval = VoiceCueInterval.OFF,
    val countdownEnabled: Boolean = true,
    val keepScreenOn: Boolean = false,
    val weightKg: Float = 70f,
    val walkStrideMeters: Float = 0.74f,
    val runStrideMeters: Float = 1.08f,
    val autoDetectEnabled: Boolean = false,
    val autoDetectMinDurationMin: Int = 3,
    val autoDetectMinDistanceMeters: Int = 150,
    val autoDetectStopAfterMin: Int = 4,
    val gpsPowerMode: GpsPowerMode = GpsPowerMode.HIGH_ACCURACY,
    val privacyZone: PrivacyZone = PrivacyZone(),
)

data class WeeklyGoal(
    val distanceMeters: Double = 15_000.0,
    val sessionsCount: Int = 3,
)

enum class RouteShape(val label: String, val description: String) {
    LOOP("Loop", "Finished close to where you started"),
    OUT_AND_BACK("Out & back", "Retraced your path back to the start"),
    POINT_TO_POINT("One-way", "Ended away from your starting point"),
    SHORT("Short trace", "Keep moving to reveal your route shape"),
}

enum class TrackingStatus {
    IDLE,
    RECORDING,
    PAUSED,
}

enum class GpsSignalStatus(val label: String) {
    WAITING("Searching GPS"),
    WEAK("Weak GPS"),
    GOOD("GPS Locked"),
    NO_PERMISSION("Location off"),
    DEMO("Demo mode"),
    INDOOR("Indoor · Steps"),
}

data class TrackPoint(
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val speedMps: Float = 0f,
    val bearingDeg: Float = 0f,
    val accuracyMeters: Float = 0f,
    val altitudeMeters: Double = 0.0,
    val distanceFromStartMeters: Double = 0.0,
    val segmentIndex: Int = 0,
)

data class LocalPoint(
    val xMeters: Double,
    val yMeters: Double,
)

data class RunSession(
    val id: String,
    val title: String,
    val mode: ActivityMode,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val durationMs: Long,
    val distanceMeters: Double,
    val avgSpeedMps: Float,
    val maxSpeedMps: Float,
    val points: List<TrackPoint>,
    val style: PathStyle = PathStyle.TRAIL,
    val isDemo: Boolean = false,
    val isIndoor: Boolean = false,
    val isAutoDetected: Boolean = false,
    val steps: Int = 0,
    val calories: Int = 0,
    val notes: String = "",
    val mood: ActivityMood? = null,
    val weather: WeatherTag? = null,
    val pins: List<RoutePin> = emptyList(),
    val renderOptions: PathRenderOptions = PathRenderOptions(),
) {
    val cadenceSpm: Int
        get() = if (steps > 0 && durationMs >= 5_000L) {
            ((steps * 60_000.0) / durationMs).toInt()
        } else {
            0
        }
}

data class ZoneBreakdown(
    val easy: Float = 0f,
    val steady: Float = 0f,
    val brisk: Float = 0f,
    val fast: Float = 0f,
) {
    fun fractionFor(zone: PaceZone): Float = when (zone) {
        PaceZone.EASY -> easy
        PaceZone.STEADY -> steady
        PaceZone.BRISK -> brisk
        PaceZone.FAST -> fast
    }
}

data class RouteInsights(
    val shape: RouteShape,
    val maxDisplacementMeters: Double,
    val maxDisplacementBearingDeg: Float,
    val endToStartMeters: Double,
    val netBearingDeg: Float,
    val dominantHeadingDeg: Float,
    val turnCount: Int,
    val zoneBreakdown: ZoneBreakdown,
)

data class SplitRecord(
    val index: Int,
    val distanceMeters: Double,
    val durationMs: Long,
    val avgSpeedMps: Float,
    val elevationDeltaMeters: Double,
    val isPartial: Boolean,
    val isFastest: Boolean,
)

data class ElevationSummary(
    val hasData: Boolean,
    val gainMeters: Double,
    val lossMeters: Double,
    val minMeters: Double,
    val maxMeters: Double,
    val smoothedProfile: List<Float>,
)

data class RecordEntry(
    val sessionId: String,
    val sessionTitle: String,
    val value: Double,
)

data class PersonalRecords(
    val longestDistance: RecordEntry? = null,
    val fastestAvgSpeed: RecordEntry? = null,
    val fastest1KmMs: RecordEntry? = null,
    val fastest5KmMs: RecordEntry? = null,
    val mostSteps: RecordEntry? = null,
    val totalCalories: Int = 0,
    val includesDemoOnly: Boolean = false,
)

data class DayActivity(
    val dayKey: Long,
    val label: String,
    val distanceMeters: Double,
    val sessionCount: Int,
    val isToday: Boolean,
)

data class StreakSummary(
    val currentStreakDays: Int,
    val bestStreakDays: Int,
    val weeklyDistanceMeters: Double,
    val weeklySessionsCount: Int,
    val calendarDays: List<DayActivity>,
)

enum class VoiceEvent {
    STARTED,
    PAUSED,
    AUTO_PAUSED,
    RESUMED,
    MILESTONE,
    FINISHED,
}

data class TrackingState(
    val status: TrackingStatus = TrackingStatus.IDLE,
    val mode: ActivityMode = ActivityMode.RUN,
    val isIndoor: Boolean = false,
    val isAutoPaused: Boolean = false,
    val isPocketLocked: Boolean = false,
    val countdownSeconds: Int? = null,
    val points: List<TrackPoint> = emptyList(),
    val pins: List<RoutePin> = emptyList(),
    val ghostSessionId: String? = null,
    val ghostTitle: String? = null,
    val ghostPoints: List<TrackPoint> = emptyList(),
    val elapsedMs: Long = 0L,
    val distanceMeters: Double = 0.0,
    val steps: Int = 0,
    val currentSpeedMps: Float = 0f,
    val maxSpeedMps: Float = 0f,
    val currentBearingDeg: Float = 0f,
    val hasBearing: Boolean = false,
    val lastAccuracyMeters: Float? = null,
    val gpsStatus: GpsSignalStatus = GpsSignalStatus.WAITING,
    val startedAtMs: Long = 0L,
    val isDemo: Boolean = false,
    val isAutoDetected: Boolean = false,
    val workoutPlan: WorkoutPlan = WorkoutPlan(),
    val workoutStatus: ActiveWorkoutStatus? = null,
    val errorMessage: String? = null,
) {
    val avgSpeedMps: Float
        get() = if (elapsedMs >= 1_000L && distanceMeters > 0.0) {
            (distanceMeters / (elapsedMs / 1000.0)).toFloat()
        } else {
            0f
        }

    val cadenceSpm: Int
        get() = if (steps > 0 && elapsedMs >= 5_000L) {
            ((steps * 60_000.0) / elapsedMs).toInt()
        } else {
            0
        }

    val isActive: Boolean
        get() = status != TrackingStatus.IDLE
}
