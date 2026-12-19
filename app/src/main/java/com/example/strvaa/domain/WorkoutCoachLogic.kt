package com.example.strvaa.domain

import com.example.strvaa.model.ActiveWorkoutStatus
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.IntervalPhase
import com.example.strvaa.model.WorkoutPlan
import com.example.strvaa.model.WorkoutPlanType
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure, testable evaluation of goal and interval workouts during live tracking.
 */
object WorkoutCoachLogic {

    fun evaluate(
        plan: WorkoutPlan,
        distanceMeters: Double,
        elapsedMs: Long,
        currentSpeedMps: Float,
        avgSpeedMps: Float,
        unit: DistanceUnit,
    ): ActiveWorkoutStatus? {
        if (!plan.isActivePlan) return null

        return when (plan.type) {
            WorkoutPlanType.NONE -> null

            WorkoutPlanType.DISTANCE_GOAL -> {
                val target = plan.targetDistanceMeters.coerceAtLeast(100.0)
                val fraction = (distanceMeters / target).toFloat().coerceIn(0f, 1f)
                val remaining = (target - distanceMeters).coerceAtLeast(0.0)
                val complete = distanceMeters >= target
                val headline = if (complete) {
                    "Goal reached!"
                } else {
                    "${Formatters.formatDistance(remaining, unit)} left"
                }
                val detail = "${(fraction * 100f).roundToInt()}% of ${Formatters.formatDistance(target, unit)}"
                ActiveWorkoutStatus(
                    plan = plan,
                    progressFraction = fraction,
                    headline = headline,
                    detail = detail,
                    isComplete = complete,
                )
            }

            WorkoutPlanType.PACE_TARGET -> {
                val unitMeters = if (unit == DistanceUnit.KM) GeoMath.METERS_PER_KM else GeoMath.METERS_PER_MILE
                val speed = if (currentSpeedMps >= 0.35f) currentSpeedMps else avgSpeedMps
                val targetSec = plan.targetPaceSecPerUnit.coerceIn(120, 1_500)
                val tol = plan.paceToleranceSec.coerceIn(5, 90)
                val targetLabel = "${formatPaceSeconds(targetSec)} ${unit.paceLabel}"

                if (speed < 0.35f) {
                    ActiveWorkoutStatus(
                        plan = plan,
                        progressFraction = 0f,
                        headline = "Target $targetLabel",
                        detail = "Start moving to lock onto pace",
                        paceDeltaSec = null,
                    )
                } else {
                    val actualSec = (unitMeters / speed.toDouble()).roundToInt().coerceIn(90, 2_400)
                    // Positive delta means slower than target; negative means faster.
                    val delta = actualSec - targetSec
                    val headline = when {
                        delta > tol -> "Speed up · +${delta}s"
                        delta < -tol -> "Ease off · ${delta}s"
                        else -> "On pace"
                    }
                    val detail = "Target $targetLabel (±${tol}s)"
                    val closeness = (1f - (abs(delta).toFloat() / (tol * 3f))).coerceIn(0f, 1f)
                    ActiveWorkoutStatus(
                        plan = plan,
                        progressFraction = closeness,
                        headline = headline,
                        detail = detail,
                        paceDeltaSec = delta,
                    )
                }
            }

            WorkoutPlanType.INTERVALS -> {
                val runSec = plan.runIntervalSec.coerceAtLeast(10)
                val walkSec = plan.walkIntervalSec.coerceAtLeast(10)
                val rounds = plan.intervalRounds.coerceIn(1, 30)
                val cycleSec = runSec + walkSec
                val totalSec = cycleSec * rounds
                val elapsedSec = (elapsedMs / 1_000L).toInt().coerceAtLeast(0)

                if (elapsedSec >= totalSec) {
                    ActiveWorkoutStatus(
                        plan = plan,
                        progressFraction = 1f,
                        headline = "Intervals complete",
                        detail = "$rounds of $rounds rounds finished",
                        intervalPhase = IntervalPhase.COMPLETE,
                        intervalRemainingSec = 0,
                        currentRound = rounds,
                        isComplete = true,
                    )
                } else {
                    val roundIndex = elapsedSec / cycleSec
                    val inCycle = elapsedSec % cycleSec
                    val isRun = inCycle < runSec
                    val phase = if (isRun) IntervalPhase.RUN else IntervalPhase.WALK
                    val remaining = if (isRun) runSec - inCycle else cycleSec - inCycle
                    val fraction = elapsedSec.toFloat() / totalSec.toFloat()
                    val roundNum = roundIndex + 1
                    ActiveWorkoutStatus(
                        plan = plan,
                        progressFraction = fraction.coerceIn(0f, 1f),
                        headline = "${phase.label.uppercase()} · ${formatShortClock(remaining)}",
                        detail = "Round $roundNum of $rounds",
                        intervalPhase = phase,
                        intervalRemainingSec = remaining,
                        currentRound = roundNum,
                        isComplete = false,
                    )
                }
            }
        }
    }

    fun formatPaceSeconds(totalSec: Int): String {
        val clamped = totalSec.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return "%d:%02d".format(mins, secs)
    }

    fun formatShortClock(totalSec: Int): String {
        val clamped = totalSec.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return "%d:%02d".format(mins, secs)
    }
}
