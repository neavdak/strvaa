package com.example.strvaa.tracking

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.DailyStepDay
import com.example.strvaa.model.DailyStepHistorySummary
import com.example.strvaa.model.RunSession
import com.example.strvaa.widget.StrvaaWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds

data class DailyStepState(
    val dayKey: Long = -1L,
    val todaySteps: Int = 0,
    val dailyGoal: Int = DEFAULT_DAILY_GOAL,
    val historyByDay: Map<Long, Int> = emptyMap(),
    val halfHourBucketsByDay: Map<Long, Map<Int, Int>> = emptyMap(),
    val lastUpdatedMs: Long = 0L,
    val hasSensor: Boolean = false,
    val isPermissionGranted: Boolean = false,
) {
    companion object {
        const val DEFAULT_DAILY_GOAL = 8_000
    }
}

data class DailyStepUpdate(
    val dayKey: Long,
    val lastRawCounter: Float,
    val todaySteps: Int,
    val historyByDay: Map<Long, Int>,
    val deltaSteps: Int = 0,
)

object DailyStepMath {
    const val MAX_HISTORY_DAYS = 400L
    const val MAX_BUCKET_HISTORY_DAYS = 90L
    const val HALF_HOUR_SLOTS = 48

    fun halfHourSlot(epochMs: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = epochMs }
        val hour = c.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
        val minute = c.get(Calendar.MINUTE).coerceIn(0, 59)
        return (hour * 2 + minute / 30).coerceIn(0, HALF_HOUR_SLOTS - 1)
    }

    /**
     * Inverse of [GeoMath.localDayKey]: converts a local civil day key back to a local midnight [Calendar].
     */
    fun dayKeyToCalendar(dayKey: Long): Calendar {
        val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = dayKey * 86_400_000L
        }
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, utc.get(Calendar.YEAR))
            set(Calendar.MONTH, utc.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    /**
     * Distributes [totalSteps] recorded over `[startMs, endMs]` proportionally across all
     * overlapping 30-minute local slots, keyed by `(dayKey, slotIndex 0..47)`.
     */
    fun distributeIntervalToHalfHourSlots(
        startMs: Long,
        endMs: Long,
        totalSteps: Int,
    ): Map<Long, Map<Int, Int>> {
        if (totalSteps <= 0) return emptyMap()
        val safeEnd = max(endMs, startMs)
        val totalDur = safeEnd - startMs
        if (totalDur < 1_000L) {
            val dKey = GeoMath.localDayKey(startMs)
            val slot = halfHourSlot(startMs)
            return mapOf(dKey to mapOf(slot to totalSteps))
        }

        // Collect overlapping half-hour segments
        data class Slice(val dayKey: Long, val slot: Int, val overlapMs: Long)
        val slices = ArrayList<Slice>(4)
        val cal = Calendar.getInstance().apply {
            timeInMillis = startMs
            set(Calendar.MINUTE, if (get(Calendar.MINUTE) < 30) 0 else 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        var guard = 0
        while (cal.timeInMillis < safeEnd && guard < 200) {
            val sliceStart = cal.timeInMillis
            cal.add(Calendar.MINUTE, 30)
            val sliceEnd = cal.timeInMillis
            val overlapStart = max(startMs, sliceStart)
            val overlapEnd = minOf(safeEnd, sliceEnd)
            val overlap = overlapEnd - overlapStart
            if (overlap > 0L) {
                slices.add(
                    Slice(
                        dayKey = GeoMath.localDayKey(sliceStart),
                        slot = halfHourSlot(sliceStart),
                        overlapMs = overlap,
                    )
                )
            }
            guard++
        }

        if (slices.isEmpty()) {
            val dKey = GeoMath.localDayKey(startMs)
            val slot = halfHourSlot(startMs)
            return mapOf(dKey to mapOf(slot to totalSteps))
        }

        val overlapSum = slices.sumOf { it.overlapMs }.coerceAtLeast(1L)
        val out = LinkedHashMap<Long, MutableMap<Int, Int>>()
        var assigned = 0
        for (i in slices.indices) {
            val s = slices[i]
            val count = if (i == slices.lastIndex) {
                (totalSteps - assigned).coerceAtLeast(0)
            } else {
                ((totalSteps.toDouble() * s.overlapMs) / overlapSum).toInt().coerceAtLeast(0)
            }
            assigned += count
            if (count > 0) {
                val dayMap = out.getOrPut(s.dayKey) { LinkedHashMap() }
                dayMap[s.slot] = (dayMap[s.slot] ?: 0) + count
            }
        }
        return out
    }

    fun estimateStepDistanceMeters(steps: Int, walkStrideMeters: Float = 0.74f): Double {
        if (steps <= 0) return 0.0
        return steps.toDouble() * walkStrideMeters.coerceIn(0.45f, 1.30f).toDouble()
    }

    fun estimateStepCalories(steps: Int, weightKg: Float = 70f): Int {
        if (steps <= 0) return 0
        // ~0.037–0.042 kcal/step at 70kg (~290 kcal for 7,663 steps, matching Samsung Health)
        return ((steps.toDouble() * 0.00054) * weightKg.coerceIn(30f, 200f).toDouble()).toInt()
    }

    fun pruneHalfHourBuckets(
        buckets: Map<Long, Map<Int, Int>>,
        todayKey: Long,
    ): Map<Long, Map<Int, Int>> {
        val cutoff = todayKey - MAX_BUCKET_HISTORY_DAYS
        return buckets.filterKeys { it in cutoff..todayKey }
    }

    /**
     * Updates daily step totals from a cumulative hardware [Sensor.TYPE_STEP_COUNTER] reading.
     * Handles first-ever reading, same-day increments, mid-day reboots (counter reset),
     * next-day rollover, and multi-day gaps without over-counting old steps.
     */
    fun applyReading(
        savedDayKey: Long,
        savedLastRaw: Float,
        savedTodaySteps: Int,
        savedHistory: Map<Long, Int>,
        sensorValue: Float,
        todayKey: Long,
    ): DailyStepUpdate {
        if (sensorValue.isNaN() || sensorValue.isInfinite() || sensorValue < 0f) {
            return DailyStepUpdate(savedDayKey, savedLastRaw, savedTodaySteps.coerceAtLeast(0), savedHistory)
        }

        val currentSafe = savedTodaySteps.coerceAtLeast(0)

        // First-ever reading: establish baseline at 0 so prior days since reboot aren't dumped into today.
        if (savedDayKey < 0L || savedLastRaw < 0f) {
            return DailyStepUpdate(
                dayKey = todayKey,
                lastRawCounter = sensorValue,
                todaySteps = currentSafe,
                historyByDay = pruneHistory(savedHistory, todayKey),
            )
        }

        // Same calendar day
        if (savedDayKey == todayKey) {
            val delta = if (sensorValue >= savedLastRaw) {
                (sensorValue - savedLastRaw).toInt()
            } else {
                // Device rebooted mid-day; counter restarted from 0.
                sensorValue.toInt()
            }.coerceAtLeast(0)
            return DailyStepUpdate(
                dayKey = todayKey,
                lastRawCounter = sensorValue,
                todaySteps = currentSafe + delta,
                historyByDay = pruneHistory(savedHistory, todayKey),
                deltaSteps = delta,
            )
        }

        // Clock moved backwards manually: keep today's count, re-anchor baseline.
        if (todayKey < savedDayKey) {
            return DailyStepUpdate(
                dayKey = todayKey,
                lastRawCounter = sensorValue,
                todaySteps = currentSafe,
                historyByDay = pruneHistory(savedHistory, todayKey),
                deltaSteps = 0,
            )
        }

        // Day rolled forward: archive previous day's total.
        val updatedHistory = savedHistory.toMutableMap()
        if (currentSafe > 0) {
            updatedHistory[savedDayKey] = currentSafe
        }

        val newToday = if (todayKey == savedDayKey + 1L) {
            // Adjacent day: keep steps accumulated since the last snapshot (e.g. morning walk before opening app).
            val delta = if (sensorValue >= savedLastRaw) {
                (sensorValue - savedLastRaw).toInt()
            } else {
                sensorValue.toInt()
            }
            delta.coerceAtLeast(0)
        } else {
            // Multi-day gap: re-anchor cleanly at 0 so multiple missed days aren't credited to today.
            0
        }

        return DailyStepUpdate(
            dayKey = todayKey,
            lastRawCounter = sensorValue,
            todaySteps = newToday,
            historyByDay = pruneHistory(updatedHistory, todayKey),
            deltaSteps = newToday,
        )
    }

    fun effectiveTodaySteps(
        sensorTodaySteps: Int,
        sessions: List<RunSession>,
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        val todayKey = GeoMath.localDayKey(nowMs)
        val recordedToday = sessions
            .filter { !it.isDemo && GeoMath.localDayKey(it.startedAtMs) == todayKey }
            .sumOf { it.steps.coerceAtLeast(0) }
        return max(sensorTodaySteps.coerceAtLeast(0), recordedToday)
    }

    /**
     * Builds a 7-day or 30-day step history chart summary combining hardware daily totals
     * with recorded workout steps, plus current goal streak, daily average, and best day.
     */
    fun buildHistorySummary(
        state: DailyStepState,
        sessions: List<RunSession>,
        daysCount: Int = 7,
        nowMs: Long = System.currentTimeMillis(),
    ): DailyStepHistorySummary {
        val count = daysCount.coerceIn(7, 30)
        val todayKey = GeoMath.localDayKey(nowMs)
        val goal = state.dailyGoal.coerceAtLeast(1_000)

        val sessionStepsByDay = HashMap<Long, Int>()
        for (s in sessions) {
            if (s.isDemo || s.steps <= 0) continue
            val k = GeoMath.localDayKey(s.startedAtMs)
            sessionStepsByDay[k] = (sessionStepsByDay[k] ?: 0) + s.steps
        }

        fun stepsForDay(dayKey: Long): Int {
            val fromSensor = if (dayKey == todayKey) {
                if (state.dayKey == todayKey) state.todaySteps else 0
            } else {
                state.historyByDay[dayKey] ?: 0
            }
            val fromSessions = sessionStepsByDay[dayKey] ?: 0
            return max(fromSensor.coerceAtLeast(0), fromSessions.coerceAtLeast(0))
        }

        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val dayNameFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val dayNumFmt = SimpleDateFormat("d", Locale.getDefault())
        val days = ArrayList<DailyStepDay>(count)
        for (offset in (count - 1) downTo 0) {
            val dKey = todayKey - offset.toLong()
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val label = if (count <= 7) {
                dayNameFmt.format(c.time).take(1)
            } else {
                dayNumFmt.format(c.time)
            }
            days.add(
                DailyStepDay(
                    dayKey = dKey,
                    shortLabel = label,
                    steps = stepsForDay(dKey),
                    goal = goal,
                    isToday = offset == 0,
                )
            )
        }

        // Current goal streak: count consecutive days meeting the goal ending today (or yesterday if today isn't done yet).
        var streak = 0
        var cursor = if (stepsForDay(todayKey) >= goal) todayKey else todayKey - 1L
        var guard = 0
        while (guard < 90 && stepsForDay(cursor) >= goal) {
            streak++
            cursor--
            guard++
        }

        val total = days.sumOf { it.steps }
        val nonZeroDays = days.count { it.steps > 0 }.coerceAtLeast(1)
        val avg = total / nonZeroDays
        val best = days.maxOfOrNull { it.steps } ?: 0

        return DailyStepHistorySummary(
            days = days,
            currentGoalStreakDays = streak,
            averageSteps = avg,
            bestSteps = best,
            totalSteps = total,
        )
    }

    private fun pruneHistory(history: Map<Long, Int>, todayKey: Long): Map<Long, Int> {
        val cutoff = todayKey - MAX_HISTORY_DAYS
        return history.filterKeys { it in cutoff until todayKey }
    }
}

/**
 * Tracks all-day steps using Android's low-power hardware-buffered [Sensor.TYPE_STEP_COUNTER],
 * persisting daily baselines in SharedPreferences without running a permanent foreground service.
 */
class DailyStepTracker(context: Context) {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val stepCounter: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val _state = MutableStateFlow(loadPersistedState())
    val state: StateFlow<DailyStepState> = _state.asStateFlow()

    private var isListening = false
    private var lastWidgetNotifiedSteps = -1

    private val liveListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val raw = event.values.firstOrNull() ?: return
            recordRawReading(raw)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun hasPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun refreshState() {
        val updated = loadPersistedState()
        _state.value = updated
    }

    fun startListening() {
        refreshState()
        val sensor = stepCounter ?: return
        if (!hasPermission()) return
        synchronized(lock) {
            if (isListening) return
            isListening = sensorManager.registerListener(
                liveListener,
                sensor,
                SensorManager.SENSOR_DELAY_UI,
            )
            lastWidgetNotifiedSteps = _state.value.todaySteps
        }
    }

    fun stopListening() {
        var shouldRefreshWidget = false
        synchronized(lock) {
            if (!isListening) return
            sensorManager.unregisterListener(liveListener)
            isListening = false
            val current = _state.value.todaySteps
            if (current != lastWidgetNotifiedSteps) {
                lastWidgetNotifiedSteps = current
                shouldRefreshWidget = true
            }
        }
        if (shouldRefreshWidget) {
            notifyWidget()
        }
    }

    fun setDailyGoal(goal: Int) {
        val clamped = goal.coerceIn(1_000, 50_000)
        synchronized(lock) {
            prefs.edit { putInt(KEY_DAILY_GOAL, clamped) }
            _state.value = _state.value.copy(dailyGoal = clamped)
        }
        notifyWidget()
    }

    /**
     * Merges external daily step totals (from offline backup restore or Health Connect)
     * and optional 30-minute bucket distributions using max(existing, incoming) per day/slot
     * so local counts are never downgraded.
     */
    fun mergeExternalSteps(
        stepsByDay: Map<Long, Int>,
        goalOverride: Int? = null,
        bucketsByDay: Map<Long, Map<Int, Int>> = emptyMap(),
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val todayKey = GeoMath.localDayKey(nowMs)
        synchronized(lock) {
            val savedDay = prefs.getLong(KEY_DAY_KEY, -1L)
            val savedToday = if (savedDay == todayKey) prefs.getInt(KEY_TODAY_STEPS, 0) else 0
            val mergedHistory = readHistory().toMutableMap()
            var mergedToday = savedToday

            for ((dayKey, steps) in stepsByDay) {
                val safe = steps.coerceAtLeast(0)
                if (safe <= 0) continue
                if (dayKey == todayKey) {
                    mergedToday = max(mergedToday, safe)
                } else if (dayKey in (todayKey - DailyStepMath.MAX_HISTORY_DAYS) until todayKey) {
                    mergedHistory[dayKey] = max(mergedHistory[dayKey] ?: 0, safe)
                }
            }

            val mergedBuckets = readBuckets().mapValues { it.value.toMutableMap() }.toMutableMap()
            for ((dayKey, incomingSlots) in bucketsByDay) {
                if (dayKey !in (todayKey - DailyStepMath.MAX_BUCKET_HISTORY_DAYS)..todayKey) continue
                val existing = mergedBuckets.getOrPut(dayKey) { LinkedHashMap() }
                for ((slot, count) in incomingSlots) {
                    if (slot !in 0 until DailyStepMath.HALF_HOUR_SLOTS || count <= 0) continue
                    existing[slot] = max(existing[slot] ?: 0, count)
                }
            }
            val prunedBuckets = DailyStepMath.pruneHalfHourBuckets(mergedBuckets, todayKey)

            val finalGoal = (goalOverride ?: prefs.getInt(KEY_DAILY_GOAL, DailyStepState.DEFAULT_DAILY_GOAL))
                .coerceIn(1_000, 50_000)

            prefs.edit {
                putLong(KEY_DAY_KEY, todayKey)
                putInt(KEY_TODAY_STEPS, mergedToday)
                putInt(KEY_DAILY_GOAL, finalGoal)
                putLong(KEY_LAST_UPDATED_MS, nowMs)
                putString(KEY_HISTORY, writeHistory(mergedHistory))
                putString(KEY_BUCKETS, writeBuckets(prunedBuckets))
            }
            _state.value = DailyStepState(
                dayKey = todayKey,
                todaySteps = mergedToday,
                dailyGoal = finalGoal,
                historyByDay = mergedHistory,
                halfHourBucketsByDay = prunedBuckets,
                lastUpdatedMs = nowMs,
                hasSensor = stepCounter != null,
                isPermissionGranted = hasPermission(),
            )
        }
        notifyWidget()
    }

    /**
     * Requests a single cached reading from [Sensor.TYPE_STEP_COUNTER] (used when the home screen
     * widget refreshes in the background). Returns the updated [DailyStepState] safely even if the
     * sensor is absent, permission is denied, or no event arrives within [timeoutMs].
     */
    suspend fun sampleOnce(timeoutMs: Long = 600L): DailyStepState {
        refreshState()
        val sensor = stepCounter ?: return _state.value
        if (!hasPermission()) return _state.value

        withTimeoutOrNull(timeoutMs.milliseconds) {
            suspendCancellableCoroutine<Unit> { cont ->
                val done = AtomicBoolean(false)
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val raw = event.values.firstOrNull()
                        if (done.compareAndSet(false, true)) {
                            sensorManager.unregisterListener(this)
                            if (raw != null) recordRawReading(raw)
                            cont.resume(Unit)
                        }
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                val registered = sensorManager.registerListener(
                    listener,
                    sensor,
                    SensorManager.SENSOR_DELAY_NORMAL,
                )
                if (!registered && done.compareAndSet(false, true)) {
                    cont.resume(Unit)
                    return@suspendCancellableCoroutine
                }
                cont.invokeOnCancellation {
                    if (done.compareAndSet(false, true)) {
                        sensorManager.unregisterListener(listener)
                    }
                }
            }
        }
        return _state.value
    }

    private fun recordRawReading(rawCounter: Float) {
        val nowMs = System.currentTimeMillis()
        val todayKey = GeoMath.localDayKey(nowMs)
        val currentSlot = DailyStepMath.halfHourSlot(nowMs)
        synchronized(lock) {
            val savedDay = prefs.getLong(KEY_DAY_KEY, -1L)
            val savedRaw = prefs.getFloat(KEY_LAST_RAW, -1f)
            val savedSteps = prefs.getInt(KEY_TODAY_STEPS, 0)
            val savedHistory = readHistory()
            val update = DailyStepMath.applyReading(
                savedDayKey = savedDay,
                savedLastRaw = savedRaw,
                savedTodaySteps = savedSteps,
                savedHistory = savedHistory,
                sensorValue = rawCounter,
                todayKey = todayKey,
            )
            val buckets = readBuckets().mapValues { it.value.toMutableMap() }.toMutableMap()
            if (update.deltaSteps > 0) {
                val daySlots = buckets.getOrPut(update.dayKey) { LinkedHashMap() }
                daySlots[currentSlot] = (daySlots[currentSlot] ?: 0) + update.deltaSteps
            }
            val prunedBuckets = DailyStepMath.pruneHalfHourBuckets(buckets, update.dayKey)
            val updatedAt = if (update.deltaSteps > 0 || prefs.getLong(KEY_LAST_UPDATED_MS, 0L) == 0L) {
                nowMs
            } else {
                prefs.getLong(KEY_LAST_UPDATED_MS, nowMs)
            }
            prefs.edit {
                putLong(KEY_DAY_KEY, update.dayKey)
                putFloat(KEY_LAST_RAW, update.lastRawCounter)
                putInt(KEY_TODAY_STEPS, update.todaySteps)
                putLong(KEY_LAST_UPDATED_MS, updatedAt)
                putString(KEY_HISTORY, writeHistory(update.historyByDay))
                putString(KEY_BUCKETS, writeBuckets(prunedBuckets))
            }
            _state.value = DailyStepState(
                dayKey = update.dayKey,
                todaySteps = update.todaySteps,
                dailyGoal = prefs.getInt(KEY_DAILY_GOAL, DailyStepState.DEFAULT_DAILY_GOAL),
                historyByDay = update.historyByDay,
                halfHourBucketsByDay = prunedBuckets,
                lastUpdatedMs = updatedAt,
                hasSensor = stepCounter != null,
                isPermissionGranted = hasPermission(),
            )
        }
    }

    private fun loadPersistedState(): DailyStepState {
        val todayKey = GeoMath.localDayKey(System.currentTimeMillis())
        synchronized(lock) {
            val savedDay = prefs.getLong(KEY_DAY_KEY, -1L)
            val savedSteps = prefs.getInt(KEY_TODAY_STEPS, 0)
            val history = readHistory()
            val buckets = readBuckets()
            val displaySteps = if (savedDay == todayKey) savedSteps.coerceAtLeast(0) else 0
            return DailyStepState(
                dayKey = if (savedDay == todayKey) savedDay else todayKey,
                todaySteps = displaySteps,
                dailyGoal = prefs.getInt(KEY_DAILY_GOAL, DailyStepState.DEFAULT_DAILY_GOAL),
                historyByDay = history,
                halfHourBucketsByDay = buckets,
                lastUpdatedMs = prefs.getLong(KEY_LAST_UPDATED_MS, 0L),
                hasSensor = stepCounter != null,
                isPermissionGranted = hasPermission(),
            )
        }
    }

    private fun readHistory(): Map<Long, Int> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<Long, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val day = k.toLongOrNull() ?: continue
                map[day] = obj.optInt(k, 0).coerceAtLeast(0)
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun writeHistory(history: Map<Long, Int>): String {
        val obj = JSONObject()
        for (entry in history.entries) {
            obj.put(entry.key.toString(), entry.value)
        }
        return obj.toString()
    }

    private fun readBuckets(): Map<Long, Map<Int, Int>> {
        val raw = prefs.getString(KEY_BUCKETS, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = LinkedHashMap<Long, Map<Int, Int>>()
            val dayKeys = root.keys()
            while (dayKeys.hasNext()) {
                val dkStr = dayKeys.next()
                val dk = dkStr.toLongOrNull() ?: continue
                val dayObj = root.optJSONObject(dkStr) ?: continue
                val slotMap = LinkedHashMap<Int, Int>()
                val slotKeys = dayObj.keys()
                while (slotKeys.hasNext()) {
                    val sk = slotKeys.next()
                    val slot = sk.toIntOrNull() ?: continue
                    val count = dayObj.optInt(sk, 0)
                    if (slot in 0 until DailyStepMath.HALF_HOUR_SLOTS && count > 0) {
                        slotMap[slot] = count
                    }
                }
                if (slotMap.isNotEmpty()) {
                    result[dk] = slotMap
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun writeBuckets(buckets: Map<Long, Map<Int, Int>>): String {
        val root = JSONObject()
        for ((dayKey, slots) in buckets) {
            if (slots.isEmpty()) continue
            val dayObj = JSONObject()
            for ((slot, count) in slots) {
                if (slot in 0 until DailyStepMath.HALF_HOUR_SLOTS && count > 0) {
                    dayObj.put(slot.toString(), count)
                }
            }
            if (dayObj.length() > 0) {
                root.put(dayKey.toString(), dayObj)
            }
        }
        return root.toString()
    }

    private fun notifyWidget() {
        scope.launch {
            runCatching { StrvaaWidgetUpdater.refresh(appContext) }
        }
    }

    companion object {
        private const val PREFS_NAME = "strvaa_daily_steps"
        private const val KEY_DAY_KEY = "day_key"
        private const val KEY_LAST_RAW = "last_raw_counter"
        private const val KEY_TODAY_STEPS = "today_steps"
        private const val KEY_DAILY_GOAL = "daily_step_goal"
        private const val KEY_HISTORY = "history_json"
        private const val KEY_BUCKETS = "half_hour_buckets_json"
        private const val KEY_LAST_UPDATED_MS = "last_updated_ms"
    }
}
