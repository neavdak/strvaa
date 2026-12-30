package com.example.strvaa.tracking

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Length
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.RunSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneOffset

enum class HealthConnectAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE,
}

data class HealthConnectUiState(
    val availability: HealthConnectAvailability = HealthConnectAvailability.UNAVAILABLE,
    val hasPermissions: Boolean = false,
    val isSyncing: Boolean = false,
    val lastSyncSummary: String? = null,
    val lastError: String? = null,
)

/**
 * On-device Health Connect integration (Android 8.0+ / API 26+).
 * Gracefully degrades to [HealthConnectAvailability.UNAVAILABLE] on API 24-25 or devices without Health Connect.
 */
class HealthConnectManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(HealthConnectUiState())
    val state: StateFlow<HealthConnectUiState> = _state.asStateFlow()

    val requiredPermissions: Set<String>
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            api26Permissions()
        } else {
            emptySet()
        }

    suspend fun refreshStatus() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            _state.update {
                it.copy(
                    availability = HealthConnectAvailability.UNAVAILABLE,
                    hasPermissions = false,
                )
            }
            return
        }
        val status = withContext(Dispatchers.IO) {
            runCatching { HealthConnectClient.getSdkStatus(appContext) }.getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)
        }
        val avail = when (status) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNAVAILABLE
        }
        val granted = if (avail == HealthConnectAvailability.AVAILABLE) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val client = HealthConnectClient.getOrCreate(appContext)
                    val cur = client.permissionController.getGrantedPermissions()
                    cur.containsAll(api26Permissions())
                }.getOrDefault(false)
            }
        } else {
            false
        }
        _state.update {
            it.copy(
                availability = avail,
                hasPermissions = granted,
                lastSyncSummary = it.lastSyncSummary ?: prefs.getString(KEY_LAST_SYNC_SUMMARY, null),
            )
        }
    }

    suspend fun syncNow(
        sessions: List<RunSession>,
        dailyStepTracker: DailyStepTracker,
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return "Health Connect requires Android 8.0 or higher."
        }
        refreshStatus()
        if (_state.value.availability != HealthConnectAvailability.AVAILABLE) {
            return "Health Connect is not installed on this device."
        }
        if (!_state.value.hasPermissions) {
            return "Grant Health Connect permissions first."
        }
        _state.update { it.copy(isSyncing = true, lastError = null) }
        return try {
            val summary = withContext(Dispatchers.IO) {
                syncApi26(sessions, dailyStepTracker)
            }
            prefs.edit { putString(KEY_LAST_SYNC_SUMMARY, summary) }
            _state.update { it.copy(isSyncing = false, lastSyncSummary = summary, lastError = null) }
            summary
        } catch (t: Throwable) {
            val err = t.message ?: "Health Connect sync failed."
            _state.update { it.copy(isSyncing = false, lastError = err) }
            err
        }
    }

    suspend fun exportSessionIfConnected(session: RunSession) {
        if (session.isDemo || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!_state.value.hasPermissions) {
            refreshStatus()
            if (!_state.value.hasPermissions) return
        }
        withContext(Dispatchers.IO) {
            runCatching {
                val client = HealthConnectClient.getOrCreate(appContext)
                val records = buildRecordsForSessionApi26(session)
                if (records.isNotEmpty()) {
                    client.insertRecords(records)
                    markSessionExported(session.id)
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun api26Permissions(): Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
    )

    @RequiresApi(Build.VERSION_CODES.O)
    private suspend fun syncApi26(
        sessions: List<RunSession>,
        dailyStepTracker: DailyStepTracker,
    ): String {
        val client = HealthConnectClient.getOrCreate(appContext)

        // 1. Export recent non-demo local workouts that haven't been pushed yet
        val exportedIds = prefs.getStringSet(KEY_EXPORTED_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        val toExport = sessions
            .filter { !it.isDemo && it.durationMs >= 5_000L && !exportedIds.contains(it.id) }
            .take(25)

        var exportedCount = 0
        for (session in toExport) {
            val records = buildRecordsForSessionApi26(session)
            if (records.isNotEmpty()) {
                client.insertRecords(records)
                exportedIds.add(session.id)
                exportedCount++
            }
        }
        if (exportedCount > 0) {
            prefs.edit { putStringSet(KEY_EXPORTED_IDS, exportedIds) }
        }

        // 2. Read up to 365 days of StepsRecord from Health Connect (paginated)
        //    and aggregate daily totals + 30-minute time-of-day buckets (last 90 days).
        val now = Instant.now()
        val nowMs = now.toEpochMilli()
        val todayKey = GeoMath.localDayKey(nowMs)
        val bucketCutoffDay = todayKey - DailyStepMath.MAX_BUCKET_HISTORY_DAYS
        val yearAgo = now.minusSeconds(365L * 86_400L)

        // Group by dataOrigin so multiple fitness apps don't double-count the same day/slot.
        val byOriginDay = HashMap<String, HashMap<Long, Long>>()
        val byOriginBuckets = HashMap<String, HashMap<Long, HashMap<Int, Int>>>()

        var pageToken: String? = null
        var pages = 0
        do {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = StepsRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(yearAgo, now),
                    pageToken = pageToken,
                )
            )
            for (rec in response.records) {
                val origin = rec.metadata.dataOrigin.packageName
                // Skip our own records to avoid double-counting against hardware step totals
                if (origin == appContext.packageName) continue
                val startMs = rec.startTime.toEpochMilli()
                val endMs = rec.endTime.toEpochMilli().coerceAtLeast(startMs)
                val countInt = rec.count.coerceIn(0L, 200_000L).toInt()
                if (countInt <= 0) continue

                val dayKey = GeoMath.localDayKey(startMs)
                val originDays = byOriginDay.getOrPut(origin) { HashMap() }
                originDays[dayKey] = (originDays[dayKey] ?: 0L) + countInt

                if (dayKey >= bucketCutoffDay) {
                    val distributed = DailyStepMath.distributeIntervalToHalfHourSlots(startMs, endMs, countInt)
                    val originDayBuckets = byOriginBuckets.getOrPut(origin) { HashMap() }
                    for ((dKey, slots) in distributed) {
                        val slotMap = originDayBuckets.getOrPut(dKey) { HashMap() }
                        for ((slot, sCount) in slots) {
                            slotMap[slot] = (slotMap[slot] ?: 0) + sCount
                        }
                    }
                }
            }
            pageToken = response.pageToken
            pages++
        } while (pageToken != null && pages < 25)

        val mergedDays = HashMap<Long, Int>()
        for (originDays in byOriginDay.values) {
            for ((dk, total) in originDays) {
                val clamped = total.coerceAtMost(200_000L).toInt()
                mergedDays[dk] = maxOf(mergedDays[dk] ?: 0, clamped)
            }
        }

        val mergedBuckets = HashMap<Long, MutableMap<Int, Int>>()
        for (originDayBuckets in byOriginBuckets.values) {
            for ((dk, slots) in originDayBuckets) {
                val target = mergedBuckets.getOrPut(dk) { HashMap() }
                for ((slot, cnt) in slots) {
                    target[slot] = maxOf(target[slot] ?: 0, cnt)
                }
            }
        }

        if (mergedDays.isNotEmpty() || mergedBuckets.isNotEmpty()) {
            dailyStepTracker.mergeExternalSteps(
                stepsByDay = mergedDays,
                bucketsByDay = mergedBuckets,
                nowMs = nowMs,
            )
        }

        return buildString {
            append("Synced: ")
            append(exportedCount)
            append(if (exportedCount == 1) " workout pushed" else " workouts pushed")
            append(" · ")
            append(mergedDays.size)
            append(if (mergedDays.size == 1) " step day read" else " step days read")
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildRecordsForSessionApi26(session: RunSession): List<Record> {
        val startMs = session.startedAtMs
        val endMs = session.endedAtMs.coerceAtLeast(startMs + 1_000L)
        val startInstant = Instant.ofEpochMilli(startMs)
        val endInstant = Instant.ofEpochMilli(endMs)
        val zoneOffset = ZoneOffset.systemDefault().rules.getOffset(startInstant)
        val device = Device(type = Device.TYPE_PHONE)

        val exerciseType = when {
            session.mode == ActivityMode.RUN && session.isIndoor -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL
            session.mode == ActivityMode.RUN -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
            else -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
        }

        val records = ArrayList<Record>(3)
        records.add(
            ExerciseSessionRecord(
                startTime = startInstant,
                startZoneOffset = zoneOffset,
                endTime = endInstant,
                endZoneOffset = zoneOffset,
                exerciseType = exerciseType,
                title = session.title,
                notes = session.notes.ifBlank { null },
                metadata = Metadata.activelyRecorded(
                    device = device,
                    clientRecordId = "strvaa_ex_${session.id}",
                ),
            )
        )
        if (session.distanceMeters >= 5.0) {
            records.add(
                DistanceRecord(
                    startTime = startInstant,
                    startZoneOffset = zoneOffset,
                    endTime = endInstant,
                    endZoneOffset = zoneOffset,
                    distance = Length.meters(session.distanceMeters),
                    metadata = Metadata.activelyRecorded(
                        device = device,
                        clientRecordId = "strvaa_dist_${session.id}",
                    ),
                )
            )
        }
        if (session.steps > 0) {
            records.add(
                StepsRecord(
                    startTime = startInstant,
                    startZoneOffset = zoneOffset,
                    endTime = endInstant,
                    endZoneOffset = zoneOffset,
                    count = session.steps.toLong(),
                    metadata = Metadata.activelyRecorded(
                        device = device,
                        clientRecordId = "strvaa_steps_${session.id}",
                    ),
                )
            )
        }
        return records
    }

    private fun markSessionExported(sessionId: String) {
        val set = prefs.getStringSet(KEY_EXPORTED_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (set.add(sessionId)) {
            prefs.edit { putStringSet(KEY_EXPORTED_IDS, set) }
        }
    }

    companion object {
        private const val PREFS_NAME = "strvaa_health_connect"
        private const val KEY_EXPORTED_IDS = "exported_session_ids"
        private const val KEY_LAST_SYNC_SUMMARY = "last_sync_summary"
    }
}
