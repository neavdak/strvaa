package com.example.strvaa

import com.example.strvaa.domain.DemoRouteGenerator
import com.example.strvaa.domain.Formatters
import com.example.strvaa.domain.GeoMath
import com.example.strvaa.domain.GpxCodec
import com.example.strvaa.domain.LocationFilter
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.PaceZone
import com.example.strvaa.model.RouteShape
import com.example.strvaa.model.TrackPoint
import com.example.strvaa.model.TrackingSettings
import com.example.strvaa.tracking.AutoDetectLogic
import com.example.strvaa.tracking.AutoDetectSignal
import com.example.strvaa.tracking.DailyStepMath
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.DetectedActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMathAndFormattersTest {

    @Test
    fun distanceAndProjectionMatchExpectedMeters() {
        val originLat = 37.7749
        val originLon = -122.4194
        val dest = GeoMath.offsetLatLon(originLat, originLon, eastMeters = 300.0, northMeters = 400.0)
        val dist = GeoMath.distanceMeters(originLat, originLon, dest.first, dest.second)
        assertEquals(500.0, dist, 2.0)

        val projected = GeoMath.projectToLocalMeters(
            listOf(
                TrackPoint(originLat, originLon, 0L),
                TrackPoint(dest.first, dest.second, 10_000L),
            )
        )
        assertEquals(300.0, projected[1].xMeters, 1.5)
        assertEquals(400.0, projected[1].yMeters, 1.5)
    }

    @Test
    fun bearingsAndCompassLabelsAreAccurate() {
        val originLat = 12.9716
        val originLon = 77.5946
        val north = GeoMath.offsetLatLon(originLat, originLon, 0.0, 200.0)
        val east = GeoMath.offsetLatLon(originLat, originLon, 200.0, 0.0)
        val southWest = GeoMath.offsetLatLon(originLat, originLon, -200.0, -200.0)

        assertEquals("N", GeoMath.compassCardinal(GeoMath.bearingDegrees(originLat, originLon, north.first, north.second)))
        assertEquals("E", GeoMath.compassCardinal(GeoMath.bearingDegrees(originLat, originLon, east.first, east.second)))
        assertEquals("SW", GeoMath.compassCardinal(GeoMath.bearingDegrees(originLat, originLon, southWest.first, southWest.second)))
    }

    @Test
    fun locationFilterRejectsJitterBadAccuracyAndTeleports() {
        val filter = LocationFilter()
        val t0 = 1_000_000L
        val lat0 = 37.0
        val lon0 = -122.0

        assertNull(filter.accept(lat0, lon0, t0, 0f, 0f, 120f, 0.0, null, 0, false))

        val p0 = filter.accept(lat0, lon0, t0, 0f, 0f, 8f, 0.0, null, 0, false)
        assertNotNull(p0)

        val tiny = GeoMath.offsetLatLon(lat0, lon0, 0.8, 0.5)
        assertNull(filter.accept(tiny.first, tiny.second, t0 + 2_000L, 0.2f, 0f, 8f, 0.0, p0, 0, false))

        val teleport = GeoMath.offsetLatLon(lat0, lon0, 500.0, 0.0)
        assertNull(filter.accept(teleport.first, teleport.second, t0 + 2_000L, 2f, 90f, 6f, 0.0, p0, 0, false))

        val step = GeoMath.offsetLatLon(lat0, lon0, 12.0, 0.0)
        val p1 = filter.accept(step.first, step.second, t0 + 4_000L, 3.0f, 90f, 6f, 0.0, p0, 0, false)
        assertNotNull(p1)
        assertEquals(12.0, p1!!.distanceFromStartMeters, 0.5)
        assertEquals(90f, p1.bearingDeg, 2f)

        val resumed = GeoMath.offsetLatLon(lat0, lon0, 200.0, 0.0)
        val p2 = filter.accept(resumed.first, resumed.second, t0 + 60_000L, 0f, 0f, 6f, 0.0, p1, 1, true)
        assertNotNull(p2)
        assertEquals(p1.distanceFromStartMeters, p2!!.distanceFromStartMeters, 0.01)
        assertEquals(1, p2.segmentIndex)
    }

    @Test
    fun routeInsightsDetectLoopAndOneWay() {
        val sampleLoop = DemoRouteGenerator.buildSampleSession(ActivityMode.RUN)
        val loopInsights = GeoMath.analyzeRoute(sampleLoop.points, ActivityMode.RUN)
        assertEquals(RouteShape.LOOP, loopInsights.shape)
        assertTrue(loopInsights.turnCount >= 3)
        val sum = loopInsights.zoneBreakdown.easy +
            loopInsights.zoneBreakdown.steady +
            loopInsights.zoneBreakdown.brisk +
            loopInsights.zoneBreakdown.fast
        assertEquals(1f, sum, 0.01f)

        val straight = (0..10).map { i ->
            val ll = GeoMath.offsetLatLon(10.0, 20.0, i * 30.0, 0.0)
            TrackPoint(
                latitude = ll.first,
                longitude = ll.second,
                timestampMs = i * 10_000L,
                speedMps = 3.0f,
                bearingDeg = 90f,
                distanceFromStartMeters = i * 30.0,
            )
        }
        val straightInsights = GeoMath.analyzeRoute(straight, ActivityMode.RUN)
        assertEquals(RouteShape.POINT_TO_POINT, straightInsights.shape)
        assertEquals("E", GeoMath.compassCardinal(straightInsights.dominantHeadingDeg))
    }

    @Test
    fun formattersAndPaceZonesProduceExpectedStrings() {
        assertEquals("05:09", Formatters.formatDuration(309_000L))
        assertEquals("1:02:05", Formatters.formatDuration(3_725_000L))
        assertEquals("5:00", Formatters.formatPace(1000f / 300f, DistanceUnit.KM))
        assertEquals("--:--", Formatters.formatPace(0.1f, DistanceUnit.KM))
        assertEquals("1.25 km", Formatters.formatDistance(1_250.0, DistanceUnit.KM))
        assertEquals(PaceZone.EASY, GeoMath.paceZone(1.0f, ActivityMode.WALK))
        assertEquals(PaceZone.FAST, GeoMath.paceZone(4.2f, ActivityMode.RUN))
    }

    @Test
    fun computeSplitsAndBestSegmentTimeAreAccurate() {
        // 2.5 km straight run:
        // km 1 in 300s (100m every 30s)
        // km 2 in 240s (100m every 24s) -> fastest full split
        // last 0.5 km in 100s (100m every 20s) -> partial split
        val points = mutableListOf<TrackPoint>()
        var t = 1_000_000L
        for (i in 0..25) {
            val dist = i * 100.0
            val speed = when {
                i == 0 -> 3.33f
                i <= 10 -> 100f / 30f
                i <= 20 -> 100f / 24f
                else -> 100f / 20f
            }
            points.add(
                TrackPoint(
                    latitude = 37.0,
                    longitude = -122.0 + i * 0.001,
                    timestampMs = t,
                    speedMps = speed,
                    altitudeMeters = i * 1.0,
                    distanceFromStartMeters = dist,
                )
            )
            t += when {
                i < 10 -> 30_000L
                i < 20 -> 24_000L
                else -> 20_000L
            }
        }

        val splits = GeoMath.computeSplits(points, DistanceUnit.KM)
        assertEquals(3, splits.size)
        assertEquals(300_000L, splits[0].durationMs)
        assertFalse(splits[0].isFastest)
        assertFalse(splits[0].isPartial)

        assertEquals(240_000L, splits[1].durationMs)
        assertTrue(splits[1].isFastest)
        assertFalse(splits[1].isPartial)
        assertEquals(10.0, splits[1].elevationDeltaMeters, 0.01)

        assertTrue(splits[2].isPartial)
        assertFalse(splits[2].isFastest)
        assertEquals(500.0, splits[2].distanceMeters, 0.01)

        // Fastest 1 km is the final 500m of km2 (120s) + last 500m (100s) = 220s
        val best1k = GeoMath.computeBestSegmentTimeMs(points, 1_000.0)
        assertNotNull(best1k)
        assertEquals(220_000L, best1k!!)

        // Not long enough for 5 km
        assertNull(GeoMath.computeBestSegmentTimeMs(points, 5_000.0))
    }

    @Test
    fun computeElevationDetectsGainLossAndIgnoresFlat() {
        val flat = (0..10).map { i -> TrackPoint(0.0, i * 0.0001, i * 1_000L, altitudeMeters = 0.0) }
        assertFalse(GeoMath.computeElevation(flat).hasData)

        // Smooth climb from 10m to 50m, then drop to 30m
        val alts = listOf(10, 10, 15, 22, 30, 38, 46, 50, 50, 44, 38, 32, 30, 30)
        val hill = alts.mapIndexed { i, a ->
            TrackPoint(0.0, i * 0.0001, i * 1_000L, altitudeMeters = a.toDouble())
        }
        val summary = GeoMath.computeElevation(hill)
        assertTrue(summary.hasData)
        assertTrue(summary.gainMeters > 30.0)
        assertTrue(summary.lossMeters > 12.0)
        assertEquals(alts.size, summary.smoothedProfile.size)
    }

    @Test
    fun caloriesStreaksPersonalRecordsAndTilesWork() {
        val runCal = GeoMath.estimateCalories(5_000.0, ActivityMode.RUN, 70f)
        val walkCal = GeoMath.estimateCalories(5_000.0, ActivityMode.WALK, 70f)
        assertTrue(runCal > walkCal)
        assertEquals(363, runCal)
        assertEquals(0, GeoMath.estimateCalories(0.0, ActivityMode.RUN, 70f))

        val dayMs = 86_400_000L
        val now = 1_750_000_000_000L
        val base = DemoRouteGenerator.buildSampleSession(ActivityMode.RUN, now)
        val s1 = base.copy(id = "a", startedAtMs = now, isDemo = false, distanceMeters = 3_000.0, steps = 3_000, calories = 220)
        val s2 = base.copy(id = "b", startedAtMs = now - dayMs, isDemo = false, distanceMeters = 5_000.0, avgSpeedMps = 4.0f, steps = 4_800, calories = 360)
        val s3 = base.copy(id = "c", startedAtMs = now - 5 * dayMs, isDemo = false, distanceMeters = 2_000.0, steps = 2_100, calories = 140)
        val s4 = base.copy(id = "d", startedAtMs = now - 6 * dayMs, isDemo = false, distanceMeters = 2_000.0, steps = 2_000, calories = 140)
        val s5 = base.copy(id = "e", startedAtMs = now - 7 * dayMs, isDemo = false, distanceMeters = 2_000.0, steps = 2_000, calories = 140)

        val streak = GeoMath.computeStreaks(listOf(s1, s2, s3, s4, s5), nowMs = now)
        assertEquals(2, streak.currentStreakDays)
        assertEquals(3, streak.bestStreakDays)
        assertEquals(12_000.0, streak.weeklyDistanceMeters, 1.0)
        assertEquals(4, streak.weeklySessionsCount)
        assertEquals(35, streak.calendarDays.size)
        assertTrue(streak.calendarDays.last().isToday)

        val prs = GeoMath.computePersonalRecords(listOf(s1, s2, s3))
        assertFalse(prs.includesDemoOnly)
        assertEquals("b", prs.longestDistance?.sessionId)
        assertEquals("b", prs.fastestAvgSpeed?.sessionId)
        assertEquals("b", prs.mostSteps?.sessionId)
        assertEquals(720, prs.totalCalories)

        val tile = GeoMath.latLonToTileFraction(0.0, 0.0, zoom = 2)
        assertEquals(2.0, tile.first, 0.001)
        assertEquals(2.0, tile.second, 0.001)
    }

    @Test
    fun gpxEncodeProducesValidStructureAndRoundTrips() {
        val sample = DemoRouteGenerator.buildSampleSession(ActivityMode.WALK, startedAtMs = 1_700_000_000_000L).copy(
            title = "Park & Trail <Walk>",
            notes = "Sunny morning breeze",
        )
        val xml = GpxCodec.encode(sample)
        assertTrue(xml.contains("<gpx version=\"1.1\""))
        assertTrue(xml.contains("Park &amp; Trail &lt;Walk&gt;"))
        assertTrue(xml.contains("<type>walking</type>"))
        assertTrue(xml.contains("<wpt "))
        assertTrue(xml.contains("<trkpt "))

        val decoded = GpxCodec.decode(xml, "Fallback")
        assertNotNull(decoded)
        assertEquals("Park & Trail <Walk>", decoded!!.title)
        assertEquals(ActivityMode.WALK, decoded.mode)
        assertEquals("Sunny morning breeze", decoded.notes)
        assertEquals(sample.points.size, decoded.points.size)
        assertEquals(sample.pins.size, decoded.pins.size)
        assertEquals(sample.distanceMeters, decoded.distanceMeters, 15.0)
    }

    @Test
    fun dailyStepMathHandlesBaselineRebootRolloverAndGaps() {
        // First-ever reading anchors baseline at 0
        val init = DailyStepMath.applyReading(
            savedDayKey = -1L,
            savedLastRaw = -1f,
            savedTodaySteps = 0,
            savedHistory = emptyMap(),
            sensorValue = 12_345f,
            todayKey = 100L,
        )
        assertEquals(100L, init.dayKey)
        assertEquals(12_345f, init.lastRawCounter, 0.01f)
        assertEquals(0, init.todaySteps)
        assertTrue(init.historyByDay.isEmpty())

        // Same-day increment
        val sameDay = DailyStepMath.applyReading(
            init.dayKey, init.lastRawCounter, init.todaySteps, init.historyByDay,
            sensorValue = 12_800f,
            todayKey = 100L,
        )
        assertEquals(455, sameDay.todaySteps)

        // Mid-day reboot resets cumulative counter
        val rebooted = DailyStepMath.applyReading(
            sameDay.dayKey, sameDay.lastRawCounter, sameDay.todaySteps, sameDay.historyByDay,
            sensorValue = 300f,
            todayKey = 100L,
        )
        assertEquals(755, rebooted.todaySteps)
        assertEquals(300f, rebooted.lastRawCounter, 0.01f)

        // Invalid readings (negative, NaN, Infinite) are ignored
        val neg = DailyStepMath.applyReading(
            rebooted.dayKey, rebooted.lastRawCounter, rebooted.todaySteps, rebooted.historyByDay,
            sensorValue = -10f,
            todayKey = 100L,
        )
        val nan = DailyStepMath.applyReading(
            rebooted.dayKey, rebooted.lastRawCounter, rebooted.todaySteps, rebooted.historyByDay,
            sensorValue = Float.NaN,
            todayKey = 100L,
        )
        val inf = DailyStepMath.applyReading(
            rebooted.dayKey, rebooted.lastRawCounter, rebooted.todaySteps, rebooted.historyByDay,
            sensorValue = Float.POSITIVE_INFINITY,
            todayKey = 100L,
        )
        assertEquals(755, neg.todaySteps)
        assertEquals(755, nan.todaySteps)
        assertEquals(755, inf.todaySteps)

        // Adjacent-day rollover archives yesterday and carries delta
        val nextDay = DailyStepMath.applyReading(
            rebooted.dayKey, rebooted.lastRawCounter, rebooted.todaySteps, rebooted.historyByDay,
            sensorValue = 520f,
            todayKey = 101L,
        )
        assertEquals(101L, nextDay.dayKey)
        assertEquals(220, nextDay.todaySteps)
        assertEquals(755, nextDay.historyByDay[100L])

        // Adjacent-day rollover after overnight reboot
        val nextDayReboot = DailyStepMath.applyReading(
            nextDay.dayKey, nextDay.lastRawCounter, nextDay.todaySteps, nextDay.historyByDay,
            sensorValue = 90f,
            todayKey = 102L,
        )
        assertEquals(90, nextDayReboot.todaySteps)
        assertEquals(220, nextDayReboot.historyByDay[101L])

        // Multi-day gap resets today to 0, archives previous day, keeps <= 400d history, and prunes > 400-day-old history
        val withOldHistory = nextDayReboot.historyByDay + (60L to 5_000) + (-350L to 3_200)
        val gap = DailyStepMath.applyReading(
            nextDayReboot.dayKey, nextDayReboot.lastRawCounter, nextDayReboot.todaySteps, withOldHistory,
            sensorValue = 9_000f,
            todayKey = 105L,
        )
        assertEquals(105L, gap.dayKey)
        assertEquals(0, gap.todaySteps)
        assertEquals(90, gap.historyByDay[102L])
        assertEquals(5_000, gap.historyByDay[60L])
        assertNull(gap.historyByDay[-350L])
        assertEquals(755, gap.historyByDay[100L])

        // Backward clock shift preserves today count and re-anchors baseline
        val backward = DailyStepMath.applyReading(
            savedDayKey = 105L,
            savedLastRaw = 9_000f,
            savedTodaySteps = 400,
            savedHistory = gap.historyByDay,
            sensorValue = 9_500f,
            todayKey = 103L,
        )
        assertEquals(103L, backward.dayKey)
        assertEquals(400, backward.todaySteps)
        assertEquals(9_500f, backward.lastRawCounter, 0.01f)
    }

    @Test
    fun effectiveTodayStepsUsesMaxOfSensorAndTodaysNonDemoSessions() {
        val now = 1_750_000_000_000L
        val dayMs = 86_400_000L
        val base = DemoRouteGenerator.buildSampleSession(ActivityMode.RUN, now)
        val sessions = listOf(
            base.copy(id = "today1", startedAtMs = now - 3_600_000L, isDemo = false, steps = 1_200),
            base.copy(id = "today2", startedAtMs = now - 1_200_000L, isDemo = false, steps = 800),
            base.copy(id = "todayDemo", startedAtMs = now - 600_000L, isDemo = true, steps = 9_999),
            base.copy(id = "yesterday", startedAtMs = now - dayMs, isDemo = false, steps = 5_000),
        )
        assertEquals(2_000, DailyStepMath.effectiveTodaySteps(1_500, sessions, nowMs = now))
        assertEquals(3_400, DailyStepMath.effectiveTodaySteps(3_400, sessions, nowMs = now))
        assertEquals(2_000, DailyStepMath.effectiveTodaySteps(-50, sessions, nowMs = now))
    }

    @Test
    fun autoDetectLogicInterpretsTransitionsAndThresholds() {
        val enter = ActivityTransition.ACTIVITY_TRANSITION_ENTER
        val exit = ActivityTransition.ACTIVITY_TRANSITION_EXIT

        assertNull(AutoDetectLogic.interpretTransitions(emptyList()))
        assertNull(AutoDetectLogic.interpretTransitions(listOf(DetectedActivity.STILL to exit)))
        assertEquals(
            AutoDetectSignal.START_WALK,
            AutoDetectLogic.interpretTransitions(listOf(DetectedActivity.WALKING to enter)),
        )
        assertEquals(
            AutoDetectSignal.START_RUN,
            AutoDetectLogic.interpretTransitions(
                listOf(DetectedActivity.WALKING to exit, DetectedActivity.RUNNING to enter)
            ),
        )
        assertEquals(
            AutoDetectSignal.END_ACTIVITY,
            AutoDetectLogic.interpretTransitions(
                listOf(DetectedActivity.WALKING to enter, DetectedActivity.STILL to enter)
            ),
        )
        assertEquals(
            AutoDetectSignal.END_ACTIVITY,
            AutoDetectLogic.interpretTransitions(listOf(DetectedActivity.IN_VEHICLE to enter)),
        )

        val settings = TrackingSettings(
            autoDetectEnabled = true,
            autoDetectMinDurationMin = 3,
            autoDetectMinDistanceMeters = 150,
            autoDetectStopAfterMin = 4,
        )
        assertFalse(AutoDetectLogic.shouldSaveAutoSession(120_000L, 300.0, 10, settings))
        assertFalse(AutoDetectLogic.shouldSaveAutoSession(240_000L, 100.0, 10, settings))
        assertFalse(AutoDetectLogic.shouldSaveAutoSession(240_000L, 300.0, 1, settings))
        assertTrue(AutoDetectLogic.shouldSaveAutoSession(180_000L, 150.0, 2, settings))

        assertEquals(ActivityMode.RUN, AutoDetectLogic.resolveModeForAutoSession(ActivityMode.WALK, 2.8f, 400.0))
        assertEquals(ActivityMode.WALK, AutoDetectLogic.resolveModeForAutoSession(ActivityMode.RUN, 1.3f, 400.0))
        assertEquals(ActivityMode.WALK, AutoDetectLogic.resolveModeForAutoSession(ActivityMode.WALK, 3.0f, 80.0))
        assertEquals(ActivityMode.RUN, AutoDetectLogic.resolveModeForAutoSession(ActivityMode.RUN, 2.0f, 500.0))

        // Auto-stop checks
        val t0 = 1_000_000L
        assertFalse(AutoDetectLogic.shouldAutoStop(t0 + 500_000L, t0, t0, isManuallyPaused = true, settings))
        assertFalse(AutoDetectLogic.shouldAutoStop(t0 + 120_000L, t0, null, isManuallyPaused = false, settings))
        assertTrue(AutoDetectLogic.shouldAutoStop(t0 + 240_000L, t0, null, isManuallyPaused = false, settings))
        // Exit transition shortens wait to 90s when also idle
        assertFalse(AutoDetectLogic.shouldAutoStop(t0 + 60_000L, t0, t0, isManuallyPaused = false, settings))
        assertTrue(AutoDetectLogic.shouldAutoStop(t0 + 90_000L, t0, t0, isManuallyPaused = false, settings))
        // Still moving after stale exit signal -> do not stop
        assertFalse(AutoDetectLogic.shouldAutoStop(t0 + 100_000L, t0 + 80_000L, t0, isManuallyPaused = false, settings))

        // Cooldown after manual dismiss
        assertFalse(AutoDetectLogic.isInCooldown(1_000_000L, 0L))
        assertTrue(AutoDetectLogic.isInCooldown(1_000_000L, 950_000L, cooldownMs = 120_000L))
        assertFalse(AutoDetectLogic.isInCooldown(1_000_000L, 800_000L, cooldownMs = 120_000L))
    }
}
