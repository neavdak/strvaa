package com.example.strvaa.data

import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.GpsPowerMode
import com.example.strvaa.model.PathRenderOptions
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.PrivacyZone
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.StrokeWeightOption
import com.example.strvaa.model.TrackingSettings
import com.example.strvaa.model.VoiceCueInterval
import com.example.strvaa.model.WeeklyGoal
import com.example.strvaa.tracking.DailyStepState
import org.json.JSONArray
import org.json.JSONObject

data class BackupBundle(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val unit: DistanceUnit = DistanceUnit.KM,
    val preferredStyle: PathStyle = PathStyle.TRAIL,
    val renderOptions: PathRenderOptions = PathRenderOptions(),
    val settings: TrackingSettings = TrackingSettings(),
    val weeklyGoal: WeeklyGoal = WeeklyGoal(),
    val dailyStepGoal: Int = DailyStepState.DEFAULT_DAILY_GOAL,
    val stepsByDay: Map<Long, Int> = emptyMap(),
    val sessions: List<RunSession> = emptyList(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class RestoreSummary(
    val restoredSessions: Int,
    val totalSessionsInBackup: Int,
    val restoredStepDays: Int,
)

/**
 * Pure JSON serializer/deserializer for one-tap offline Strvaa backup & restore.
 */
object BackupManager {

    fun encode(bundle: BackupBundle): String {
        val root = JSONObject().apply {
            put("app", "Strvaa")
            put("schemaVersion", bundle.schemaVersion)
            put("exportedAtMs", bundle.exportedAtMs)
            put("unit", bundle.unit.name)
            put("preferredStyle", bundle.preferredStyle.name)

            put(
                "renderOptions",
                JSONObject().apply {
                    put("stroke", bundle.renderOptions.strokeWeight.name)
                    put("arrows", bundle.renderOptions.showArrows)
                    put("grid", bundle.renderOptions.showGrid)
                    put("milestones", bundle.renderOptions.showMilestones)
                    put("pins", bundle.renderOptions.showPins)
                    put("title", bundle.renderOptions.showTitleOnPoster)
                    put("stepsOnPoster", bundle.renderOptions.showStepsOnPoster)
                    put("map", bundle.renderOptions.showStreetMap)
                },
            )

            put(
                "settings",
                JSONObject().apply {
                    put("autoPauseEnabled", bundle.settings.autoPauseEnabled)
                    put("voiceCueInterval", bundle.settings.voiceCueInterval.name)
                    put("countdownEnabled", bundle.settings.countdownEnabled)
                    put("keepScreenOn", bundle.settings.keepScreenOn)
                    put("weightKg", bundle.settings.weightKg.toDouble())
                    put("walkStrideMeters", bundle.settings.walkStrideMeters.toDouble())
                    put("runStrideMeters", bundle.settings.runStrideMeters.toDouble())
                    put("autoDetectEnabled", bundle.settings.autoDetectEnabled)
                    put("autoDetectMinDurationMin", bundle.settings.autoDetectMinDurationMin)
                    put("autoDetectMinDistanceMeters", bundle.settings.autoDetectMinDistanceMeters)
                    put("autoDetectStopAfterMin", bundle.settings.autoDetectStopAfterMin)
                    put("gpsPowerMode", bundle.settings.gpsPowerMode.name)
                    put(
                        "privacyZone",
                        JSONObject().apply {
                            put("enabled", bundle.settings.privacyZone.enabled)
                            put("latitude", bundle.settings.privacyZone.latitude)
                            put("longitude", bundle.settings.privacyZone.longitude)
                            put("radiusMeters", bundle.settings.privacyZone.radiusMeters)
                        },
                    )
                },
            )

            put(
                "weeklyGoal",
                JSONObject().apply {
                    put("distanceMeters", bundle.weeklyGoal.distanceMeters)
                    put("sessionsCount", bundle.weeklyGoal.sessionsCount)
                },
            )

            val stepsObj = JSONObject()
            for ((dayKey, steps) in bundle.stepsByDay) {
                if (steps > 0) stepsObj.put(dayKey.toString(), steps)
            }
            put(
                "dailySteps",
                JSONObject().apply {
                    put("dailyGoal", bundle.dailyStepGoal)
                    put("stepsByDay", stepsObj)
                },
            )

            val sessionsArray = JSONArray()
            for (session in bundle.sessions) {
                sessionsArray.put(RunRepository.sessionToJson(session))
            }
            put("sessions", sessionsArray)
        }
        return root.toString(2)
    }

    fun decode(rawJson: String): BackupBundle {
        val root = JSONObject(rawJson)
        val unitName = root.optString("unit", DistanceUnit.KM.name)
        val styleName = root.optString("preferredStyle", PathStyle.TRAIL.name)

        val ro = root.optJSONObject("renderOptions")
        val renderOptions = if (ro != null) {
            val stroke = ro.optString("stroke", StrokeWeightOption.MEDIUM.name)
            PathRenderOptions(
                strokeWeight = StrokeWeightOption.entries.firstOrNull { it.name == stroke } ?: StrokeWeightOption.MEDIUM,
                showArrows = ro.optBoolean("arrows", true),
                showGrid = ro.optBoolean("grid", true),
                showMilestones = ro.optBoolean("milestones", true),
                showPins = ro.optBoolean("pins", true),
                showTitleOnPoster = ro.optBoolean("title", true),
                showStepsOnPoster = ro.optBoolean("stepsOnPoster", false),
                showStreetMap = ro.optBoolean("map", false),
            )
        } else {
            PathRenderOptions()
        }

        val st = root.optJSONObject("settings")
        val settings = if (st != null) {
            val voice = st.optString("voiceCueInterval", VoiceCueInterval.OFF.name)
            val gps = st.optString("gpsPowerMode", GpsPowerMode.HIGH_ACCURACY.name)
            val pz = st.optJSONObject("privacyZone")
            TrackingSettings(
                autoPauseEnabled = st.optBoolean("autoPauseEnabled", true),
                voiceCueInterval = VoiceCueInterval.entries.firstOrNull { it.name == voice } ?: VoiceCueInterval.OFF,
                countdownEnabled = st.optBoolean("countdownEnabled", true),
                keepScreenOn = st.optBoolean("keepScreenOn", false),
                weightKg = st.optDouble("weightKg", 70.0).toFloat().coerceIn(30f, 200f),
                walkStrideMeters = st.optDouble("walkStrideMeters", 0.74).toFloat().coerceIn(0.4f, 1.3f),
                runStrideMeters = st.optDouble("runStrideMeters", 1.08).toFloat().coerceIn(0.6f, 2.0f),
                autoDetectEnabled = st.optBoolean("autoDetectEnabled", false),
                autoDetectMinDurationMin = st.optInt("autoDetectMinDurationMin", 3).coerceIn(1, 30),
                autoDetectMinDistanceMeters = st.optInt("autoDetectMinDistanceMeters", 150).coerceIn(25, 2_000),
                autoDetectStopAfterMin = st.optInt("autoDetectStopAfterMin", 4).coerceIn(1, 30),
                gpsPowerMode = GpsPowerMode.entries.firstOrNull { it.name == gps } ?: GpsPowerMode.HIGH_ACCURACY,
                privacyZone = if (pz != null) {
                    PrivacyZone(
                        enabled = pz.optBoolean("enabled", false),
                        latitude = pz.optDouble("latitude", 0.0),
                        longitude = pz.optDouble("longitude", 0.0),
                        radiusMeters = pz.optInt("radiusMeters", 200).coerceIn(50, 1_000),
                    )
                } else {
                    PrivacyZone()
                },
            )
        } else {
            TrackingSettings()
        }

        val wg = root.optJSONObject("weeklyGoal")
        val weeklyGoal = if (wg != null) {
            WeeklyGoal(
                distanceMeters = wg.optDouble("distanceMeters", 15_000.0).coerceIn(1_000.0, 200_000.0),
                sessionsCount = wg.optInt("sessionsCount", 3).coerceIn(1, 21),
            )
        } else {
            WeeklyGoal()
        }

        val ds = root.optJSONObject("dailySteps")
        val dailyGoal = (ds?.optInt("dailyGoal", DailyStepState.DEFAULT_DAILY_GOAL)
            ?: DailyStepState.DEFAULT_DAILY_GOAL).coerceIn(1_000, 50_000)
        val stepsMap = LinkedHashMap<Long, Int>()
        val stepsObj = ds?.optJSONObject("stepsByDay")
        if (stepsObj != null) {
            val keys = stepsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val day = k.toLongOrNull() ?: continue
                val count = stepsObj.optInt(k, 0).coerceAtLeast(0)
                if (count > 0) stepsMap[day] = count
            }
        }

        val sessionsArray = root.optJSONArray("sessions") ?: JSONArray()
        val sessions = ArrayList<RunSession>(sessionsArray.length())
        for (i in 0 until sessionsArray.length()) {
            val item = sessionsArray.optJSONObject(i) ?: continue
            runCatching { RunRepository.jsonToSession(item) }.getOrNull()?.let { sessions.add(it) }
        }

        return BackupBundle(
            schemaVersion = root.optInt("schemaVersion", BackupBundle.CURRENT_SCHEMA_VERSION),
            exportedAtMs = root.optLong("exportedAtMs", System.currentTimeMillis()),
            unit = DistanceUnit.entries.firstOrNull { it.name == unitName } ?: DistanceUnit.KM,
            preferredStyle = PathStyle.entries.firstOrNull { it.name == styleName } ?: PathStyle.TRAIL,
            renderOptions = renderOptions,
            settings = settings,
            weeklyGoal = weeklyGoal,
            dailyStepGoal = dailyGoal,
            stepsByDay = stepsMap,
            sessions = sessions,
        )
    }

    fun buildFromLiveState(
        repository: RunRepository,
        dailyStepState: DailyStepState,
    ): BackupBundle {
        val steps = LinkedHashMap<Long, Int>(dailyStepState.historyByDay)
        if (dailyStepState.dayKey >= 0L && dailyStepState.todaySteps > 0) {
            steps[dailyStepState.dayKey] = dailyStepState.todaySteps
        }
        return BackupBundle(
            unit = repository.unit.value,
            preferredStyle = repository.preferredStyle.value,
            renderOptions = repository.renderOptions.value,
            settings = repository.settings.value,
            weeklyGoal = repository.weeklyGoal.value,
            dailyStepGoal = dailyStepState.dailyGoal,
            stepsByDay = steps,
            sessions = repository.sessions.value,
        )
    }
}
