package com.example.strvaa.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.ActivityMood
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.GpsPowerMode
import com.example.strvaa.model.PathRenderOptions
import com.example.strvaa.model.PathStyle
import com.example.strvaa.model.PinType
import com.example.strvaa.model.PrivacyZone
import com.example.strvaa.model.RoutePin
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.StrokeWeightOption
import com.example.strvaa.model.TrackPoint
import com.example.strvaa.model.TrackingSettings
import com.example.strvaa.model.VoiceCueInterval
import com.example.strvaa.model.WeatherTag
import com.example.strvaa.model.WeeklyGoal
import com.example.strvaa.widget.StrvaaWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class RunRepository(context: Context) {

    private val appContext = context.applicationContext
    private val runsDir: File = File(appContext.filesDir, "runs").apply { mkdirs() }
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("strvaa_prefs", Context.MODE_PRIVATE)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sessions = MutableStateFlow<List<RunSession>>(emptyList())
    val sessions: StateFlow<List<RunSession>> = _sessions.asStateFlow()

    private val _unit = MutableStateFlow(readUnit())
    val unit: StateFlow<DistanceUnit> = _unit.asStateFlow()

    private val _preferredStyle = MutableStateFlow(readStyle())
    val preferredStyle: StateFlow<PathStyle> = _preferredStyle.asStateFlow()

    private val _renderOptions = MutableStateFlow(readRenderOptions())
    val renderOptions: StateFlow<PathRenderOptions> = _renderOptions.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<TrackingSettings> = _settings.asStateFlow()

    private val _weeklyGoal = MutableStateFlow(readWeeklyGoal())
    val weeklyGoal: StateFlow<WeeklyGoal> = _weeklyGoal.asStateFlow()

    init {
        ioScope.launch {
            _sessions.value = loadAllSessionsSync()
        }
    }

    fun loadAllSessionsSync(): List<RunSession> {
        val files = runsDir.listFiles { file ->
            file.isFile && file.name.endsWith(".json")
        } ?: return emptyList()

        return files.mapNotNull { file ->
            runCatching {
                JSONObject(file.readText(Charsets.UTF_8)).toRunSession()
            }.getOrNull()
        }.sortedByDescending { it.startedAtMs }
    }

    fun toggleUnit() {
        val next = if (_unit.value == DistanceUnit.KM) DistanceUnit.MI else DistanceUnit.KM
        setUnit(next)
    }

    fun setUnit(unit: DistanceUnit) {
        _unit.value = unit
        prefs.edit { putString(KEY_UNIT, unit.name) }
        notifyWidget()
    }

    fun setPreferredStyle(style: PathStyle) {
        _preferredStyle.value = style
        prefs.edit { putString(KEY_STYLE, style.name) }
    }

    fun updateRenderOptions(options: PathRenderOptions) {
        _renderOptions.value = options
        prefs.edit {
            putString(KEY_STROKE, options.strokeWeight.name)
            putBoolean(KEY_ARROWS, options.showArrows)
            putBoolean(KEY_GRID, options.showGrid)
            putBoolean(KEY_MILESTONES, options.showMilestones)
            putBoolean(KEY_PINS, options.showPins)
            putBoolean(KEY_POSTER_TITLE, options.showTitleOnPoster)
            putBoolean(KEY_POSTER_STEPS, options.showStepsOnPoster)
            putBoolean(KEY_STREET_MAP, options.showStreetMap)
        }
    }

    fun updateSettings(settings: TrackingSettings) {
        _settings.value = settings
        prefs.edit {
            putBoolean(KEY_AUTO_PAUSE, settings.autoPauseEnabled)
            putString(KEY_VOICE, settings.voiceCueInterval.name)
            putBoolean(KEY_COUNTDOWN, settings.countdownEnabled)
            putBoolean(KEY_KEEP_SCREEN, settings.keepScreenOn)
            putFloat(KEY_WEIGHT, settings.weightKg)
            putFloat(KEY_WALK_STRIDE, settings.walkStrideMeters)
            putFloat(KEY_RUN_STRIDE, settings.runStrideMeters)
            putBoolean(KEY_AUTO_DETECT, settings.autoDetectEnabled)
            putInt(KEY_AUTO_DETECT_MIN_MIN, settings.autoDetectMinDurationMin.coerceIn(1, 30))
            putInt(KEY_AUTO_DETECT_MIN_DIST, settings.autoDetectMinDistanceMeters.coerceIn(25, 2_000))
            putInt(KEY_AUTO_DETECT_STOP_MIN, settings.autoDetectStopAfterMin.coerceIn(1, 30))
            putString(KEY_GPS_POWER, settings.gpsPowerMode.name)
            putBoolean(KEY_PRIVACY_ENABLED, settings.privacyZone.enabled)
            putString(KEY_PRIVACY_LAT, settings.privacyZone.latitude.toString())
            putString(KEY_PRIVACY_LON, settings.privacyZone.longitude.toString())
            putInt(KEY_PRIVACY_RADIUS, settings.privacyZone.radiusMeters.coerceIn(50, 1_000))
        }
    }

    fun updateWeeklyGoal(goal: WeeklyGoal) {
        _weeklyGoal.value = goal
        prefs.edit {
            putFloat(KEY_GOAL_DIST, goal.distanceMeters.toFloat())
            putInt(KEY_GOAL_SESSIONS, goal.sessionsCount)
        }
        notifyWidget()
    }

    suspend fun saveSession(session: RunSession) {
        withContext(Dispatchers.IO) {
            writeSessionAtomic(session)
        }
        _sessions.update { current ->
            (current.filterNot { it.id == session.id } + session)
                .sortedByDescending { it.startedAtMs }
        }
        notifyWidget()
    }

    fun saveSessionAsync(session: RunSession, onSaved: (() -> Unit)? = null) {
        ioScope.launch {
            saveSession(session)
            onSaved?.invoke()
        }
    }

    suspend fun updateTitle(id: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        val existing = _sessions.value.firstOrNull { it.id == id } ?: return
        saveSession(existing.copy(title = trimmed))
    }

    suspend fun updateStyle(id: String, style: PathStyle) {
        val existing = _sessions.value.firstOrNull { it.id == id } ?: return
        saveSession(existing.copy(style = style))
    }

    suspend fun updateSessionRenderOptions(id: String, options: PathRenderOptions) {
        val existing = _sessions.value.firstOrNull { it.id == id } ?: return
        saveSession(existing.copy(renderOptions = options))
    }

    suspend fun updateMetadata(id: String, notes: String, mood: ActivityMood?, weather: WeatherTag?) {
        val existing = _sessions.value.firstOrNull { it.id == id } ?: return
        saveSession(existing.copy(notes = notes.trim(), mood = mood, weather = weather))
    }

    suspend fun deletePin(sessionId: String, pinId: String) {
        val existing = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        saveSession(existing.copy(pins = existing.pins.filterNot { it.id == pinId }))
    }

    suspend fun deleteSession(id: String) {
        withContext(Dispatchers.IO) {
            sessionFile(id).delete()
        }
        _sessions.update { current -> current.filterNot { it.id == id } }
        notifyWidget()
    }

    suspend fun importSessionsBatch(incoming: List<RunSession>): Int {
        if (incoming.isEmpty()) return 0
        var added = 0
        val existingIds = _sessions.value.map { it.id }.toHashSet()
        withContext(Dispatchers.IO) {
            for (s in incoming) {
                writeSessionAtomic(s)
                if (existingIds.add(s.id)) added++
            }
        }
        _sessions.update { current ->
            val byId = LinkedHashMap<String, RunSession>()
            for (s in current) byId[s.id] = s
            for (s in incoming) byId[s.id] = s
            byId.values.sortedByDescending { it.startedAtMs }
        }
        notifyWidget()
        return added
    }

    private fun notifyWidget() {
        ioScope.launch {
            runCatching { StrvaaWidgetUpdater.refresh(appContext) }
        }
    }

    private fun readUnit(): DistanceUnit {
        val raw = prefs.getString(KEY_UNIT, DistanceUnit.KM.name)
        return DistanceUnit.entries.firstOrNull { it.name == raw } ?: DistanceUnit.KM
    }

    private fun readStyle(): PathStyle {
        val raw = prefs.getString(KEY_STYLE, PathStyle.TRAIL.name)
        return PathStyle.entries.firstOrNull { it.name == raw } ?: PathStyle.TRAIL
    }

    private fun readRenderOptions(): PathRenderOptions {
        val strokeName = prefs.getString(KEY_STROKE, StrokeWeightOption.MEDIUM.name)
        return PathRenderOptions(
            strokeWeight = StrokeWeightOption.entries.firstOrNull { it.name == strokeName } ?: StrokeWeightOption.MEDIUM,
            showArrows = prefs.getBoolean(KEY_ARROWS, true),
            showGrid = prefs.getBoolean(KEY_GRID, true),
            showMilestones = prefs.getBoolean(KEY_MILESTONES, true),
            showPins = prefs.getBoolean(KEY_PINS, true),
            showTitleOnPoster = prefs.getBoolean(KEY_POSTER_TITLE, true),
            showStepsOnPoster = prefs.getBoolean(KEY_POSTER_STEPS, false),
            showStreetMap = prefs.getBoolean(KEY_STREET_MAP, false),
        )
    }

    private fun readSettings(): TrackingSettings {
        val voiceName = prefs.getString(KEY_VOICE, VoiceCueInterval.OFF.name)
        val gpsName = prefs.getString(KEY_GPS_POWER, GpsPowerMode.HIGH_ACCURACY.name)
        val privLat = prefs.getString(KEY_PRIVACY_LAT, "0.0")?.toDoubleOrNull() ?: 0.0
        val privLon = prefs.getString(KEY_PRIVACY_LON, "0.0")?.toDoubleOrNull() ?: 0.0
        return TrackingSettings(
            autoPauseEnabled = prefs.getBoolean(KEY_AUTO_PAUSE, true),
            voiceCueInterval = VoiceCueInterval.entries.firstOrNull { it.name == voiceName } ?: VoiceCueInterval.OFF,
            countdownEnabled = prefs.getBoolean(KEY_COUNTDOWN, true),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN, false),
            weightKg = prefs.getFloat(KEY_WEIGHT, 70f).coerceIn(30f, 200f),
            walkStrideMeters = prefs.getFloat(KEY_WALK_STRIDE, 0.74f).coerceIn(0.4f, 1.3f),
            runStrideMeters = prefs.getFloat(KEY_RUN_STRIDE, 1.08f).coerceIn(0.6f, 2.0f),
            autoDetectEnabled = prefs.getBoolean(KEY_AUTO_DETECT, false),
            autoDetectMinDurationMin = prefs.getInt(KEY_AUTO_DETECT_MIN_MIN, 3).coerceIn(1, 30),
            autoDetectMinDistanceMeters = prefs.getInt(KEY_AUTO_DETECT_MIN_DIST, 150).coerceIn(25, 2_000),
            autoDetectStopAfterMin = prefs.getInt(KEY_AUTO_DETECT_STOP_MIN, 4).coerceIn(1, 30),
            gpsPowerMode = GpsPowerMode.entries.firstOrNull { it.name == gpsName } ?: GpsPowerMode.HIGH_ACCURACY,
            privacyZone = PrivacyZone(
                enabled = prefs.getBoolean(KEY_PRIVACY_ENABLED, false),
                latitude = privLat,
                longitude = privLon,
                radiusMeters = prefs.getInt(KEY_PRIVACY_RADIUS, 200).coerceIn(50, 1_000),
            ),
        )
    }

    private fun readWeeklyGoal(): WeeklyGoal {
        return WeeklyGoal(
            distanceMeters = prefs.getFloat(KEY_GOAL_DIST, 15_000f).toDouble().coerceIn(1_000.0, 200_000.0),
            sessionsCount = prefs.getInt(KEY_GOAL_SESSIONS, 3).coerceIn(1, 21),
        )
    }

    private fun sessionFile(id: String): File {
        val safeId = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(runsDir, "$safeId.json")
    }

    private fun writeSessionAtomic(session: RunSession) {
        if (!runsDir.exists()) runsDir.mkdirs()
        val target = sessionFile(session.id)
        val tmp = File(runsDir, "${target.name}.tmp")
        tmp.writeText(sessionToJson(session).toString(), Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun RunSession.toJson(): JSONObject = sessionToJson(this)

    private fun JSONObject.toRunSession(): RunSession = jsonToSession(this)

    companion object {
        fun sessionToJson(session: RunSession): JSONObject = with(session) {
            val pointsArray = JSONArray()
            for (pt in points) {
                pointsArray.put(
                    JSONObject().apply {
                        put("lat", pt.latitude)
                        put("lon", pt.longitude)
                        put("t", pt.timestampMs)
                        put("spd", pt.speedMps.toDouble())
                        put("brg", pt.bearingDeg.toDouble())
                        put("acc", pt.accuracyMeters.toDouble())
                        put("alt", pt.altitudeMeters)
                        put("dist", pt.distanceFromStartMeters)
                        put("seg", pt.segmentIndex)
                    }
                )
            }
            val pinsArray = JSONArray()
            for (pin in pins) {
                pinsArray.put(
                    JSONObject().apply {
                        put("id", pin.id)
                        put("label", pin.label)
                        put("type", pin.type.name)
                        put("lat", pin.latitude)
                        put("lon", pin.longitude)
                        put("t", pin.timestampMs)
                        put("dist", pin.distanceFromStartMeters)
                    }
                )
            }
            val opts = JSONObject().apply {
                put("stroke", renderOptions.strokeWeight.name)
                put("arrows", renderOptions.showArrows)
                put("grid", renderOptions.showGrid)
                put("milestones", renderOptions.showMilestones)
                put("pins", renderOptions.showPins)
                put("title", renderOptions.showTitleOnPoster)
                put("stepsOnPoster", renderOptions.showStepsOnPoster)
                put("map", renderOptions.showStreetMap)
            }
            JSONObject().apply {
                put("id", id)
                put("title", title)
                put("mode", mode.name)
                put("startedAtMs", startedAtMs)
                put("endedAtMs", endedAtMs)
                put("durationMs", durationMs)
                put("distanceMeters", distanceMeters)
                put("avgSpeedMps", avgSpeedMps.toDouble())
                put("maxSpeedMps", maxSpeedMps.toDouble())
                put("style", style.name)
                put("isDemo", isDemo)
                put("isIndoor", isIndoor)
                put("isAutoDetected", isAutoDetected)
                put("steps", steps)
                put("calories", calories)
                put("notes", notes)
                mood?.let { put("mood", it.name) }
                weather?.let { put("weather", it.name) }
                put("pins", pinsArray)
                put("renderOptions", opts)
                put("points", pointsArray)
            }
        }

        fun jsonToSession(obj: JSONObject): RunSession {
            val pointsArray = obj.optJSONArray("points") ?: JSONArray()
            val points = ArrayList<TrackPoint>(pointsArray.length())
            for (i in 0 until pointsArray.length()) {
                val p = pointsArray.getJSONObject(i)
                points.add(
                    TrackPoint(
                        latitude = p.getDouble("lat"),
                        longitude = p.getDouble("lon"),
                        timestampMs = p.getLong("t"),
                        speedMps = p.optDouble("spd", 0.0).toFloat(),
                        bearingDeg = p.optDouble("brg", 0.0).toFloat(),
                        accuracyMeters = p.optDouble("acc", 0.0).toFloat(),
                        altitudeMeters = p.optDouble("alt", 0.0),
                        distanceFromStartMeters = p.optDouble("dist", 0.0),
                        segmentIndex = p.optInt("seg", 0),
                    )
                )
            }
            val pinsArray = obj.optJSONArray("pins") ?: JSONArray()
            val pins = ArrayList<RoutePin>(pinsArray.length())
            for (i in 0 until pinsArray.length()) {
                val p = pinsArray.getJSONObject(i)
                val typeName = p.optString("type", PinType.CHECKPOINT.name)
                pins.add(
                    RoutePin(
                        id = p.getString("id"),
                        label = p.optString("label", "Pin"),
                        type = PinType.entries.firstOrNull { it.name == typeName } ?: PinType.CHECKPOINT,
                        latitude = p.getDouble("lat"),
                        longitude = p.getDouble("lon"),
                        timestampMs = p.optLong("t", 0L),
                        distanceFromStartMeters = p.optDouble("dist", 0.0),
                    )
                )
            }
            val optsObj = obj.optJSONObject("renderOptions")
            val renderOpts = if (optsObj != null) {
                val strokeName = optsObj.optString("stroke", StrokeWeightOption.MEDIUM.name)
                PathRenderOptions(
                    strokeWeight = StrokeWeightOption.entries.firstOrNull { it.name == strokeName } ?: StrokeWeightOption.MEDIUM,
                    showArrows = optsObj.optBoolean("arrows", true),
                    showGrid = optsObj.optBoolean("grid", true),
                    showMilestones = optsObj.optBoolean("milestones", true),
                    showPins = optsObj.optBoolean("pins", true),
                    showTitleOnPoster = optsObj.optBoolean("title", true),
                    showStepsOnPoster = optsObj.optBoolean("stepsOnPoster", false),
                    showStreetMap = optsObj.optBoolean("map", false),
                )
            } else {
                PathRenderOptions()
            }

            val modeName = obj.optString("mode", ActivityMode.RUN.name)
            val styleName = obj.optString("style", PathStyle.TRAIL.name)
            val moodName = obj.optString("mood", "")
            val weatherName = obj.optString("weather", "")
            return RunSession(
                id = obj.getString("id"),
                title = obj.getString("title"),
                mode = ActivityMode.entries.firstOrNull { it.name == modeName } ?: ActivityMode.RUN,
                startedAtMs = obj.getLong("startedAtMs"),
                endedAtMs = obj.optLong("endedAtMs", obj.getLong("startedAtMs") + obj.getLong("durationMs")),
                durationMs = obj.getLong("durationMs"),
                distanceMeters = obj.getDouble("distanceMeters"),
                avgSpeedMps = obj.optDouble("avgSpeedMps", 0.0).toFloat(),
                maxSpeedMps = obj.optDouble("maxSpeedMps", 0.0).toFloat(),
                points = points,
                style = PathStyle.entries.firstOrNull { it.name == styleName } ?: PathStyle.TRAIL,
                isDemo = obj.optBoolean("isDemo", false),
                isIndoor = obj.optBoolean("isIndoor", false),
                isAutoDetected = obj.optBoolean("isAutoDetected", false),
                steps = obj.optInt("steps", 0),
                calories = obj.optInt("calories", 0),
                notes = obj.optString("notes", ""),
                mood = ActivityMood.entries.firstOrNull { it.name == moodName },
                weather = WeatherTag.entries.firstOrNull { it.name == weatherName },
                pins = pins,
                renderOptions = renderOpts,
            )
        }

        private const val KEY_UNIT = "distance_unit"
        private const val KEY_STYLE = "preferred_style"
        private const val KEY_STROKE = "render_stroke"
        private const val KEY_ARROWS = "render_arrows"
        private const val KEY_GRID = "render_grid"
        private const val KEY_MILESTONES = "render_milestones"
        private const val KEY_PINS = "render_pins"
        private const val KEY_POSTER_TITLE = "render_poster_title"
        private const val KEY_POSTER_STEPS = "render_poster_steps"
        private const val KEY_STREET_MAP = "render_street_map"
        private const val KEY_AUTO_PAUSE = "setting_auto_pause"
        private const val KEY_VOICE = "setting_voice"
        private const val KEY_COUNTDOWN = "setting_countdown"
        private const val KEY_KEEP_SCREEN = "setting_keep_screen"
        private const val KEY_WEIGHT = "setting_weight_kg"
        private const val KEY_WALK_STRIDE = "setting_walk_stride"
        private const val KEY_RUN_STRIDE = "setting_run_stride"
        private const val KEY_AUTO_DETECT = "setting_auto_detect"
        private const val KEY_AUTO_DETECT_MIN_MIN = "setting_auto_detect_min_min"
        private const val KEY_AUTO_DETECT_MIN_DIST = "setting_auto_detect_min_dist"
        private const val KEY_AUTO_DETECT_STOP_MIN = "setting_auto_detect_stop_min"
        private const val KEY_GPS_POWER = "setting_gps_power_mode"
        private const val KEY_PRIVACY_ENABLED = "setting_privacy_enabled"
        private const val KEY_PRIVACY_LAT = "setting_privacy_lat"
        private const val KEY_PRIVACY_LON = "setting_privacy_lon"
        private const val KEY_PRIVACY_RADIUS = "setting_privacy_radius"
        private const val KEY_GOAL_DIST = "goal_distance_meters"
        private const val KEY_GOAL_SESSIONS = "goal_sessions_count"
    }
}
