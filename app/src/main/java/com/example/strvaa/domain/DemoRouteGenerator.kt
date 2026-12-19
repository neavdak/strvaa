package com.example.strvaa.domain

import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.ActivityMood
import com.example.strvaa.model.PinType
import com.example.strvaa.model.RoutePin
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.TrackPoint
import com.example.strvaa.model.WeatherTag
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

object DemoRouteGenerator {

    private const val ORIGIN_LAT = 37.7694
    private const val ORIGIN_LON = -122.4862

    fun generateWaypoints(mode: ActivityMode, totalSteps: Int = 72): List<Pair<Double, Double>> {
        val raw = ArrayList<Pair<Double, Double>>(totalSteps + 1)
        val scale = if (mode == ActivityMode.RUN) 1.0 else 0.72
        val startX = 165.0 * cos(-PI / 2.0) + 42.0 * sin(-PI) - 22.0 * cos(-3.0 * PI / 2.0)
        val startY = 128.0 * sin(-PI / 2.0) + 52.0 * cos(-PI) + 18.0 * sin(-2.0 * PI)
        for (i in 0..totalSteps) {
            val t = i.toDouble() / totalSteps.toDouble()
            val angle = t * 2.0 * PI - PI / 2.0
            val baseX = 165.0 * cos(angle) + 42.0 * sin(2.0 * angle) - 22.0 * cos(3.0 * angle)
            val baseY = 128.0 * sin(angle) + 52.0 * cos(2.0 * angle) + 18.0 * sin(4.0 * angle)
            raw.add(((baseX - startX) * scale) to ((baseY - startY) * scale))
        }
        return raw
    }

    fun speedForProgress(progress: Float, mode: ActivityMode): Float {
        val wave = (
            0.5 +
                0.30 * sin(progress * 2.0 * PI - 0.6) +
                0.20 * cos(progress * 6.0 * PI)
            ).toFloat().coerceIn(0f, 1f)
        return when (mode) {
            ActivityMode.WALK -> 1.0f + wave * 0.95f
            ActivityMode.RUN -> 2.25f + wave * 1.95f
        }
    }

    fun altitudeForProgress(progress: Float): Double {
        return 26.0 + 22.0 * sin(progress * PI) + 7.5 * sin(progress * 4.0 * PI)
    }

    fun buildSampleSession(
        mode: ActivityMode = ActivityMode.RUN,
        startedAtMs: Long = System.currentTimeMillis() - 480_000L,
    ): RunSession {
        val waypoints = generateWaypoints(mode)
        val points = ArrayList<TrackPoint>(waypoints.size)
        var cumulativeDist = 0.0
        var elapsedMs = 0L
        var maxSpeed = 0f

        for (i in waypoints.indices) {
            val east = waypoints[i].first
            val north = waypoints[i].second
            val ll = GeoMath.offsetLatLon(ORIGIN_LAT, ORIGIN_LON, east, north)
            val progress = i.toFloat() / waypoints.lastIndex.coerceAtLeast(1)
            val speed = speedForProgress(progress, mode)
            val bearing = if (i == 0) {
                GeoMath.normalizeAngle(
                    Math.toDegrees(atan2(waypoints[1].first - east, waypoints[1].second - north)).toFloat()
                )
            } else {
                val prev = points.last()
                val step = hypot(east - waypoints[i - 1].first, north - waypoints[i - 1].second)
                cumulativeDist += step
                elapsedMs += ((step / speed.coerceAtLeast(0.5f)) * 1000.0).toLong()
                GeoMath.bearingDegrees(prev.latitude, prev.longitude, ll.first, ll.second)
            }
            if (speed > maxSpeed) maxSpeed = speed
            points.add(
                TrackPoint(
                    latitude = ll.first,
                    longitude = ll.second,
                    timestampMs = startedAtMs + elapsedMs,
                    speedMps = speed,
                    bearingDeg = bearing,
                    accuracyMeters = 4f,
                    altitudeMeters = altitudeForProgress(progress),
                    distanceFromStartMeters = cumulativeDist,
                    segmentIndex = 0,
                )
            )
        }
        val avgSpeed = if (elapsedMs > 0L) (cumulativeDist / (elapsedMs / 1000.0)).toFloat() else 0f
        val stride = if (mode == ActivityMode.RUN) 1.05 else 0.72
        val steps = (cumulativeDist / stride).roundToInt()
        val pWater = points[points.size / 3]
        val pView = points[(points.size * 2) / 3]
        val pins = listOf(
            RoutePin("demo-p1", "Water fountain", PinType.WATER, pWater.latitude, pWater.longitude, pWater.timestampMs, pWater.distanceFromStartMeters),
            RoutePin("demo-p2", "Hill overlook", PinType.VIEW, pView.latitude, pView.longitude, pView.timestampMs, pView.distanceFromStartMeters),
        )
        return RunSession(
            id = "sample-preview",
            title = "Park Loop ${mode.label}",
            mode = mode,
            startedAtMs = startedAtMs,
            endedAtMs = startedAtMs + elapsedMs,
            durationMs = elapsedMs,
            distanceMeters = cumulativeDist,
            avgSpeedMps = avgSpeed,
            maxSpeedMps = maxSpeed,
            points = points,
            isDemo = true,
            steps = steps,
            calories = GeoMath.estimateCalories(cumulativeDist, mode),
            notes = "Felt strong along the upper loop.",
            mood = ActivityMood.GREAT,
            weather = WeatherTag.COOL,
            pins = pins,
        )
    }

    fun toLatLon(eastMeters: Double, northMeters: Double): Pair<Double, Double> {
        return GeoMath.offsetLatLon(ORIGIN_LAT, ORIGIN_LON, eastMeters, northMeters)
    }
}
