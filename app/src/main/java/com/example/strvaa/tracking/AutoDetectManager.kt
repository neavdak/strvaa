package com.example.strvaa.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.TrackingSettings
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.DetectedActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AutoDetectSignal {
    START_WALK,
    START_RUN,
    END_ACTIVITY,
}

data class AutoDetectPermissions(
    val hasActivityRecognition: Boolean = false,
    val hasForegroundLocation: Boolean = false,
    val hasBackgroundLocation: Boolean = false,
    val hasNotifications: Boolean = true,
    val isBatteryUnrestricted: Boolean = true,
    val hasPlayServices: Boolean = false,
) {
    val hasForegroundRequirements: Boolean
        get() = hasActivityRecognition && hasForegroundLocation

    val isReady: Boolean
        get() = hasActivityRecognition && hasForegroundLocation && hasBackgroundLocation && hasPlayServices
}

data class AutoDetectState(
    val isEnabled: Boolean = false,
    val isRegistered: Boolean = false,
    val permissions: AutoDetectPermissions = AutoDetectPermissions(),
    val lastError: String? = null,
)

/**
 * Pure decision logic for background workout auto-detection so all rules are JVM-testable.
 */
object AutoDetectLogic {
    const val DEFAULT_DISMISS_COOLDOWN_MS = 2 * 60_000L
    private const val EXIT_CONFIRM_DELAY_MS = 90_000L

    /**
     * Evaluates chronological `(activityType, transitionType)` pairs from Play services'
     * Activity Recognition Transition API and returns the latest actionable signal, if any.
     */
    fun interpretTransitions(events: List<Pair<Int, Int>>): AutoDetectSignal? {
        var signal: AutoDetectSignal? = null
        for (event in events) {
            val activityType = event.first
            val transitionType = event.second
            when (transitionType) {
                ActivityTransition.ACTIVITY_TRANSITION_ENTER -> when (activityType) {
                    DetectedActivity.WALKING -> signal = AutoDetectSignal.START_WALK
                    DetectedActivity.RUNNING -> signal = AutoDetectSignal.START_RUN
                    DetectedActivity.STILL,
                    DetectedActivity.IN_VEHICLE,
                    DetectedActivity.ON_BICYCLE,
                    -> signal = AutoDetectSignal.END_ACTIVITY
                }
                ActivityTransition.ACTIVITY_TRANSITION_EXIT -> when (activityType) {
                    DetectedActivity.WALKING,
                    DetectedActivity.RUNNING,
                    -> signal = AutoDetectSignal.END_ACTIVITY
                }
            }
        }
        return signal
    }

    /**
     * Decides whether an auto-detected session should be saved instead of silently discarded.
     */
    fun shouldSaveAutoSession(
        durationMs: Long,
        distanceMeters: Double,
        pointCount: Int,
        settings: TrackingSettings,
    ): Boolean {
        if (pointCount < 2) return false
        val minDurationMs = settings.autoDetectMinDurationMin.coerceAtLeast(1) * 60_000L
        val minDistanceMeters = settings.autoDetectMinDistanceMeters.coerceAtLeast(25).toDouble()
        return durationMs >= minDurationMs && distanceMeters >= minDistanceMeters
    }

    /**
     * Refines walk/run classification using average pace once enough distance is recorded.
     */
    fun resolveModeForAutoSession(
        currentMode: ActivityMode,
        avgSpeedMps: Float,
        distanceMeters: Double,
    ): ActivityMode {
        if (distanceMeters < 150.0) return currentMode
        return when {
            avgSpeedMps >= 2.25f -> ActivityMode.RUN
            avgSpeedMps in 0.25f..1.85f -> ActivityMode.WALK
            else -> currentMode
        }
    }

    /**
     * Determines whether an active auto-detected session should end due to prolonged stillness
     * or a confirmed activity exit transition without subsequent movement.
     */
    fun shouldAutoStop(
        nowRealtimeMs: Long,
        lastProgressRealtimeMs: Long,
        exitSignaledAtRealtimeMs: Long?,
        isManuallyPaused: Boolean,
        settings: TrackingSettings,
    ): Boolean {
        if (isManuallyPaused) return false
        val stopAfterMs = settings.autoDetectStopAfterMin.coerceIn(1, 30) * 60_000L
        val idleMs = (nowRealtimeMs - lastProgressRealtimeMs).coerceAtLeast(0L)
        if (idleMs >= stopAfterMs) return true
        if (exitSignaledAtRealtimeMs != null) {
            val sinceExitMs = (nowRealtimeMs - exitSignaledAtRealtimeMs).coerceAtLeast(0L)
            val confirmDelayMs = minOf(EXIT_CONFIRM_DELAY_MS, stopAfterMs)
            if (sinceExitMs >= confirmDelayMs && idleMs >= confirmDelayMs) {
                return true
            }
        }
        return false
    }

    fun isInCooldown(
        nowWallMs: Long,
        lastDismissWallMs: Long,
        cooldownMs: Long = DEFAULT_DISMISS_COOLDOWN_MS,
    ): Boolean {
        if (lastDismissWallMs <= 0L) return false
        val elapsed = nowWallMs - lastDismissWallMs
        return elapsed in 0 until cooldownMs
    }
}

/**
 * Manages subscription to Google Play services' on-device Activity Recognition Transition API
 * so Strvaa stays asleep with GPS off until the user starts walking or running.
 */
class AutoDetectManager(
    context: Context,
    private val settingsProvider: () -> TrackingSettings,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val client by lazy { ActivityRecognition.getClient(appContext) }

    private val _state = MutableStateFlow(
        AutoDetectState(
            isEnabled = settingsProvider().autoDetectEnabled,
            isRegistered = prefs.getBoolean(KEY_REGISTERED, false),
            permissions = checkPermissions(),
        )
    )
    val state: StateFlow<AutoDetectState> = _state.asStateFlow()

    fun checkPermissions(): AutoDetectPermissions {
        val activityRec = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val background = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        val notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        val pm = appContext.getSystemService(PowerManager::class.java)
        val unrestricted = pm?.isIgnoringBatteryOptimizations(appContext.packageName) ?: true
        val hasGms = GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(appContext) == ConnectionResult.SUCCESS
        return AutoDetectPermissions(
            hasActivityRecognition = activityRec,
            hasForegroundLocation = fine || coarse,
            hasBackgroundLocation = background,
            hasNotifications = notifications,
            isBatteryUnrestricted = unrestricted,
            hasPlayServices = hasGms,
        )
    }

    fun refreshStatus() {
        syncWithSettings(settingsProvider(), forceRegister = false)
    }

    fun syncWithSettings(
        settings: TrackingSettings = settingsProvider(),
        forceRegister: Boolean = false,
        onComplete: ((Boolean, String?) -> Unit)? = null,
    ) {
        val perms = checkPermissions()
        if (!settings.autoDetectEnabled) {
            unregister(perms, onComplete)
            return
        }
        if (!perms.isReady) {
            prefs.edit { putBoolean(KEY_REGISTERED, false) }
            val reason = when {
                !perms.hasPlayServices -> "Google Play services is required for auto-detect."
                !perms.hasForegroundRequirements -> "Allow physical activity and location permissions."
                else -> "Set location permission to \"Allow all the time\"."
            }
            _state.value = AutoDetectState(
                isEnabled = true,
                isRegistered = false,
                permissions = perms,
                lastError = null,
            )
            onComplete?.invoke(false, reason)
            return
        }

        val alreadyRegistered = prefs.getBoolean(KEY_REGISTERED, false)
        if (alreadyRegistered && !forceRegister) {
            _state.value = AutoDetectState(
                isEnabled = true,
                isRegistered = true,
                permissions = perms,
                lastError = null,
            )
            onComplete?.invoke(true, null)
            return
        }

        register(perms, onComplete)
    }

    fun recordManualDismiss() {
        prefs.edit { putLong(KEY_LAST_DISMISS_MS, System.currentTimeMillis()) }
    }

    fun isInCooldown(): Boolean {
        val last = prefs.getLong(KEY_LAST_DISMISS_MS, 0L)
        return AutoDetectLogic.isInCooldown(System.currentTimeMillis(), last)
    }

    @SuppressLint("MissingPermission")
    private fun register(
        perms: AutoDetectPermissions,
        onComplete: ((Boolean, String?) -> Unit)?,
    ) {
        val request = buildTransitionRequest()
        val pendingIntent = buildPendingIntent()
        _state.update {
            it.copy(isEnabled = true, permissions = perms, lastError = null)
        }
        try {
            client.requestActivityTransitionUpdates(request, pendingIntent)
                .addOnSuccessListener {
                    prefs.edit { putBoolean(KEY_REGISTERED, true) }
                    _state.value = AutoDetectState(
                        isEnabled = settingsProvider().autoDetectEnabled,
                        isRegistered = true,
                        permissions = checkPermissions(),
                        lastError = null,
                    )
                    onComplete?.invoke(true, null)
                }
                .addOnFailureListener { err ->
                    prefs.edit { putBoolean(KEY_REGISTERED, false) }
                    val msg = err.localizedMessage ?: "Could not enable activity detection."
                    _state.value = AutoDetectState(
                        isEnabled = settingsProvider().autoDetectEnabled,
                        isRegistered = false,
                        permissions = checkPermissions(),
                        lastError = msg,
                    )
                    onComplete?.invoke(false, msg)
                }
        } catch (_: SecurityException) {
            prefs.edit { putBoolean(KEY_REGISTERED, false) }
            val msg = "Physical activity permission is required."
            _state.value = AutoDetectState(
                isEnabled = settingsProvider().autoDetectEnabled,
                isRegistered = false,
                permissions = checkPermissions(),
                lastError = msg,
            )
            onComplete?.invoke(false, msg)
        }
    }

    @SuppressLint("MissingPermission")
    private fun unregister(
        perms: AutoDetectPermissions,
        onComplete: ((Boolean, String?) -> Unit)?,
    ) {
        val wasRegistered = prefs.getBoolean(KEY_REGISTERED, false)
        prefs.edit { putBoolean(KEY_REGISTERED, false) }
        _state.value = AutoDetectState(
            isEnabled = false,
            isRegistered = false,
            permissions = perms,
            lastError = null,
        )
        if (!wasRegistered && findExistingPendingIntent() == null) {
            onComplete?.invoke(true, null)
            return
        }
        val pendingIntent = findExistingPendingIntent() ?: buildPendingIntent()
        if (!perms.hasActivityRecognition || !perms.hasPlayServices) {
            pendingIntent.cancel()
            onComplete?.invoke(true, null)
            return
        }
        runCatching {
            client.removeActivityTransitionUpdates(pendingIntent)
                .addOnCompleteListener {
                    pendingIntent.cancel()
                    onComplete?.invoke(true, null)
                }
        }.onFailure {
            pendingIntent.cancel()
            onComplete?.invoke(true, null)
        }
    }

    private fun buildTransitionRequest(): ActivityTransitionRequest {
        val transitions = listOf(
            transition(DetectedActivity.WALKING, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
            transition(DetectedActivity.WALKING, ActivityTransition.ACTIVITY_TRANSITION_EXIT),
            transition(DetectedActivity.RUNNING, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
            transition(DetectedActivity.RUNNING, ActivityTransition.ACTIVITY_TRANSITION_EXIT),
            transition(DetectedActivity.STILL, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
            transition(DetectedActivity.IN_VEHICLE, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
            transition(DetectedActivity.ON_BICYCLE, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
        )
        return ActivityTransitionRequest(transitions)
    }

    private fun transition(activityType: Int, transitionType: Int): ActivityTransition {
        return ActivityTransition.Builder()
            .setActivityType(activityType)
            .setActivityTransition(transitionType)
            .build()
    }

    private fun buildExplicitIntent(): Intent {
        return Intent(appContext, ActivityTransitionReceiver::class.java).apply {
            action = ACTION_TRANSITION
        }
    }

    private fun pendingIntentMutabilityFlag(): Int {
        // ActivityRecognition requires FLAG_MUTABLE to attach ActivityTransitionResult extras;
        // using an explicit Intent targeting our non-exported receiver satisfies Android 14+.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
    }

    private fun buildPendingIntent(): PendingIntent {
        return PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            buildExplicitIntent(),
            PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentMutabilityFlag(),
        )
    }

    private fun findExistingPendingIntent(): PendingIntent? {
        return PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            buildExplicitIntent(),
            PendingIntent.FLAG_NO_CREATE or pendingIntentMutabilityFlag(),
        )
    }

    companion object {
        const val ACTION_TRANSITION = "com.example.strvaa.action.ACTIVITY_TRANSITION"
        private const val REQUEST_CODE = 4201
        private const val PREFS_NAME = "strvaa_auto_detect"
        private const val KEY_REGISTERED = "registered"
        private const val KEY_LAST_DISMISS_MS = "last_dismiss_ms"
    }
}
