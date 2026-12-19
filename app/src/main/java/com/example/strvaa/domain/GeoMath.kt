package com.example.strvaa.domain

import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DayActivity
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.ElevationSummary
import com.example.strvaa.model.LocalPoint
import com.example.strvaa.model.PaceZone
import com.example.strvaa.model.PersonalRecords
import com.example.strvaa.model.RecordEntry
import com.example.strvaa.model.RouteInsights
import com.example.strvaa.model.RouteShape
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.SplitRecord
import com.example.strvaa.model.StreakSummary
import com.example.strvaa.model.TrackPoint
import com.example.strvaa.model.ZoneBreakdown
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object GeoMath {
    const val EARTH_RADIUS_METERS = 6_371_000.0
    const val METERS_PER_KM = 1_000.0
    const val METERS_PER_MILE = 1_609.344

    private val COMPASS_DIRECTIONS = arrayOf(
        "N", "NNE", "NE", "ENE",
        "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW",
        "W", "WNW", "NW", "NNW",
    )

    private val COMPASS_FULL_NAMES = arrayOf(
        "North", "North-East", "East", "South-East",
        "South", "South-West", "West", "North-West",
    )

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
        return EARTH_RADIUS_METERS * c
    }

    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return normalizeAngle(deg.toFloat())
    }

    fun normalizeAngle(degrees: Float): Float {
        val mod = degrees % 360f
        return if (mod < 0f) mod + 360f else mod
    }

    fun angleDifference(aDeg: Float, bDeg: Float): Float {
        val diff = ((bDeg - aDeg + 540f) % 360f) - 180f
        return abs(diff)
    }

    fun compassCardinal(bearingDeg: Float): String {
        val index = (((normalizeAngle(bearingDeg) + 11.25f) % 360f) / 22.5f).toInt()
        return COMPASS_DIRECTIONS[index.coerceIn(0, COMPASS_DIRECTIONS.lastIndex)]
    }

    fun compassFullName(bearingDeg: Float): String {
        val index = (((normalizeAngle(bearingDeg) + 22.5f) % 360f) / 45f).toInt()
        return COMPASS_FULL_NAMES[index.coerceIn(0, COMPASS_FULL_NAMES.lastIndex)]
    }

    fun projectToLocalMeters(points: List<TrackPoint>): List<LocalPoint> {
        if (points.isEmpty()) return emptyList()
        val origin = points.first()
        return projectRelativeTo(points, origin.latitude, origin.longitude)
    }

    fun projectRelativeTo(
        points: List<TrackPoint>,
        originLat: Double,
        originLon: Double,
    ): List<LocalPoint> {
        if (points.isEmpty()) return emptyList()
        val cosLat = cos(Math.toRadians(originLat)).coerceAtLeast(0.05)
        return points.map { pt ->
            val x = Math.toRadians(pt.longitude - originLon) * EARTH_RADIUS_METERS * cosLat
            val y = Math.toRadians(pt.latitude - originLat) * EARTH_RADIUS_METERS
            LocalPoint(xMeters = x, yMeters = y)
        }
    }

    fun projectPointRelativeTo(
        lat: Double,
        lon: Double,
        originLat: Double,
        originLon: Double,
    ): LocalPoint {
        val cosLat = cos(Math.toRadians(originLat)).coerceAtLeast(0.05)
        return LocalPoint(
            xMeters = Math.toRadians(lon - originLon) * EARTH_RADIUS_METERS * cosLat,
            yMeters = Math.toRadians(lat - originLat) * EARTH_RADIUS_METERS,
        )
    }

    fun offsetLatLon(
        originLat: Double,
        originLon: Double,
        eastMeters: Double,
        northMeters: Double,
    ): Pair<Double, Double> {
        val cosLat = cos(Math.toRadians(originLat)).coerceAtLeast(0.05)
        val lat = originLat + Math.toDegrees(northMeters / EARTH_RADIUS_METERS)
        val lon = originLon + Math.toDegrees(eastMeters / (EARTH_RADIUS_METERS * cosLat))
        return lat to lon
    }

    /**
     * Web Mercator fractional tile coordinate for OpenStreetMap Slippy tiles at zoom [zoom].
     */
    fun latLonToTileFraction(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
        val n = (1 shl zoom).toDouble()
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val latRad = Math.toRadians(clampedLat)
        val x = (lon + 180.0) / 360.0 * n
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
        return x to y
    }

    fun paceZone(speedMps: Float, mode: ActivityMode): PaceZone {
        val s = speedMps.coerceAtLeast(0f)
        return when (mode) {
            ActivityMode.WALK -> when {
                s < 1.15f -> PaceZone.EASY
                s < 1.45f -> PaceZone.STEADY
                s < 1.75f -> PaceZone.BRISK
                else -> PaceZone.FAST
            }
            ActivityMode.RUN -> when {
                s < 2.50f -> PaceZone.EASY
                s < 3.15f -> PaceZone.STEADY
                s < 3.85f -> PaceZone.BRISK
                else -> PaceZone.FAST
            }
        }
    }

    fun niceScaleMeters(targetMeters: Double): Double {
        if (targetMeters <= 5.0) return 5.0
        val candidates = doubleArrayOf(
            5.0, 10.0, 20.0, 25.0, 50.0, 100.0, 200.0, 250.0, 500.0,
            1_000.0, 2_000.0, 2_500.0, 5_000.0, 10_000.0, 20_000.0, 50_000.0,
        )
        return candidates.minByOrNull { abs(it - targetMeters) } ?: 50_000.0
    }

    fun estimateCalories(distanceMeters: Double, mode: ActivityMode, weightKg: Float = 70f): Int {
        if (distanceMeters <= 0.0 || weightKg <= 0f) return 0
        val km = distanceMeters / METERS_PER_KM
        val factor = when (mode) {
            ActivityMode.RUN -> 1.036
            ActivityMode.WALK -> 0.58
        }
        return (km * weightKg * factor).roundToInt().coerceAtLeast(0)
    }

    fun computeElevation(points: List<TrackPoint>): ElevationSummary {
        if (points.size < 2) {
            return ElevationSummary(false, 0.0, 0.0, 0.0, 0.0, emptyList())
        }
        val raw = points.map { it.altitudeMeters }
        val allZero = raw.all { abs(it) < 0.01 }
        if (allZero) {
            return ElevationSummary(false, 0.0, 0.0, 0.0, 0.0, emptyList())
        }

        // 5-point moving average smooths noisy raw GPS altitude jitter
        val smoothed = DoubleArray(raw.size) { i ->
            var sum = 0.0
            var count = 0
            for (k in max(0, i - 2)..min(raw.lastIndex, i + 2)) {
                sum += raw[k]
                count++
            }
            sum / count
        }

        var gain = 0.0
        var loss = 0.0
        var anchor = smoothed[0]
        val deadband = 1.8
        for (i in 1 until smoothed.size) {
            val diff = smoothed[i] - anchor
            if (diff >= deadband) {
                gain += diff
                anchor = smoothed[i]
            } else if (diff <= -deadband) {
                loss += -diff
                anchor = smoothed[i]
            }
        }
        val minAlt = smoothed.minOrNull() ?: 0.0
        val maxAlt = smoothed.maxOrNull() ?: 0.0
        val hasVariation = (maxAlt - minAlt) >= 0.5 || gain >= 1.0 || loss >= 1.0
        return ElevationSummary(
            hasData = hasVariation,
            gainMeters = gain,
            lossMeters = loss,
            minMeters = minAlt,
            maxMeters = maxAlt,
            smoothedProfile = smoothed.map { it.toFloat() },
        )
    }

    fun computeSplits(points: List<TrackPoint>, unit: DistanceUnit): List<SplitRecord> {
        if (points.size < 2) return emptyList()
        val unitMeters = if (unit == DistanceUnit.KM) METERS_PER_KM else METERS_PER_MILE
        val totalDist = points.last().distanceFromStartMeters
        if (totalDist < unitMeters * 0.2) return emptyList()

        val rawSplits = mutableListOf<SplitRecord>()
        var splitIndex = 1
        var nextBoundary = unitMeters
        var prevDist = 0.0
        var prevAlt = points.first().altitudeMeters
        var accumulatedActiveMs = 0L
        var lastSplitActiveMs = 0L

        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            val segDt = if (curr.segmentIndex == prev.segmentIndex) {
                (curr.timestampMs - prev.timestampMs).coerceAtLeast(0L)
            } else {
                0L
            }
            val startActiveMs = accumulatedActiveMs
            accumulatedActiveMs += segDt
            val segDist = (curr.distanceFromStartMeters - prev.distanceFromStartMeters).coerceAtLeast(0.0)

            while (curr.distanceFromStartMeters >= nextBoundary && segDist > 0.01) {
                val t = ((nextBoundary - prev.distanceFromStartMeters) / segDist).coerceIn(0.0, 1.0)
                val crossActiveMs = startActiveMs + (segDt * t).toLong()
                val crossAlt = prev.altitudeMeters + (curr.altitudeMeters - prev.altitudeMeters) * t
                val splitDur = (crossActiveMs - lastSplitActiveMs).coerceAtLeast(1_000L)
                val splitDist = nextBoundary - prevDist
                rawSplits.add(
                    SplitRecord(
                        index = splitIndex,
                        distanceMeters = splitDist,
                        durationMs = splitDur,
                        avgSpeedMps = (splitDist / (splitDur / 1000.0)).toFloat(),
                        elevationDeltaMeters = crossAlt - prevAlt,
                        isPartial = false,
                        isFastest = false,
                    )
                )
                splitIndex++
                prevDist = nextBoundary
                prevAlt = crossAlt
                lastSplitActiveMs = crossActiveMs
                nextBoundary += unitMeters
            }
        }

        val remainder = totalDist - prevDist
        if (remainder >= unitMeters * 0.12 && accumulatedActiveMs > lastSplitActiveMs + 1_000L) {
            val splitDur = (accumulatedActiveMs - lastSplitActiveMs).coerceAtLeast(1_000L)
            rawSplits.add(
                SplitRecord(
                    index = splitIndex,
                    distanceMeters = remainder,
                    durationMs = splitDur,
                    avgSpeedMps = (remainder / (splitDur / 1000.0)).toFloat(),
                    elevationDeltaMeters = points.last().altitudeMeters - prevAlt,
                    isPartial = true,
                    isFastest = false,
                )
            )
        }

        val fastestFull = rawSplits.filterNot { it.isPartial }.maxByOrNull { it.avgSpeedMps }
        return rawSplits.map { split ->
            split.copy(isFastest = fastestFull != null && split.index == fastestFull.index)
        }
    }

    /**
     * Sliding-window search for the fastest contiguous [targetMeters] segment along [points].
     */
    fun computeBestSegmentTimeMs(points: List<TrackPoint>, targetMeters: Double): Long? {
        if (points.size < 2 || points.last().distanceFromStartMeters < targetMeters) return null
        val activeMs = LongArray(points.size)
        for (i in 1 until points.size) {
            val dt = if (points[i].segmentIndex == points[i - 1].segmentIndex) {
                (points[i].timestampMs - points[i - 1].timestampMs).coerceAtLeast(0L)
            } else {
                0L
            }
            activeMs[i] = activeMs[i - 1] + dt
        }

        var best = Long.MAX_VALUE
        var right = 1
        for (left in 0 until points.lastIndex) {
            val targetDist = points[left].distanceFromStartMeters + targetMeters
            while (right < points.size && points[right].distanceFromStartMeters < targetDist) {
                right++
            }
            if (right >= points.size) break
            val prev = points[right - 1]
            val curr = points[right]
            val span = (curr.distanceFromStartMeters - prev.distanceFromStartMeters).coerceAtLeast(0.01)
            val t = ((targetDist - prev.distanceFromStartMeters) / span).coerceIn(0.0, 1.0)
            val endMs = activeMs[right - 1] + ((activeMs[right] - activeMs[right - 1]) * t).toLong()
            val dur = endMs - activeMs[left]
            if (dur in 1_000L until best) {
                best = dur
            }
        }
        return if (best == Long.MAX_VALUE) null else best
    }

    fun computePersonalRecords(sessions: List<RunSession>): PersonalRecords {
        val real = sessions.filterNot { it.isDemo }
        val pool = real.ifEmpty { sessions }
        val demoOnly = real.isEmpty() && sessions.isNotEmpty()
        if (pool.isEmpty()) return PersonalRecords()

        val longest = pool.maxByOrNull { it.distanceMeters }
            ?.takeIf { it.distanceMeters > 0.0 }
            ?.let { RecordEntry(it.id, it.title, it.distanceMeters) }

        val fastestAvg = pool.filter { it.distanceMeters >= 200.0 && it.avgSpeedMps > 0.25f }
            .maxByOrNull { it.avgSpeedMps }
            ?.let { RecordEntry(it.id, it.title, it.avgSpeedMps.toDouble()) }

        var best1k: RecordEntry? = null
        var best5k: RecordEntry? = null
        for (s in pool) {
            val t1k = computeBestSegmentTimeMs(s.points, 1_000.0)
            if (t1k != null && (best1k == null || t1k < best1k.value)) {
                best1k = RecordEntry(s.id, s.title, t1k.toDouble())
            }
            val t5k = computeBestSegmentTimeMs(s.points, 5_000.0)
            if (t5k != null && (best5k == null || t5k < best5k.value)) {
                best5k = RecordEntry(s.id, s.title, t5k.toDouble())
            }
        }

        val mostSteps = pool.maxByOrNull { it.steps }
            ?.takeIf { it.steps > 0 }
            ?.let { RecordEntry(it.id, it.title, it.steps.toDouble()) }

        val totalCal = pool.sumOf { s ->
            if (s.calories > 0) s.calories else estimateCalories(s.distanceMeters, s.mode)
        }

        return PersonalRecords(
            longestDistance = longest,
            fastestAvgSpeed = fastestAvg,
            fastest1KmMs = best1k,
            fastest5KmMs = best5k,
            mostSteps = mostSteps,
            totalCalories = totalCal,
            includesDemoOnly = demoOnly,
        )
    }

    fun computeStreaks(sessions: List<RunSession>, nowMs: Long = System.currentTimeMillis()): StreakSummary {
        val activeSessions = sessions.filter { it.distanceMeters >= 50.0 || it.steps >= 50 }
        val byDay = HashMap<Long, Pair<Double, Int>>()
        for (s in activeSessions) {
            val key = dayKey(s.startedAtMs)
            val prev = byDay[key] ?: (0.0 to 0)
            byDay[key] = (prev.first + s.distanceMeters) to (prev.second + 1)
        }

        val todayKey = dayKey(nowMs)
        var currentStreak = 0
        var cursor = if (byDay.containsKey(todayKey)) todayKey else todayKey - 1L
        while (byDay.containsKey(cursor)) {
            currentStreak++
            cursor -= 1L
        }

        val sortedDays = byDay.keys.sorted()
        var bestStreak = 0
        var run = 0
        var prevDay: Long? = null
        for (d in sortedDays) {
            run = if (prevDay != null && d == prevDay + 1L) run + 1 else 1
            if (run > bestStreak) bestStreak = run
            prevDay = d
        }

        // Rolling 7-day window (including today) for weekly goal
        var weeklyDist = 0.0
        var weeklyCount = 0
        for (offset in 0..6) {
            val entry = byDay[todayKey - offset]
            if (entry != null) {
                weeklyDist += entry.first
                weeklyCount += entry.second
            }
        }

        // 35-day (5-week) calendar grid ending today
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val calendarDays = ArrayList<DayActivity>(35)
        for (offset in 34 downTo 0) {
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val k = dayKey(c.timeInMillis)
            val entry = byDay[k] ?: (0.0 to 0)
            calendarDays.add(
                DayActivity(
                    dayKey = k,
                    label = String.format(Locale.US, "%d", c.get(Calendar.DAY_OF_MONTH)),
                    distanceMeters = entry.first,
                    sessionCount = entry.second,
                    isToday = offset == 0,
                )
            )
        }

        return StreakSummary(
            currentStreakDays = currentStreak,
            bestStreakDays = bestStreak,
            weeklyDistanceMeters = weeklyDist,
            weeklySessionsCount = weeklyCount,
            calendarDays = calendarDays,
        )
    }

    fun localDayKey(epochMs: Long): Long = dayKey(epochMs)

    private fun dayKey(epochMs: Long): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = epochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return (c.timeInMillis + c.timeZone.getOffset(c.timeInMillis)) / 86_400_000L
    }

    /**
     * Picks the largest geographic cluster of sessions within [radiusMeters] so a single
     * far-away route (like a demo in another city) doesn't shrink the heatmap to a dot.
     */
    fun dominantGeographicCluster(
        sessions: List<RunSession>,
        radiusMeters: Double = 25_000.0,
    ): List<RunSession> {
        val withPts = sessions.filter { it.points.size >= 2 }
        if (withPts.size <= 1) return withPts
        var best = listOf(withPts.first())
        for (anchor in withPts) {
            val a = anchor.points.first()
            val group = withPts.filter { s ->
                val p = s.points.first()
                distanceMeters(a.latitude, a.longitude, p.latitude, p.longitude) <= radiusMeters
            }
            if (group.size > best.size || (group.size == best.size && !anchor.isDemo && best.first().isDemo)) {
                best = group
            }
        }
        return best
    }

    fun analyzeRoute(points: List<TrackPoint>, mode: ActivityMode): RouteInsights {
        if (points.size < 2) {
            return RouteInsights(
                shape = RouteShape.SHORT,
                maxDisplacementMeters = 0.0,
                maxDisplacementBearingDeg = 0f,
                endToStartMeters = 0.0,
                netBearingDeg = 0f,
                dominantHeadingDeg = 0f,
                turnCount = 0,
                zoneBreakdown = ZoneBreakdown(),
            )
        }

        val start = points.first()
        val end = points.last()
        val projected = projectToLocalMeters(points)

        var maxDisp = 0.0
        var maxDispIndex = 0
        for (i in 1 until projected.size) {
            val d = hypot(projected[i].xMeters, projected[i].yMeters)
            if (d > maxDisp) {
                maxDisp = d
                maxDispIndex = i
            }
        }

        val furthest = points[maxDispIndex]
        val maxDispBearing = bearingDegrees(start.latitude, start.longitude, furthest.latitude, furthest.longitude)
        val endToStart = distanceMeters(start.latitude, start.longitude, end.latitude, end.longitude)
        val netBearing = bearingDegrees(start.latitude, start.longitude, end.latitude, end.longitude)
        val totalDistance = end.distanceFromStartMeters

        val shape = classifyShape(
            projected = projected,
            maxDisp = maxDisp,
            maxDispIndex = maxDispIndex,
            endToStart = endToStart,
            totalDistance = totalDistance,
        )

        var sumSin = 0.0
        var sumCos = 0.0
        var easyDist = 0.0
        var steadyDist = 0.0
        var briskDist = 0.0
        var fastDist = 0.0

        var turns = 0
        var anchorHeading: Float? = null
        var distSinceTurn = 0.0
        var distSinceHeadingAnchor = 0.0

        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            if (curr.segmentIndex != prev.segmentIndex) {
                anchorHeading = null
                distSinceHeadingAnchor = 0.0
                continue
            }
            val segDist = (curr.distanceFromStartMeters - prev.distanceFromStartMeters).coerceAtLeast(0.0)
            if (segDist <= 0.1) continue

            val segBearing = bearingDegrees(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
            val rad = Math.toRadians(segBearing.toDouble())
            sumSin += sin(rad) * segDist
            sumCos += cos(rad) * segDist

            when (paceZone(curr.speedMps, mode)) {
                PaceZone.EASY -> easyDist += segDist
                PaceZone.STEADY -> steadyDist += segDist
                PaceZone.BRISK -> briskDist += segDist
                PaceZone.FAST -> fastDist += segDist
            }

            distSinceTurn += segDist
            distSinceHeadingAnchor += segDist
            if (distSinceHeadingAnchor >= 12.0) {
                val prevHeading = anchorHeading
                if (prevHeading != null && distSinceTurn >= 25.0) {
                    if (angleDifference(prevHeading, segBearing) >= 48f) {
                        turns += 1
                        distSinceTurn = 0.0
                        anchorHeading = segBearing
                        distSinceHeadingAnchor = 0.0
                    } else if (angleDifference(prevHeading, segBearing) < 20f) {
                        anchorHeading = segBearing
                        distSinceHeadingAnchor = 0.0
                    }
                } else if (prevHeading == null) {
                    anchorHeading = segBearing
                    distSinceHeadingAnchor = 0.0
                }
            }
        }

        val dominantHeading = if (hypot(sumSin, sumCos) > 1e-3) {
            normalizeAngle(Math.toDegrees(atan2(sumSin, sumCos)).toFloat())
        } else {
            netBearing
        }

        val zoneTotal = easyDist + steadyDist + briskDist + fastDist
        val breakdown = if (zoneTotal > 0.0) {
            ZoneBreakdown(
                easy = (easyDist / zoneTotal).toFloat(),
                steady = (steadyDist / zoneTotal).toFloat(),
                brisk = (briskDist / zoneTotal).toFloat(),
                fast = (fastDist / zoneTotal).toFloat(),
            )
        } else {
            ZoneBreakdown()
        }

        return RouteInsights(
            shape = shape,
            maxDisplacementMeters = maxDisp,
            maxDisplacementBearingDeg = maxDispBearing,
            endToStartMeters = endToStart,
            netBearingDeg = netBearing,
            dominantHeadingDeg = dominantHeading,
            turnCount = turns,
            zoneBreakdown = breakdown,
        )
    }

    private fun classifyShape(
        projected: List<LocalPoint>,
        maxDisp: Double,
        maxDispIndex: Int,
        endToStart: Double,
        totalDistance: Double,
    ): RouteShape {
        if (totalDistance < 60.0 || maxDisp < 20.0) return RouteShape.SHORT

        val closeThreshold = max(45.0, totalDistance * 0.14)
        if (endToStart > closeThreshold) return RouteShape.POINT_TO_POINT

        val axis = projected[maxDispIndex]
        val axisLen = hypot(axis.xMeters, axis.yMeters).coerceAtLeast(1.0)
        val ux = axis.xMeters / axisLen
        val uy = axis.yMeters / axisLen

        var minPerp = 0.0
        var maxPerp = 0.0
        for (pt in projected) {
            val perp = -uy * pt.xMeters + ux * pt.yMeters
            minPerp = min(minPerp, perp)
            maxPerp = max(maxPerp, perp)
        }
        val perpSpread = maxPerp - minPerp
        return if (perpSpread / maxDisp < 0.24) RouteShape.OUT_AND_BACK else RouteShape.LOOP
    }

    fun sliceByProgress(points: List<TrackPoint>, progress: Float): List<TrackPoint> {
        val clamped = progress.coerceIn(0f, 1f)
        if (points.size <= 1 || clamped >= 0.999f) return points
        val total = points.last().distanceFromStartMeters
        if (total <= 0.1) {
            val count = max(1, (points.size * clamped).toInt())
            return points.take(count)
        }
        val targetDist = total * clamped
        val result = ArrayList<TrackPoint>(points.size)
        result.add(points.first())
        for (i in 1 until points.size) {
            val curr = points[i]
            val prev = points[i - 1]
            if (curr.distanceFromStartMeters <= targetDist) {
                result.add(curr)
            } else {
                val span = curr.distanceFromStartMeters - prev.distanceFromStartMeters
                if (span > 0.01 && curr.segmentIndex == prev.segmentIndex) {
                    val t = ((targetDist - prev.distanceFromStartMeters) / span).coerceIn(0.0, 1.0)
                    result.add(
                        curr.copy(
                            latitude = prev.latitude + (curr.latitude - prev.latitude) * t,
                            longitude = prev.longitude + (curr.longitude - prev.longitude) * t,
                            altitudeMeters = prev.altitudeMeters + (curr.altitudeMeters - prev.altitudeMeters) * t,
                            timestampMs = prev.timestampMs + ((curr.timestampMs - prev.timestampMs) * t).toLong(),
                            distanceFromStartMeters = targetDist,
                        )
                    )
                }
                break
            }
        }
        return result
    }

    fun recomputeDistancesAndBearings(rawPoints: List<TrackPoint>): List<TrackPoint> {
        if (rawPoints.isEmpty()) return emptyList()
        val result = ArrayList<TrackPoint>(rawPoints.size)
        var cumulative = 0.0
        for (i in rawPoints.indices) {
            val curr = rawPoints[i]
            if (i == 0) {
                result.add(curr.copy(distanceFromStartMeters = 0.0))
            } else {
                val prev = result.last()
                val step = if (curr.segmentIndex == prev.segmentIndex) {
                    distanceMeters(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
                } else {
                    0.0
                }
                cumulative += step
                val dtSec = ((curr.timestampMs - prev.timestampMs) / 1000.0).coerceAtLeast(0.0)
                val speed = if (curr.speedMps > 0.1f) {
                    curr.speedMps
                } else if (dtSec > 0.5 && step > 0.0) {
                    (step / dtSec).toFloat().coerceIn(0f, 12f)
                } else {
                    prev.speedMps
                }
                val bearing = if (step >= 1.5) {
                    bearingDegrees(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
                } else {
                    prev.bearingDeg
                }
                result.add(
                    curr.copy(
                        distanceFromStartMeters = cumulative,
                        speedMps = speed,
                        bearingDeg = bearing,
                    )
                )
            }
        }
        return result
    }

    /**
     * Trims a [RunSession] to the inclusive [startFraction]..[endFraction] range of its points
     * (by index/distance), recomputing distances, duration, average/max speed, calories, steps,
     * and keeping pins that fall within the trimmed window.
     */
    fun trimSession(
        session: RunSession,
        startFraction: Float,
        endFraction: Float,
        weightKg: Float = 70f,
    ): RunSession {
        val pts = session.points
        if (pts.size < 3) return session
        val sFrac = startFraction.coerceIn(0f, 0.95f)
        val eFrac = endFraction.coerceIn((sFrac + 0.02f).coerceAtMost(1f), 1f)
        val startIdx = (sFrac * (pts.lastIndex)).toInt().coerceIn(0, pts.lastIndex - 1)
        val endIdx = (eFrac * (pts.lastIndex)).toInt().coerceIn(startIdx + 1, pts.lastIndex)
        if (startIdx == 0 && endIdx == pts.lastIndex) return session

        val sliced = pts.subList(startIdx, endIdx + 1)
        val recomputed = recomputeDistancesAndBearings(sliced)
        val newDist = recomputed.lastOrNull()?.distanceFromStartMeters ?: 0.0
        val newStartMs = recomputed.first().timestampMs
        val newEndMs = recomputed.last().timestampMs
        val rawSpanMs = (newEndMs - newStartMs).coerceAtLeast(0L)
        val origSpanMs = (pts.last().timestampMs - pts.first().timestampMs).coerceAtLeast(1L)
        val newDurationMs = if (rawSpanMs > 0L && session.durationMs > 0L) {
            ((session.durationMs.toDouble() * rawSpanMs) / origSpanMs).toLong().coerceAtLeast(1_000L)
        } else {
            rawSpanMs.coerceAtLeast(1_000L)
        }
        val newAvgSpeed = if (newDurationMs >= 1_000L && newDist > 0.0) {
            (newDist / (newDurationMs / 1000.0)).toFloat()
        } else {
            0f
        }
        val newMaxSpeed = recomputed.maxOfOrNull { it.speedMps } ?: 0f
        val distRatio = if (session.distanceMeters > 1.0) {
            (newDist / session.distanceMeters).coerceIn(0.0, 1.0)
        } else {
            (recomputed.size.toDouble() / pts.size).coerceIn(0.0, 1.0)
        }
        val newSteps = if (session.steps > 0) (session.steps * distRatio).toInt() else 0
        val keptPins = session.pins.filter { pin ->
            pin.timestampMs in newStartMs..newEndMs
        }.map { pin ->
            val offsetDist = (pin.distanceFromStartMeters - pts[startIdx].distanceFromStartMeters).coerceAtLeast(0.0)
            pin.copy(distanceFromStartMeters = offsetDist)
        }
        return session.copy(
            startedAtMs = newStartMs,
            endedAtMs = newEndMs,
            durationMs = newDurationMs,
            distanceMeters = newDist,
            avgSpeedMps = newAvgSpeed,
            maxSpeedMps = newMaxSpeed,
            points = recomputed,
            steps = newSteps,
            calories = estimateCalories(newDist, session.mode, weightKg),
            pins = keptPins,
        )
    }

    /**
     * Masks leading and trailing GPS coordinates for sharing/export according to [privacyZone].
     * - If [privacyZone.hasHomeAnchor] is true, strips consecutive points from the start and end
     *   that lie within [privacyZone.radiusMeters] of the saved home anchor.
     * - Otherwise (when enabled without a home coordinate), strips the first and last
     *   [privacyZone.radiusMeters] along the route distance.
     * Always leaves at least 2 points untouched if the route is shorter than the mask radius.
     */
    fun applyPrivacyZone(
        session: RunSession,
        privacyZone: com.example.strvaa.model.PrivacyZone,
    ): RunSession {
        if (!privacyZone.enabled || session.isIndoor || session.points.size < 4) return session
        val pts = session.points
        val radius = privacyZone.radiusMeters.coerceIn(50, 1_000).toDouble()

        var startIdx = 0
        var endIdx = pts.lastIndex

        if (privacyZone.hasHomeAnchor) {
            while (startIdx < endIdx - 1 &&
                distanceMeters(pts[startIdx].latitude, pts[startIdx].longitude, privacyZone.latitude, privacyZone.longitude) <= radius
            ) {
                startIdx++
            }
            while (endIdx > startIdx + 1 &&
                distanceMeters(pts[endIdx].latitude, pts[endIdx].longitude, privacyZone.latitude, privacyZone.longitude) <= radius
            ) {
                endIdx--
            }
        } else {
            val totalDist = pts.last().distanceFromStartMeters
            if (totalDist <= radius * 2.2) return session
            while (startIdx < endIdx - 1 && pts[startIdx].distanceFromStartMeters < radius) {
                startIdx++
            }
            while (endIdx > startIdx + 1 && (totalDist - pts[endIdx].distanceFromStartMeters) < radius) {
                endIdx--
            }
        }

        if (startIdx == 0 && endIdx == pts.lastIndex) return session
        val maskedPoints = pts.subList(startIdx, endIdx + 1)
        val keptPins = session.pins.filter { pin ->
            val insideHome = privacyZone.hasHomeAnchor &&
                distanceMeters(pin.latitude, pin.longitude, privacyZone.latitude, privacyZone.longitude) <= radius
            !insideHome && pin.timestampMs in maskedPoints.first().timestampMs..maskedPoints.last().timestampMs
        }
        return session.copy(
            points = maskedPoints,
            pins = keptPins,
        )
    }

    /**
     * Filters sessions for a [com.example.strvaa.model.CollagePeriod] (excluding demos unless only demos exist).
     */
    fun sessionsForCollagePeriod(
        sessions: List<RunSession>,
        period: com.example.strvaa.model.CollagePeriod,
        nowMs: Long = System.currentTimeMillis(),
    ): List<RunSession> {
        val real = sessions.filter { !it.isDemo && it.points.size >= 2 }
        val pool = real.ifEmpty { sessions.filter { it.points.size >= 2 } }
        if (pool.isEmpty()) return emptyList()
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val curYear = cal.get(Calendar.YEAR)
        val curMonth = cal.get(Calendar.MONTH)
        val cutoff30 = nowMs - 30L * 86_400_000L
        return pool.filter { s ->
            when (period) {
                com.example.strvaa.model.CollagePeriod.ALL_TIME -> true
                com.example.strvaa.model.CollagePeriod.LAST_30_DAYS -> s.startedAtMs >= cutoff30
                com.example.strvaa.model.CollagePeriod.THIS_MONTH -> {
                    val sc = Calendar.getInstance().apply { timeInMillis = s.startedAtMs }
                    sc.get(Calendar.YEAR) == curYear && sc.get(Calendar.MONTH) == curMonth
                }
                com.example.strvaa.model.CollagePeriod.THIS_YEAR -> {
                    val sc = Calendar.getInstance().apply { timeInMillis = s.startedAtMs }
                    sc.get(Calendar.YEAR) == curYear
                }
            }
        }
    }
}

class LocationFilter(
    private val maxAccuracyMeters: Float = 35f,
    private val maxInitialAccuracyMeters: Float = 65f,
    private val minStepMeters: Double = 2.5,
    private val maxSpeedMps: Double = 13.0,
) {
    private var smoothedSpeedMps: Float = 0f

    fun reset() {
        smoothedSpeedMps = 0f
    }

    fun accept(
        latitude: Double,
        longitude: Double,
        timestampMs: Long,
        reportedSpeedMps: Float?,
        reportedBearingDeg: Float?,
        accuracyMeters: Float,
        altitudeMeters: Double,
        lastPoint: TrackPoint?,
        segmentIndex: Int,
        isNewSegment: Boolean,
    ): TrackPoint? {
        if (lastPoint == null) {
            if (accuracyMeters > maxInitialAccuracyMeters) return null
            val speed = (reportedSpeedMps ?: 0f).coerceIn(0f, maxSpeedMps.toFloat())
            smoothedSpeedMps = speed
            return TrackPoint(
                latitude = latitude,
                longitude = longitude,
                timestampMs = timestampMs,
                speedMps = speed,
                bearingDeg = GeoMath.normalizeAngle(reportedBearingDeg ?: 0f),
                accuracyMeters = accuracyMeters,
                altitudeMeters = altitudeMeters,
                distanceFromStartMeters = 0.0,
                segmentIndex = segmentIndex,
            )
        }

        if (timestampMs <= lastPoint.timestampMs) return null
        if (accuracyMeters > maxAccuracyMeters) return null

        val stepMeters = GeoMath.distanceMeters(
            lastPoint.latitude, lastPoint.longitude,
            latitude, longitude,
        )

        if (isNewSegment) {
            val speed = (reportedSpeedMps ?: 0f).coerceIn(0f, maxSpeedMps.toFloat())
            smoothedSpeedMps = speed
            return TrackPoint(
                latitude = latitude,
                longitude = longitude,
                timestampMs = timestampMs,
                speedMps = speed,
                bearingDeg = reportedBearingDeg?.let(GeoMath::normalizeAngle) ?: lastPoint.bearingDeg,
                accuracyMeters = accuracyMeters,
                altitudeMeters = altitudeMeters,
                distanceFromStartMeters = lastPoint.distanceFromStartMeters,
                segmentIndex = segmentIndex,
            )
        }

        val adaptiveMinStep = max(minStepMeters, min(6.0, accuracyMeters * 0.45))
        if (stepMeters < adaptiveMinStep) return null

        val dtSec = (timestampMs - lastPoint.timestampMs) / 1000.0
        val derivedSpeed = stepMeters / dtSec
        if (derivedSpeed > maxSpeedMps) return null

        val rawSpeed = if (reportedSpeedMps != null && reportedSpeedMps > 0.2f && reportedSpeedMps <= maxSpeedMps) {
            reportedSpeedMps
        } else {
            derivedSpeed.toFloat()
        }
        smoothedSpeedMps = if (smoothedSpeedMps <= 0.05f) {
            rawSpeed
        } else {
            smoothedSpeedMps * 0.6f + rawSpeed * 0.4f
        }

        val bearing = if (stepMeters >= 3.0) {
            GeoMath.bearingDegrees(lastPoint.latitude, lastPoint.longitude, latitude, longitude)
        } else {
            reportedBearingDeg?.let(GeoMath::normalizeAngle) ?: lastPoint.bearingDeg
        }

        return TrackPoint(
            latitude = latitude,
            longitude = longitude,
            timestampMs = timestampMs,
            speedMps = smoothedSpeedMps,
            bearingDeg = bearing,
            accuracyMeters = accuracyMeters,
            altitudeMeters = altitudeMeters,
            distanceFromStartMeters = lastPoint.distanceFromStartMeters + stepMeters,
            segmentIndex = segmentIndex,
        )
    }
}
