package com.example.strvaa

import com.example.strvaa.domain.DemoRouteGenerator
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.domain.WorkoutCoachLogic
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.CollagePeriod
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.IntervalPhase
import com.example.strvaa.model.PinType
import com.example.strvaa.model.PrivacyZone
import com.example.strvaa.model.RoutePin
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.TrackPoint
import com.example.strvaa.model.WorkoutPlan
import com.example.strvaa.model.WorkoutPlanType
import com.example.strvaa.tracking.DailyStepMath
import com.example.strvaa.tracking.DailyStepState
import com.example.strvaa.tracking.StepAnalytics
import org.junit.Assert.assertEquals
import java.util.Calendar
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewFeaturesTest {

    private fun straightRoute(pointCount: Int = 21, stepMeters: Double = 50.0, startMs: Long = 1_700_000_000_000L): RunSession {
        val originLat = 37.7749
        val originLon = -122.4194
        val points = (0 until pointCount).map { idx ->
            val ll = GeoMath.offsetLatLon(originLat, originLon, eastMeters = idx * stepMeters, northMeters = 0.0)
            TrackPoint(
                latitude = ll.first,
                longitude = ll.second,
                timestampMs = startMs + idx * 15_000L,
                speedMps = (stepMeters / 15.0).toFloat(),
                bearingDeg = 90f,
                distanceFromStartMeters = idx * stepMeters,
            )
        }
        val totalDist = (pointCount - 1) * stepMeters
        val durationMs = (pointCount - 1) * 15_000L
        return RunSession(
            id = "straight",
            title = "Straight Run",
            mode = ActivityMode.RUN,
            startedAtMs = startMs,
            endedAtMs = startMs + durationMs,
            durationMs = durationMs,
            distanceMeters = totalDist,
            avgSpeedMps = (totalDist / (durationMs / 1000.0)).toFloat(),
            maxSpeedMps = (stepMeters / 15.0).toFloat(),
            points = points,
            steps = 1_200,
            isDemo = false,
        )
    }

    @Test
    fun trimSessionReducesDistanceDurationAndFiltersPins() {
        val base = straightRoute(pointCount = 21, stepMeters = 50.0)
        val earlyPin = RoutePin(
            id = "p1",
            latitude = base.points[1].latitude,
            longitude = base.points[1].longitude,
            timestampMs = base.points[1].timestampMs,
            distanceFromStartMeters = base.points[1].distanceFromStartMeters,
            label = "Start",
            type = PinType.NOTE,
        )
        val midPin = RoutePin(
            id = "p2",
            latitude = base.points[10].latitude,
            longitude = base.points[10].longitude,
            timestampMs = base.points[10].timestampMs,
            distanceFromStartMeters = base.points[10].distanceFromStartMeters,
            label = "Mid",
            type = PinType.VIEW,
        )
        val session = base.copy(pins = listOf(earlyPin, midPin))

        val trimmed = GeoMath.trimSession(session, startFraction = 0.25f, endFraction = 0.75f, weightKg = 75f)
        assertTrue(trimmed.points.size < session.points.size)
        assertEquals(500.0, trimmed.distanceMeters, 10.0)
        assertEquals(0.0, trimmed.points.first().distanceFromStartMeters, 0.01)
        assertEquals(1, trimmed.pins.size)
        assertEquals("p2", trimmed.pins.first().id)
        assertTrue(trimmed.steps in 500..700)
        assertTrue(trimmed.durationMs < session.durationMs)
    }

    @Test
    fun applyPrivacyZoneMasksStartEndAndHomeAnchor() {
        val session = straightRoute(pointCount = 21, stepMeters = 50.0) // 1,000m total

        // Disabled zone leaves session unchanged
        val untouched = GeoMath.applyPrivacyZone(session, PrivacyZone(enabled = false, radiusMeters = 200))
        assertEquals(session.points.size, untouched.points.size)

        // Start/end distance masking without home anchor (200m from each end -> ~600m middle remains)
        val maskedEdges = GeoMath.applyPrivacyZone(session, PrivacyZone(enabled = true, radiusMeters = 200))
        assertTrue(maskedEdges.points.size < session.points.size)
        assertTrue(maskedEdges.points.first().distanceFromStartMeters >= 200.0)
        assertTrue(session.distanceMeters - maskedEdges.points.last().distanceFromStartMeters >= 200.0)

        // Home anchor placed at start point masks start points near home, keeps far end
        val homeLat = session.points.first().latitude
        val homeLon = session.points.first().longitude
        val maskedHome = GeoMath.applyPrivacyZone(
            session,
            PrivacyZone(enabled = true, radiusMeters = 180, latitude = homeLat, longitude = homeLon),
        )
        assertTrue(maskedHome.points.size < session.points.size)
        val firstDistFromHome = GeoMath.distanceMeters(
            homeLat, homeLon,
            maskedHome.points.first().latitude, maskedHome.points.first().longitude,
        )
        assertTrue(firstDistFromHome > 180.0)
        assertEquals(session.points.last().timestampMs, maskedHome.points.last().timestampMs)
    }

    @Test
    fun sessionsForCollagePeriodFiltersByTimeAndPrefersRealRoutes() {
        val now = 1_750_000_000_000L
        val recentReal = DemoRouteGenerator.buildSampleSession(ActivityMode.RUN, now - 2 * 86_400_000L).copy(
            id = "recent",
            isDemo = false,
        )
        val oldReal = DemoRouteGenerator.buildSampleSession(ActivityMode.WALK, now - 90 * 86_400_000L).copy(
            id = "old",
            isDemo = false,
        )
        val demoSession = DemoRouteGenerator.buildSampleSession(ActivityMode.RUN, now - 1_000L).copy(
            id = "demo",
            isDemo = true,
        )

        val last30 = GeoMath.sessionsForCollagePeriod(listOf(recentReal, oldReal, demoSession), CollagePeriod.LAST_30_DAYS, now)
        assertEquals(listOf("recent"), last30.map { it.id })

        val allTime = GeoMath.sessionsForCollagePeriod(listOf(recentReal, oldReal, demoSession), CollagePeriod.ALL_TIME, now)
        assertEquals(listOf("recent", "old"), allTime.map { it.id })
    }

    @Test
    fun workoutCoachEvaluatesGoalPaceAndIntervals() {
        // Inactive plan returns null
        assertNull(WorkoutCoachLogic.evaluate(WorkoutPlan(), 500.0, 60_000L, 3f, 3f, DistanceUnit.KM))

        // Distance goal
        val distPlan = WorkoutPlan(type = WorkoutPlanType.DISTANCE_GOAL, targetDistanceMeters = 2_000.0)
        val halfway = WorkoutCoachLogic.evaluate(distPlan, 1_000.0, 300_000L, 3.3f, 3.3f, DistanceUnit.KM)
        assertNotNull(halfway)
        assertEquals(0.5f, halfway!!.progressFraction, 0.01f)
        assertFalse(halfway.isComplete)

        val done = WorkoutCoachLogic.evaluate(distPlan, 2_050.0, 600_000L, 3.3f, 3.3f, DistanceUnit.KM)
        assertTrue(done!!.isComplete)

        // Pace target: 300 sec/km (5:00/km) ±20s
        val pacePlan = WorkoutPlan(type = WorkoutPlanType.PACE_TARGET, targetPaceSecPerUnit = 300, paceToleranceSec = 20)
        val onPace = WorkoutCoachLogic.evaluate(pacePlan, 500.0, 150_000L, currentSpeedMps = 1000f / 305f, avgSpeedMps = 3.2f, DistanceUnit.KM)
        assertEquals("On pace", onPace!!.headline)
        val tooSlow = WorkoutCoachLogic.evaluate(pacePlan, 500.0, 200_000L, currentSpeedMps = 1000f / 360f, avgSpeedMps = 2.7f, DistanceUnit.KM)
        assertTrue(tooSlow!!.headline.startsWith("Speed up"))
        val tooFast = WorkoutCoachLogic.evaluate(pacePlan, 500.0, 120_000L, currentSpeedMps = 1000f / 250f, avgSpeedMps = 4.0f, DistanceUnit.KM)
        assertTrue(tooFast!!.headline.startsWith("Ease off"))

        // Intervals: 120s run / 60s walk × 3 rounds (540s total)
        val intervalPlan = WorkoutPlan(
            type = WorkoutPlanType.INTERVALS,
            runIntervalSec = 120,
            walkIntervalSec = 60,
            intervalRounds = 3,
        )
        val runPhase = WorkoutCoachLogic.evaluate(intervalPlan, 100.0, 30_000L, 3f, 3f, DistanceUnit.KM)!!
        assertEquals(IntervalPhase.RUN, runPhase.intervalPhase)
        assertEquals(90, runPhase.intervalRemainingSec)
        assertEquals(1, runPhase.currentRound)

        val walkPhase = WorkoutCoachLogic.evaluate(intervalPlan, 400.0, 140_000L, 1.5f, 2.5f, DistanceUnit.KM)!!
        assertEquals(IntervalPhase.WALK, walkPhase.intervalPhase)
        assertEquals(40, walkPhase.intervalRemainingSec)
        assertEquals(1, walkPhase.currentRound)

        val finished = WorkoutCoachLogic.evaluate(intervalPlan, 1500.0, 545_000L, 2f, 2.7f, DistanceUnit.KM)!!
        assertEquals(IntervalPhase.COMPLETE, finished.intervalPhase)
        assertTrue(finished.isComplete)
    }

    @Test
    fun dailyStepHistorySummaryComputesStreakAverageAndBest() {
        val now = 1_750_000_000_000L
        val today = GeoMath.localDayKey(now)
        val state = DailyStepState(
            dayKey = today,
            todaySteps = 9_200,
            dailyGoal = 8_000,
            historyByDay = mapOf(
                today - 1L to 8_500,
                today - 2L to 10_400,
                today - 3L to 4_000,
                today - 4L to 8_100,
            ),
            hasSensor = true,
            isPermissionGranted = true,
        )
        val summary7 = DailyStepMath.buildHistorySummary(state, emptyList(), daysCount = 7, nowMs = now)
        assertEquals(7, summary7.days.size)
        assertEquals(3, summary7.currentGoalStreakDays)
        assertEquals(10_400, summary7.bestSteps)
        assertEquals((9_200 + 8_500 + 10_400 + 4_000 + 8_100) / 5, summary7.averageSteps)

        val summary30 = DailyStepMath.buildHistorySummary(state, emptyList(), daysCount = 30, nowMs = now)
        assertEquals(30, summary30.days.size)
        assertTrue(summary30.days.last().isToday)
    }

    @Test
    fun halfHourDistributionAndMultiPeriodStepAnalytics() {
        // Anchor on Dec 21, 2026 at 14:45 local time
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 21)
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 45)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis
        val today = GeoMath.localDayKey(nowMs)

        // Round-trip dayKey -> Calendar -> localDayKey
        val roundTripped = GeoMath.localDayKey(DailyStepMath.dayKeyToCalendar(today).timeInMillis)
        assertEquals(today, roundTripped)

        // Interval crossing a 30-min boundary (14:15 to 15:15 = 60 min) distributes steps across 3 slots (28, 29, 30)
        val start1415 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 15)
        }.timeInMillis
        val end1515 = start1415 + 60L * 60_000L
        val dist = DailyStepMath.distributeIntervalToHalfHourSlots(start1415, end1515, totalSteps = 1_200)
        val todaySlots = dist[today]!!
        assertEquals(1_200, todaySlots.values.sum())
        assertEquals(300, todaySlots[28]) // 14:15 - 14:30 (15m = 25%)
        assertEquals(600, todaySlots[29]) // 14:30 - 15:00 (30m = 50%)
        assertEquals(300, todaySlots[30]) // 15:00 - 15:15 (15m = 25%)

        val state = DailyStepState(
            dayKey = today,
            todaySteps = 7_663,
            dailyGoal = 10_000,
            historyByDay = mapOf(
                today - 1L to 4_500,
                today - 2L to 10_200,
                today - 3L to 14_100,
                today - 4L to 6_000,
                today - 5L to 9_300,
                today - 6L to 10_400,
                today - 60L to 16_500,
                today - 65L to 1_100,
            ),
            halfHourBucketsByDay = mapOf(
                today to mapOf(28 to 621, 29 to 1_448, 30 to 410),
            ),
            lastUpdatedMs = nowMs,
            hasSensor = true,
            isPermissionGranted = true,
        )

        // Hours / Day Detail
        val detail = StepAnalytics.buildDayDetail(state, emptyList(), dayKey = today, nowMs = nowMs)
        assertEquals(48, detail.halfHourBars.size)
        assertEquals(7_663, detail.steps)
        assertNotNull(detail.mostActiveSlot)
        assertEquals(29, detail.mostActiveSlot!!.slotIndex)
        assertEquals("2:30 pm - 3:00 pm", detail.mostActiveSlot.rangeLabel)

        // Days (7-day window)
        val days = StepAnalytics.buildDaysPeriod(state, emptyList(), endDayKey = today, nowMs = nowMs)
        assertEquals(7, days.bars.size)
        assertEquals(3, days.daysTargetAchieved)
        assertEquals(7_663 + 4_500 + 10_200 + 14_100 + 6_000 + 9_300 + 10_400, days.totalSteps)

        // Weeks (8-week window)
        val weeks = StepAnalytics.buildWeeksPeriod(state, emptyList(), anchorDayKey = today, nowMs = nowMs)
        assertEquals(8, weeks.bars.size)
        assertTrue(weeks.totalSteps > 0)

        // Months (12-month year view)
        val months = StepAnalytics.buildMonthsPeriod(state, emptyList(), year = 2026, nowMs = nowMs)
        assertEquals(12, months.bars.size)
        assertEquals(16_500, months.mostStepsDay?.steps)
        assertEquals(1_100, months.fewestStepsDay?.steps)
        assertEquals(4, months.daysTargetAchieved)
    }
}
