package com.example.strvaa.domain

import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DistanceUnit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object Formatters {

    fun formatDistanceValue(meters: Double, unit: DistanceUnit): String {
        val converted = when (unit) {
            DistanceUnit.KM -> meters / GeoMath.METERS_PER_KM
            DistanceUnit.MI -> meters / GeoMath.METERS_PER_MILE
        }
        return if (converted >= 100.0) {
            String.format(Locale.getDefault(), "%.1f", converted)
        } else {
            String.format(Locale.getDefault(), "%.2f", converted)
        }
    }

    fun formatDistance(meters: Double, unit: DistanceUnit): String {
        return "${formatDistanceValue(meters, unit)} ${unit.shortLabel}"
    }

    fun formatShortMeters(meters: Double, unit: DistanceUnit): String {
        return when (unit) {
            DistanceUnit.KM -> if (meters < 1_000.0) {
                "${meters.roundToInt()} m"
            } else if (meters % 1_000.0 < 1.0) {
                "${(meters / 1_000.0).roundToInt()} km"
            } else {
                String.format(Locale.getDefault(), "%.1f km", meters / 1_000.0)
            }
            DistanceUnit.MI -> {
                val feet = meters * 3.28084
                if (feet < 1_000.0) {
                    "${feet.roundToInt()} ft"
                } else {
                    String.format(Locale.getDefault(), "%.2f mi", meters / GeoMath.METERS_PER_MILE)
                }
            }
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L)) / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatPace(speedMps: Float, unit: DistanceUnit): String {
        if (speedMps < 0.25f) return "--:--"
        val unitMeters = when (unit) {
            DistanceUnit.KM -> GeoMath.METERS_PER_KM
            DistanceUnit.MI -> GeoMath.METERS_PER_MILE
        }
        val secondsPerUnit = (unitMeters / speedMps).roundToInt()
        if (secondsPerUnit > 3_599) return "--:--"
        val mins = secondsPerUnit / 60
        val secs = secondsPerUnit % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun formatSpeed(speedMps: Float, unit: DistanceUnit): String {
        val value = when (unit) {
            DistanceUnit.KM -> speedMps * 3.6f
            DistanceUnit.MI -> speedMps * 2.2369363f
        }
        return String.format(Locale.getDefault(), "%.1f", value.coerceAtLeast(0f))
    }

    fun formatDateTime(epochMs: Long): String {
        val formatter = SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault())
        return formatter.format(Date(epochMs))
    }

    fun formatDateShort(epochMs: Long): String {
        val formatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        return formatter.format(Date(epochMs))
    }

    fun defaultSessionTitle(mode: ActivityMode, epochMs: Long, isDemo: Boolean = false): String {
        val calendar = Calendar.getInstance().apply { timeInMillis = epochMs }
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val part = when (hour) {
            in 5..11 -> "Morning"
            in 12..16 -> "Afternoon"
            in 17..20 -> "Evening"
            else -> "Night"
        }
        val suffix = if (isDemo) " (Demo)" else ""
        return "$part ${mode.label}$suffix"
    }

    fun formatBearing(bearingDeg: Float): String {
        val deg = GeoMath.normalizeAngle(bearingDeg).roundToInt() % 360
        return "${GeoMath.compassCardinal(bearingDeg)} · $deg°"
    }

    fun formatMilestoneLabel(meters: Double, unit: DistanceUnit): String {
        val converted = when (unit) {
            DistanceUnit.KM -> meters / GeoMath.METERS_PER_KM
            DistanceUnit.MI -> meters / GeoMath.METERS_PER_MILE
        }
        return if (converted < 1.0 && unit == DistanceUnit.KM) {
            "${meters.roundToInt()}m"
        } else if (kotlin.math.abs(converted - converted.roundToInt()) < 0.05) {
            "${converted.roundToInt()}${unit.shortLabel}"
        } else {
            String.format(Locale.US, "%.1f", converted)
        }
    }
}
