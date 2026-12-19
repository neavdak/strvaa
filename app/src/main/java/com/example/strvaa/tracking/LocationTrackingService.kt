package com.example.strvaa.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.strvaa.MainActivity
import com.example.strvaa.R
import com.example.strvaa.StrvaaApplication
import com.example.strvaa.domain.Formatters
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.GpsPowerMode
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.TrackingState
import com.example.strvaa.model.TrackingStatus
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class LocationTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var sessionManager: TrackingSessionManager
    private lateinit var notificationManager: NotificationManager

    private var fusedClient: FusedLocationProviderClient? = null
    private var locationManager: LocationManager? = null
    private var notificationJob: Job? = null
    private var autoStopJob: Job? = null
    private var isRequestingLocations = false
    private var isInForeground = false

    // Auto-detected session inactivity tracking
    private var lastProgressRealtimeMs: Long = 0L
    private var lastObservedDistanceMeters: Double = 0.0
    private var autoExitSignaledAtRealtimeMs: Long? = null

    private val fusedCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            for (location in result.locations) {
                dispatchLocation(location)
            }
        }
    }

    private val platformListener = LocationListener { location ->
        dispatchLocation(location)
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as StrvaaApplication
        sessionManager = app.trackingManager
        notificationManager = getSystemService(NotificationManager::class.java)
        locationManager = getSystemService(LocationManager::class.java)
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_START -> {
                val modeName = intent.getStringExtra(EXTRA_MODE)
                val mode = ActivityMode.entries.firstOrNull { it.name == modeName } ?: ActivityMode.RUN
                autoStopJob?.cancel()
                autoStopJob = null
                autoExitSignaledAtRealtimeMs = null
                sessionManager.startRecording(mode, isAutoDetected = false)
                if (promoteToForeground(sessionManager.state.value)) {
                    startLocationUpdates()
                    observeForNotifications()
                }
            }
            ACTION_START_AUTO -> {
                val current = sessionManager.state.value
                if (current.isActive) {
                    if (!isInForeground) {
                        if (promoteToForeground(current, resetOnError = false)) {
                            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                            isInForeground = false
                        }
                        stopSelf()
                    }
                    return START_NOT_STICKY
                }
                val modeName = intent.getStringExtra(EXTRA_MODE)
                val mode = ActivityMode.entries.firstOrNull { it.name == modeName } ?: ActivityMode.WALK
                sessionManager.startRecording(mode, isAutoDetected = true)
                lastProgressRealtimeMs = SystemClock.elapsedRealtime()
                lastObservedDistanceMeters = 0.0
                autoExitSignaledAtRealtimeMs = null
                if (promoteToForeground(sessionManager.state.value)) {
                    startLocationUpdates()
                    observeForNotifications()
                    startAutoStopWatcher()
                }
            }
            ACTION_AUTO_ACTIVITY_RESUMED -> {
                val current = sessionManager.state.value
                if (current.isActive && current.isAutoDetected) {
                    autoExitSignaledAtRealtimeMs = null
                    val modeName = intent.getStringExtra(EXTRA_MODE)
                    val mode = ActivityMode.entries.firstOrNull { it.name == modeName }
                    if (mode != null) {
                        sessionManager.updateAutoDetectedMode(mode)
                    }
                }
            }
            ACTION_AUTO_ACTIVITY_ENDED -> {
                val current = sessionManager.state.value
                if (current.isActive && current.isAutoDetected && autoExitSignaledAtRealtimeMs == null) {
                    autoExitSignaledAtRealtimeMs = SystemClock.elapsedRealtime()
                }
            }
            ACTION_PAUSE -> {
                sessionManager.pause(isAuto = false)
                stopLocationUpdates()
                notificationManager.notify(NOTIFICATION_ID, buildNotification(sessionManager.state.value))
            }
            ACTION_RESUME -> {
                sessionManager.resume()
                if (sessionManager.state.value.isAutoDetected) {
                    lastProgressRealtimeMs = SystemClock.elapsedRealtime()
                    autoExitSignaledAtRealtimeMs = null
                }
                startLocationUpdates()
                notificationManager.notify(NOTIFICATION_ID, buildNotification(sessionManager.state.value))
            }
            ACTION_STOP_AND_SAVE -> {
                finishAutoSession(fromUserAction = true)
            }
            ACTION_REFRESH_POWER_MODE -> {
                if (isRequestingLocations) {
                    stopLocationUpdates()
                    startLocationUpdates()
                }
            }
            ACTION_STOP -> {
                stopAndShutdown()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        autoStopJob?.cancel()
        notificationJob?.cancel()
        stopLocationUpdates()
        isInForeground = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(state: TrackingState, resetOnError: Boolean = true): Boolean {
        val notification = buildNotification(state)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
            isInForeground = true
            true
        } catch (_: SecurityException) {
            if (resetOnError) {
                sessionManager.setError("Location permission is required to track your path.")
                sessionManager.resetToIdle()
            }
            stopSelf()
            false
        } catch (_: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException on API 31+
            if (resetOnError) {
                sessionManager.resetToIdle()
            }
            stopSelf()
            false
        }
    }

    private fun stopAndShutdown() {
        autoStopJob?.cancel()
        autoStopJob = null
        notificationJob?.cancel()
        notificationJob = null
        autoExitSignaledAtRealtimeMs = null
        stopLocationUpdates()
        if (isInForeground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isInForeground = false
        }
        stopSelf()
    }

    @OptIn(FlowPreview::class)
    private fun observeForNotifications() {
        notificationJob?.cancel()
        notificationJob = serviceScope.launch {
            sessionManager.state.sample(1_500.milliseconds).collect { state ->
                if (state.status == TrackingStatus.IDLE) {
                    stopAndShutdown()
                } else {
                    if (state.isAutoDetected && state.distanceMeters - lastObservedDistanceMeters >= 5.0) {
                        lastObservedDistanceMeters = state.distanceMeters
                        lastProgressRealtimeMs = SystemClock.elapsedRealtime()
                        autoExitSignaledAtRealtimeMs = null
                    }
                    if (isInForeground) {
                        notificationManager.notify(NOTIFICATION_ID, buildNotification(state))
                    }
                }
            }
        }
    }

    private fun startAutoStopWatcher() {
        autoStopJob?.cancel()
        autoStopJob = serviceScope.launch {
            val app = application as StrvaaApplication
            while (isActive) {
                delay(15.seconds)
                val state = sessionManager.state.value
                if (!state.isActive || !state.isAutoDetected) break
                val isManuallyPaused = state.status == TrackingStatus.PAUSED && !state.isAutoPaused
                val settings = app.repository.settings.value
                val shouldStop = AutoDetectLogic.shouldAutoStop(
                    nowRealtimeMs = SystemClock.elapsedRealtime(),
                    lastProgressRealtimeMs = lastProgressRealtimeMs,
                    exitSignaledAtRealtimeMs = autoExitSignaledAtRealtimeMs,
                    isManuallyPaused = isManuallyPaused,
                    settings = settings,
                )
                if (shouldStop) {
                    finishAutoSession(fromUserAction = false)
                    break
                }
            }
        }
    }

    private fun finishAutoSession(fromUserAction: Boolean) {
        val app = application as StrvaaApplication
        val current = sessionManager.state.value
        if (!current.isActive) {
            stopAndShutdown()
            return
        }
        val settings = app.repository.settings.value
        val unit = app.repository.unit.value
        val draft = sessionManager.buildDraftSession(
            style = app.repository.preferredStyle.value,
            renderOptions = app.repository.renderOptions.value,
        )
        if (fromUserAction) {
            app.autoDetectManager.recordManualDismiss()
        }
        sessionManager.resetToIdle()
        val appContext = applicationContext
        val nm = notificationManager
        stopAndShutdown()

        val shouldSave = if (fromUserAction) {
            draft.points.size >= 2 || draft.distanceMeters >= 10.0
        } else {
            AutoDetectLogic.shouldSaveAutoSession(
                durationMs = draft.durationMs,
                distanceMeters = draft.distanceMeters,
                pointCount = draft.points.size,
                settings = settings,
            )
        }
        if (shouldSave) {
            app.repository.saveSessionAsync(draft) {
                postAutoSavedNotification(appContext, nm, draft, unit)
            }
        }
    }

    private fun postAutoSavedNotification(
        context: Context,
        nm: NotificationManager,
        session: RunSession,
        unit: DistanceUnit,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(MainActivity.EXTRA_OPEN_SESSION_ID, session.id)
        }
        val openPending = PendingIntent.getActivity(
            context,
            session.id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val numberFmt = NumberFormat.getIntegerInstance(Locale.getDefault())
        val details = buildString {
            append(Formatters.formatDistance(session.distanceMeters, unit))
            append(" · ")
            append(Formatters.formatDuration(session.durationMs))
            if (session.steps > 0) {
                append(" · ")
                append(numberFmt.format(session.steps))
                append(" steps")
            }
        }
        val notification = NotificationCompat.Builder(context, StrvaaApplication.AUTO_SAVED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_route)
            .setContentTitle("${session.mode.label} saved automatically")
            .setContentText("$details — Tap to view your path")
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .build()
        runCatching { nm.notify(AUTO_SAVED_NOTIFICATION_BASE + (session.id.hashCode() and 0x0FFF), notification) }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (isRequestingLocations) return
        val powerMode = (application as StrvaaApplication).repository.settings.value.gpsPowerMode
        val hasGms = GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(this) == ConnectionResult.SUCCESS
        try {
            if (hasGms) {
                val priority = when (powerMode) {
                    GpsPowerMode.HIGH_ACCURACY -> Priority.PRIORITY_HIGH_ACCURACY
                    GpsPowerMode.BALANCED -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
                    GpsPowerMode.LONG_HIKE -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
                }
                val request = LocationRequest.Builder(priority, powerMode.intervalMs)
                    .setMinUpdateIntervalMillis(powerMode.minIntervalMs)
                    .setMinUpdateDistanceMeters(powerMode.minDistanceMeters)
                    .build()
                fusedClient?.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())
            } else {
                requestPlatformLocations(powerMode)
            }
            isRequestingLocations = true
        } catch (_: SecurityException) {
            sessionManager.setError("Location permission was denied.")
            sessionManager.resetToIdle()
            stopAndShutdown()
        } catch (_: Exception) {
            try {
                requestPlatformLocations(powerMode)
                isRequestingLocations = true
            } catch (_: Exception) {
                sessionManager.setError("Unable to start GPS tracking on this device.")
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestPlatformLocations(powerMode: GpsPowerMode) {
        val lm = locationManager ?: return
        val providers = buildList {
            if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) && lm.allProviders.contains(LocationManager.FUSED_PROVIDER)) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (lm.allProviders.contains(LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (lm.allProviders.contains(LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }
        for (provider in providers) {
            runCatching {
                lm.requestLocationUpdates(
                    provider,
                    powerMode.intervalMs,
                    powerMode.minDistanceMeters,
                    platformListener,
                    Looper.getMainLooper(),
                )
            }
        }
    }

    private fun stopLocationUpdates() {
        if (!isRequestingLocations) return
        runCatching { fusedClient?.removeLocationUpdates(fusedCallback) }
        runCatching { locationManager?.removeUpdates(platformListener) }
        isRequestingLocations = false
    }

    private fun dispatchLocation(location: Location) {
        val timestamp = if (location.time > 0L) location.time else System.currentTimeMillis()
        sessionManager.onLocationUpdate(
            latitude = location.latitude,
            longitude = location.longitude,
            timestampMs = timestamp,
            reportedSpeedMps = if (location.hasSpeed()) location.speed else null,
            reportedBearingDeg = if (location.hasBearing()) location.bearing else null,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else 25f,
            altitudeMeters = if (location.hasAltitude()) location.altitude else 0.0,
        )
    }

    private fun buildNotification(state: TrackingState): Notification {
        val app = application as StrvaaApplication
        val unit = app.repository.unit.value
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val isPaused = state.status == TrackingStatus.PAUSED
        val toggleAction = if (isPaused) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = if (isPaused) "Resume" else "Pause"
        val togglePending = PendingIntent.getService(
            this,
            1,
            Intent(this, LocationTrackingService::class.java).setAction(toggleAction),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val prefix = if (state.isAutoDetected) "Auto-tracking" else "Tracking"
        val title = when {
            state.isAutoPaused -> "${state.mode.label} auto-paused"
            isPaused -> "${state.mode.label} paused"
            else -> "$prefix ${state.mode.label.lowercase()}"
        }
        val content = "${Formatters.formatDistance(state.distanceMeters, unit)} · ${Formatters.formatDuration(state.elapsedMs)}"

        val builder = NotificationCompat.Builder(this, StrvaaApplication.TRACKING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_route)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .addAction(0, toggleLabel, togglePending)

        if (state.isAutoDetected) {
            val stopPending = PendingIntent.getService(
                this,
                2,
                Intent(this, LocationTrackingService::class.java).setAction(ACTION_STOP_AND_SAVE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "Stop", stopPending)
        }
        return builder.build()
    }

    companion object {
        private const val NOTIFICATION_ID = 4102
        private const val AUTO_SAVED_NOTIFICATION_BASE = 4300
        private const val ACTION_START = "com.example.strvaa.action.START"
        private const val ACTION_START_AUTO = "com.example.strvaa.action.START_AUTO"
        private const val ACTION_AUTO_ACTIVITY_RESUMED = "com.example.strvaa.action.AUTO_ACTIVITY_RESUMED"
        private const val ACTION_AUTO_ACTIVITY_ENDED = "com.example.strvaa.action.AUTO_ACTIVITY_ENDED"
        private const val ACTION_PAUSE = "com.example.strvaa.action.PAUSE"
        private const val ACTION_RESUME = "com.example.strvaa.action.RESUME"
        private const val ACTION_STOP_AND_SAVE = "com.example.strvaa.action.STOP_AND_SAVE"
        private const val ACTION_REFRESH_POWER_MODE = "com.example.strvaa.action.REFRESH_POWER_MODE"
        private const val ACTION_STOP = "com.example.strvaa.action.STOP"
        private const val EXTRA_MODE = "extra_mode"

        fun start(context: Context, mode: ActivityMode) {
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, mode.name)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startAuto(context: Context, mode: ActivityMode) {
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = ACTION_START_AUTO
                putExtra(EXTRA_MODE, mode.name)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun notifyAutoActivityResumed(context: Context, mode: ActivityMode) {
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = ACTION_AUTO_ACTIVITY_RESUMED
                putExtra(EXTRA_MODE, mode.name)
            }
            runCatching { context.startService(intent) }
        }

        fun notifyAutoActivityEnded(context: Context) {
            val intent = Intent(context, LocationTrackingService::class.java).setAction(ACTION_AUTO_ACTIVITY_ENDED)
            runCatching { context.startService(intent) }
        }

        fun pause(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, LocationTrackingService::class.java).setAction(ACTION_PAUSE),
                )
            }
        }

        fun resume(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, LocationTrackingService::class.java).setAction(ACTION_RESUME),
                )
            }
        }

        fun refreshPowerMode(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, LocationTrackingService::class.java).setAction(ACTION_REFRESH_POWER_MODE),
                )
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LocationTrackingService::class.java))
        }
    }
}
