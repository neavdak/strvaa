package com.example.strvaa.tracking

import com.example.strvaa.domain.GeoMath
import com.example.strvaa.model.RunSession
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

enum class StepTrendTab(val label: String) {
    HOURS("Hours"),
    DAYS("Days"),
    WEEKS("Weeks"),
    MONTHS("Months"),
}

data class HalfHourBar(
    val slotIndex: Int,
    val steps: Int,
    val distanceMeters: Double,
    val calories: Int,
    val rangeLabel: String,
)

data class DayStepDetail(
    val dayKey: Long,
    val dateLabel: String,
    val isToday: Boolean,
    val isSunday: Boolean,
    val steps: Int,
    val goal: Int,
    val goalMet: Boolean,
    val distanceMeters: Double,
    val calories: Int,
    val halfHourBars: List<HalfHourBar>,
    val mostActiveSlot: HalfHourBar?,
    val sessionsOnDay: List<RunSession>,
)

data class DayStepBar(
    val dayKey: Long,
    val dayNumber: String,
    val fullDateLabel: String,
    val isSunday: Boolean,
    val isToday: Boolean,
    val steps: Int,
    val goal: Int,
    val goalMet: Boolean,
    val distanceMeters: Double,
    val calories: Int,
)

data class DaysPeriodSummary(
    val startDayKey: Long,
    val endDayKey: Long,
    val rangeLabel: String,
    val bars: List<DayStepBar>,
    val averageSteps: Int,
    val averageDistanceMeters: Double,
    val averageCalories: Int,
    val totalSteps: Int,
    val daysTargetAchieved: Int,
    val totalDays: Int,
    val goal: Int,
    val sessionsInPeriod: List<RunSession>,
)

data class WeekStepBar(
    val weekStartDayKey: Long,
    val weekEndDayKey: Long,
    val axisLabel: String,
    val fullRangeLabel: String,
    val avgDailySteps: Int,
    val totalSteps: Int,
    val daysTargetAchieved: Int,
    val elapsedDays: Int,
    val avgDistanceMeters: Double,
    val avgCalories: Int,
    val goalMet: Boolean,
)

data class WeeksPeriodSummary(
    val startDayKey: Long,
    val endDayKey: Long,
    val rangeLabel: String,
    val bars: List<WeekStepBar>,
    val averageSteps: Int,
    val averageDistanceMeters: Double,
    val averageCalories: Int,
    val totalSteps: Int,
    val daysTargetAchieved: Int,
    val totalDays: Int,
    val goal: Int,
    val sessionsInPeriod: List<RunSession>,
)

data class MonthStepBar(
    val year: Int,
    val monthIndex: Int, // 0..11
    val shortLabel: String,
    val fullLabel: String,
    val startDayKey: Long,
    val endDayKey: Long,
    val avgDailySteps: Int,
    val totalSteps: Int,
    val daysTargetAchieved: Int,
    val elapsedDays: Int,
    val avgDistanceMeters: Double,
    val avgCalories: Int,
    val goalMet: Boolean,
)

data class ExtremeStepDay(
    val dayKey: Long,
    val dateLabel: String,
    val steps: Int,
)

data class MonthsPeriodSummary(
    val year: Int,
    val rangeLabel: String,
    val bars: List<MonthStepBar>,
    val averageSteps: Int,
    val averageDistanceMeters: Double,
    val averageCalories: Int,
    val totalSteps: Int,
    val daysTargetAchieved: Int,
    val totalDays: Int,
    val goal: Int,
    val mostStepsDay: ExtremeStepDay?,
    val fewestStepsDay: ExtremeStepDay?,
    val sessionsInPeriod: List<RunSession>,
)

data class PeriodOtherStats(
    val exerciseCount: Int,
    val exerciseDurationMs: Long,
    val exerciseDistanceMeters: Double,
    val primarySessionId: String?,
    val totalActiveDistanceMeters: Double,
    val goalCompletionPercent: Int,
    val currentStepStreakDays: Int,
    val totalCalories: Int,
    val estimatedActiveMinutes: Int,
)

object StepAnalytics {

    fun formatSlotRange(slotIndex: Int): String {
        val clamped = slotIndex.coerceIn(0, DailyStepMath.HALF_HOUR_SLOTS - 1)
        val startMin = clamped * 30
        val endMin = (clamped + 1) * 30
        return "${formatMinutes12h(startMin)} - ${formatMinutes12h(endMin)}"
    }

    private fun formatMinutes12h(totalMinutes: Int): String {
        val norm = totalMinutes % (24 * 60)
        val hour24 = norm / 60
        val minute = norm % 60
        val amPm = if (hour24 < 12) "am" else "pm"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
    }

    fun formatUpdatedStamp(epochMs: Long): String {
        if (epochMs <= 0L) return "Not updated yet"
        val fmt = SimpleDateFormat("d/M h:mm a", Locale.getDefault())
        return "Updated ${fmt.format(epochMs).lowercase(Locale.getDefault())}"
    }

    fun formatDatePill(dayKey: Long, todayKey: Long): String {
        val cal = DailyStepMath.dayKeyToCalendar(dayKey)
        val base = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(cal.time)
        return if (dayKey == todayKey) base else base
    }

    fun niceAxisMax(maxValue: Int, floor: Int = 500): Int {
        val target = max(maxValue, floor)
        val step = when {
            target <= 600 -> 200
            target <= 1_500 -> 500
            target <= 3_000 -> 1_000
            target <= 6_000 -> 2_000
            target <= 15_000 -> 5_000
            target <= 30_000 -> 10_000
            else -> 10_000
        }
        val rounded = ceil(target.toDouble() / step).toInt() * step
        return max(rounded, step)
    }

    fun buildDayDetail(
        state: DailyStepState,
        sessions: List<RunSession>,
        dayKey: Long,
        walkStrideMeters: Float = 0.74f,
        weightKg: Float = 70f,
        nowMs: Long = System.currentTimeMillis(),
    ): DayStepDetail {
        val todayKey = GeoMath.localDayKey(nowMs)
        val goal = state.dailyGoal.coerceAtLeast(1_000)
        val realSessions = sessions.filter { !it.isDemo }
        val daySessions = realSessions.filter { GeoMath.localDayKey(it.startedAtMs) == dayKey }

        val cal = DailyStepMath.dayKeyToCalendar(dayKey)
        val dateLabel = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(cal.time)
        val isSunday = cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY

        // Combine hardware half-hour buckets + session-distributed half-hour buckets
        val mergedSlots = IntArray(DailyStepMath.HALF_HOUR_SLOTS)
        state.halfHourBucketsByDay[dayKey]?.forEach { (slot, count) ->
            if (slot in 0 until DailyStepMath.HALF_HOUR_SLOTS) {
                mergedSlots[slot] = max(mergedSlots[slot], count.coerceAtLeast(0))
            }
        }
        val sessionSlotTotals = IntArray(DailyStepMath.HALF_HOUR_SLOTS)
        for (s in daySessions) {
            if (s.steps <= 0) continue
            val dist = DailyStepMath.distributeIntervalToHalfHourSlots(
                startMs = s.startedAtMs,
                endMs = s.endedAtMs,
                totalSteps = s.steps,
            )
            dist[dayKey]?.forEach { (slot, count) ->
                if (slot in 0 until DailyStepMath.HALF_HOUR_SLOTS) {
                    sessionSlotTotals[slot] += count
                }
            }
        }
        for (i in 0 until DailyStepMath.HALF_HOUR_SLOTS) {
            mergedSlots[i] = max(mergedSlots[i], sessionSlotTotals[i])
        }

        val dayTotalSteps = effectiveStepsForDay(state, realSessions, dayKey, todayKey)
        val bucketSum = mergedSlots.sum()
        // If we have a daily step total on today (or a historical day) without bucket samples yet,
        // avoid inventing fake times — keep honest buckets if any exist, or place unbucketed delta
        // into the current slot only if it's today with zero buckets and positive steps.
        if (bucketSum == 0 && dayTotalSteps > 0 && dayKey == todayKey) {
            val nowSlot = DailyStepMath.halfHourSlot(nowMs)
            mergedSlots[nowSlot] = dayTotalSteps
        }

        val finalSteps = max(dayTotalSteps, mergedSlots.sum())
        val bars = (0 until DailyStepMath.HALF_HOUR_SLOTS).map { slot ->
            val count = mergedSlots[slot]
            HalfHourBar(
                slotIndex = slot,
                steps = count,
                distanceMeters = DailyStepMath.estimateStepDistanceMeters(count, walkStrideMeters),
                calories = DailyStepMath.estimateStepCalories(count, weightKg),
                rangeLabel = formatSlotRange(slot),
            )
        }
        val mostActive = bars.filter { it.steps > 0 }.maxByOrNull { it.steps }

        val sessionDist = daySessions.sumOf { it.distanceMeters.coerceAtLeast(0.0) }
        val sessionKcal = daySessions.sumOf { it.calories.coerceAtLeast(0) }
        val distanceMeters = max(
            DailyStepMath.estimateStepDistanceMeters(finalSteps, walkStrideMeters),
            sessionDist,
        )
        val calories = max(
            DailyStepMath.estimateStepCalories(finalSteps, weightKg),
            sessionKcal,
        )

        return DayStepDetail(
            dayKey = dayKey,
            dateLabel = dateLabel,
            isToday = dayKey == todayKey,
            isSunday = isSunday,
            steps = finalSteps,
            goal = goal,
            goalMet = finalSteps >= goal,
            distanceMeters = distanceMeters,
            calories = calories,
            halfHourBars = bars,
            mostActiveSlot = mostActive,
            sessionsOnDay = daySessions,
        )
    }

    fun buildDaysPeriod(
        state: DailyStepState,
        sessions: List<RunSession>,
        endDayKey: Long,
        walkStrideMeters: Float = 0.74f,
        weightKg: Float = 70f,
        nowMs: Long = System.currentTimeMillis(),
    ): DaysPeriodSummary {
        val todayKey = GeoMath.localDayKey(nowMs)
        val clampedEnd = minOf(endDayKey, todayKey)
        val startKey = clampedEnd - 6L
        val goal = state.dailyGoal.coerceAtLeast(1_000)
        val realSessions = sessions.filter { !it.isDemo }
        val sessionMap = buildSessionLookup(realSessions)

        val dayNumFmt = SimpleDateFormat("d", Locale.getDefault())
        val fullFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())

        val bars = ArrayList<DayStepBar>(7)
        var totalSteps = 0
        var totalDist = 0.0
        var totalKcal = 0
        var achieved = 0
        val periodSessions = ArrayList<RunSession>()

        for (dk in startKey..clampedEnd) {
            val cal = DailyStepMath.dayKeyToCalendar(dk)
            val steps = effectiveStepsForDayFast(state, sessionMap, dk, todayKey)
            val daySessions = sessionMap[dk].orEmpty()
            periodSessions.addAll(daySessions)
            val dist = max(
                DailyStepMath.estimateStepDistanceMeters(steps, walkStrideMeters),
                daySessions.sumOf { it.distanceMeters.coerceAtLeast(0.0) },
            )
            val kcal = max(
                DailyStepMath.estimateStepCalories(steps, weightKg),
                daySessions.sumOf { it.calories.coerceAtLeast(0) },
            )
            val met = steps >= goal
            if (met) achieved++
            totalSteps += steps
            totalDist += dist
            totalKcal += kcal
            bars.add(
                DayStepBar(
                    dayKey = dk,
                    dayNumber = dayNumFmt.format(cal.time),
                    fullDateLabel = fullFmt.format(cal.time),
                    isSunday = cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY,
                    isToday = dk == todayKey,
                    steps = steps,
                    goal = goal,
                    goalMet = met,
                    distanceMeters = dist,
                    calories = kcal,
                )
            )
        }

        val totalDays = 7
        val avgSteps = (totalSteps.toDouble() / totalDays).roundToInt()
        val avgDist = totalDist / totalDays
        val avgKcal = (totalKcal.toDouble() / totalDays).roundToInt()

        return DaysPeriodSummary(
            startDayKey = startKey,
            endDayKey = clampedEnd,
            rangeLabel = formatRangeLabel(startKey, clampedEnd),
            bars = bars,
            averageSteps = avgSteps,
            averageDistanceMeters = avgDist,
            averageCalories = avgKcal,
            totalSteps = totalSteps,
            daysTargetAchieved = achieved,
            totalDays = totalDays,
            goal = goal,
            sessionsInPeriod = periodSessions,
        )
    }

    fun buildWeeksPeriod(
        state: DailyStepState,
        sessions: List<RunSession>,
        anchorDayKey: Long,
        walkStrideMeters: Float = 0.74f,
        weightKg: Float = 70f,
        nowMs: Long = System.currentTimeMillis(),
    ): WeeksPeriodSummary {
        val todayKey = GeoMath.localDayKey(nowMs)
        val clampedAnchor = minOf(anchorDayKey, todayKey)
        val goal = state.dailyGoal.coerceAtLeast(1_000)
        val realSessions = sessions.filter { !it.isDemo }
        val sessionMap = buildSessionLookup(realSessions)

        // Align the last week to Monday..Sunday containing clampedAnchor
        val lastWeekMonday = mondayOfWeek(clampedAnchor)
        val firstWeekMonday = lastWeekMonday - 7L * 7L // 8 weeks total
        val lastWeekSunday = lastWeekMonday + 6L

        val monthNumFmt = SimpleDateFormat("M/d", Locale.US)
        val dayOnlyFmt = SimpleDateFormat("d", Locale.getDefault())

        val bars = ArrayList<WeekStepBar>(8)
        var totalSteps = 0
        var totalDist = 0.0
        var totalKcal = 0
        var achievedTotal = 0
        var elapsedDaysTotal = 0
        val periodSessions = ArrayList<RunSession>()

        var prevMonth = -1
        for (w in 0 until 8) {
            val wStart = firstWeekMonday + w * 7L
            val wEnd = wStart + 6L
            val wEffectiveEnd = minOf(wEnd, todayKey)
            val startCal = DailyStepMath.dayKeyToCalendar(wStart)
            val monthNow = startCal.get(Calendar.MONTH)
            val axisLabel = if (w == 0 || monthNow != prevMonth) {
                monthNumFmt.format(startCal.time)
            } else {
                dayOnlyFmt.format(startCal.time)
            }
            prevMonth = monthNow

            var wSteps = 0
            var wDist = 0.0
            var wKcal = 0
            var wAchieved = 0
            var wElapsed = 0

            if (wStart <= todayKey) {
                for (dk in wStart..wEffectiveEnd) {
                    val steps = effectiveStepsForDayFast(state, sessionMap, dk, todayKey)
                    val daySessions = sessionMap[dk].orEmpty()
                    periodSessions.addAll(daySessions)
                    val dist = max(
                        DailyStepMath.estimateStepDistanceMeters(steps, walkStrideMeters),
                        daySessions.sumOf { it.distanceMeters.coerceAtLeast(0.0) },
                    )
                    val kcal = max(
                        DailyStepMath.estimateStepCalories(steps, weightKg),
                        daySessions.sumOf { it.calories.coerceAtLeast(0) },
                    )
                    wSteps += steps
                    wDist += dist
                    wKcal += kcal
                    if (steps >= goal) wAchieved++
                    wElapsed++
                }
            }

            val denom = wElapsed.coerceAtLeast(1)
            val wAvgSteps = (wSteps.toDouble() / denom).roundToInt()
            val wAvgDist = wDist / denom
            val wAvgKcal = (wKcal.toDouble() / denom).roundToInt()

            totalSteps += wSteps
            totalDist += wDist
            totalKcal += wKcal
            achievedTotal += wAchieved
            elapsedDaysTotal += wElapsed

            bars.add(
                WeekStepBar(
                    weekStartDayKey = wStart,
                    weekEndDayKey = wEnd,
                    axisLabel = axisLabel,
                    fullRangeLabel = formatRangeLabel(wStart, wEnd),
                    avgDailySteps = wAvgSteps,
                    totalSteps = wSteps,
                    daysTargetAchieved = wAchieved,
                    elapsedDays = wElapsed,
                    avgDistanceMeters = wAvgDist,
                    avgCalories = wAvgKcal,
                    goalMet = wAvgSteps >= goal,
                )
            )
        }

        val totalDenom = elapsedDaysTotal.coerceAtLeast(1)
        return WeeksPeriodSummary(
            startDayKey = firstWeekMonday,
            endDayKey = lastWeekSunday,
            rangeLabel = formatRangeLabel(firstWeekMonday, lastWeekSunday),
            bars = bars,
            averageSteps = (totalSteps.toDouble() / totalDenom).roundToInt(),
            averageDistanceMeters = totalDist / totalDenom,
            averageCalories = (totalKcal.toDouble() / totalDenom).roundToInt(),
            totalSteps = totalSteps,
            daysTargetAchieved = achievedTotal,
            totalDays = elapsedDaysTotal.coerceAtLeast(1),
            goal = goal,
            sessionsInPeriod = periodSessions,
        )
    }

    fun buildMonthsPeriod(
        state: DailyStepState,
        sessions: List<RunSession>,
        year: Int,
        walkStrideMeters: Float = 0.74f,
        weightKg: Float = 70f,
        nowMs: Long = System.currentTimeMillis(),
    ): MonthsPeriodSummary {
        val todayKey = GeoMath.localDayKey(nowMs)
        val goal = state.dailyGoal.coerceAtLeast(1_000)
        val realSessions = sessions.filter { !it.isDemo }
        val sessionMap = buildSessionLookup(realSessions)

        val shortMonthFmt = SimpleDateFormat("MMM", Locale.getDefault())
        val fullMonthFmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        val extremeDateFmt = SimpleDateFormat("d MMM", Locale.getDefault())

        val bars = ArrayList<MonthStepBar>(12)
        var totalSteps = 0
        var totalDist = 0.0
        var totalKcal = 0
        var achievedTotal = 0
        var elapsedTotal = 0
        var bestDay: ExtremeStepDay? = null
        var fewestDay: ExtremeStepDay? = null
        val periodSessions = ArrayList<RunSession>()

        for (month in 0 until 12) {
            val startCal = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val daysInMonth = startCal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val mStart = GeoMath.localDayKey(startCal.timeInMillis)
            val mEnd = mStart + daysInMonth - 1L
            val mEffectiveEnd = minOf(mEnd, todayKey)

            var mSteps = 0
            var mDist = 0.0
            var mKcal = 0
            var mAchieved = 0
            var mElapsed = 0

            if (mStart <= todayKey) {
                for (dk in mStart..mEffectiveEnd) {
                    val steps = effectiveStepsForDayFast(state, sessionMap, dk, todayKey)
                    val daySessions = sessionMap[dk].orEmpty()
                    periodSessions.addAll(daySessions)
                    val dist = max(
                        DailyStepMath.estimateStepDistanceMeters(steps, walkStrideMeters),
                        daySessions.sumOf { it.distanceMeters.coerceAtLeast(0.0) },
                    )
                    val kcal = max(
                        DailyStepMath.estimateStepCalories(steps, weightKg),
                        daySessions.sumOf { it.calories.coerceAtLeast(0) },
                    )
                    mSteps += steps
                    mDist += dist
                    mKcal += kcal
                    if (steps >= goal) mAchieved++
                    mElapsed++

                    if (steps > 0) {
                        val c = DailyStepMath.dayKeyToCalendar(dk)
                        val lbl = extremeDateFmt.format(c.time)
                        if (bestDay == null || steps > bestDay.steps) {
                            bestDay = ExtremeStepDay(dk, lbl, steps)
                        }
                        if (fewestDay == null || steps < fewestDay.steps) {
                            fewestDay = ExtremeStepDay(dk, lbl, steps)
                        }
                    }
                }
            }

            val denom = mElapsed.coerceAtLeast(1)
            val mAvgSteps = (mSteps.toDouble() / denom).roundToInt()
            val mAvgDist = mDist / denom
            val mAvgKcal = (mKcal.toDouble() / denom).roundToInt()

            totalSteps += mSteps
            totalDist += mDist
            totalKcal += mKcal
            achievedTotal += mAchieved
            elapsedTotal += mElapsed

            bars.add(
                MonthStepBar(
                    year = year,
                    monthIndex = month,
                    shortLabel = shortMonthFmt.format(startCal.time),
                    fullLabel = fullMonthFmt.format(startCal.time),
                    startDayKey = mStart,
                    endDayKey = mEnd,
                    avgDailySteps = mAvgSteps,
                    totalSteps = mSteps,
                    daysTargetAchieved = mAchieved,
                    elapsedDays = mElapsed,
                    avgDistanceMeters = mAvgDist,
                    avgCalories = mAvgKcal,
                    goalMet = mAvgSteps >= goal,
                )
            )
        }

        val totalDenom = elapsedTotal.coerceAtLeast(1)
        return MonthsPeriodSummary(
            year = year,
            rangeLabel = year.toString(),
            bars = bars,
            averageSteps = (totalSteps.toDouble() / totalDenom).roundToInt(),
            averageDistanceMeters = totalDist / totalDenom,
            averageCalories = (totalKcal.toDouble() / totalDenom).roundToInt(),
            totalSteps = totalSteps,
            daysTargetAchieved = achievedTotal,
            totalDays = elapsedTotal.coerceAtLeast(1),
            goal = goal,
            mostStepsDay = bestDay,
            fewestStepsDay = fewestDay,
            sessionsInPeriod = periodSessions,
        )
    }

    fun computeOtherStats(
        state: DailyStepState,
        allSessions: List<RunSession>,
        periodSessions: List<RunSession>,
        periodTotalSteps: Int,
        periodTotalDistanceMeters: Double,
        periodTotalCalories: Int,
        daysAchieved: Int,
        totalDays: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): PeriodOtherStats {
        val summary = DailyStepMath.buildHistorySummary(state, allSessions, daysCount = 7, nowMs = nowMs)
        val exDuration = periodSessions.sumOf { it.durationMs.coerceAtLeast(0L) }
        val exDist = periodSessions.sumOf { it.distanceMeters.coerceAtLeast(0.0) }
        val pct = if (totalDays > 0) ((daysAchieved.toFloat() / totalDays) * 100f).roundToInt() else 0
        // ~100 steps ≈ 1 active walking minute
        val activeMin = max((periodTotalSteps / 100), (exDuration / 60_000L).toInt())

        return PeriodOtherStats(
            exerciseCount = periodSessions.size,
            exerciseDurationMs = exDuration,
            exerciseDistanceMeters = exDist,
            primarySessionId = periodSessions.maxByOrNull { it.startedAtMs }?.id,
            totalActiveDistanceMeters = max(periodTotalDistanceMeters, exDist),
            goalCompletionPercent = pct.coerceIn(0, 100),
            currentStepStreakDays = summary.currentGoalStreakDays,
            totalCalories = periodTotalCalories,
            estimatedActiveMinutes = activeMin,
        )
    }

    fun mondayOfWeek(dayKey: Long): Long {
        val cal = DailyStepMath.dayKeyToCalendar(dayKey)
        val dow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2..Sat=7
        val diffFromMonday = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
        return dayKey - diffFromMonday.toLong()
    }

    fun yearOf(dayKey: Long): Int {
        return DailyStepMath.dayKeyToCalendar(dayKey).get(Calendar.YEAR)
    }

    private fun buildSessionLookup(realSessions: List<RunSession>): Map<Long, List<RunSession>> {
        val map = HashMap<Long, MutableList<RunSession>>()
        for (s in realSessions) {
            val dk = GeoMath.localDayKey(s.startedAtMs)
            map.getOrPut(dk) { ArrayList() }.add(s)
        }
        return map
    }

    private fun effectiveStepsForDay(
        state: DailyStepState,
        realSessions: List<RunSession>,
        dayKey: Long,
        todayKey: Long,
    ): Int {
        val fromSensor = if (dayKey == todayKey) {
            if (state.dayKey == todayKey) state.todaySteps else 0
        } else {
            state.historyByDay[dayKey] ?: 0
        }
        val fromSessions = realSessions
            .filter { GeoMath.localDayKey(it.startedAtMs) == dayKey }
            .sumOf { it.steps.coerceAtLeast(0) }
        val fromBuckets = state.halfHourBucketsByDay[dayKey]?.values?.sum() ?: 0
        return max(max(fromSensor.coerceAtLeast(0), fromSessions), fromBuckets)
    }

    private fun effectiveStepsForDayFast(
        state: DailyStepState,
        sessionMap: Map<Long, List<RunSession>>,
        dayKey: Long,
        todayKey: Long,
    ): Int {
        val fromSensor = if (dayKey == todayKey) {
            if (state.dayKey == todayKey) state.todaySteps else 0
        } else {
            state.historyByDay[dayKey] ?: 0
        }
        val fromSessions = sessionMap[dayKey]?.sumOf { it.steps.coerceAtLeast(0) } ?: 0
        val fromBuckets = state.halfHourBucketsByDay[dayKey]?.values?.sum() ?: 0
        return max(max(fromSensor.coerceAtLeast(0), fromSessions), fromBuckets)
    }

    private fun formatRangeLabel(startDayKey: Long, endDayKey: Long): String {
        val startCal = DailyStepMath.dayKeyToCalendar(startDayKey)
        val endCal = DailyStepMath.dayKeyToCalendar(endDayKey)
        val sameMonth = startCal.get(Calendar.MONTH) == endCal.get(Calendar.MONTH) &&
            startCal.get(Calendar.YEAR) == endCal.get(Calendar.YEAR)
        val dayFmt = SimpleDateFormat("d", Locale.getDefault())
        val dayMonthFmt = SimpleDateFormat("d MMM", Locale.getDefault())
        return if (sameMonth) {
            "${dayFmt.format(startCal.time)}–${dayMonthFmt.format(endCal.time)}"
        } else {
            "${dayMonthFmt.format(startCal.time)} – ${dayMonthFmt.format(endCal.time)}"
        }
    }
}
