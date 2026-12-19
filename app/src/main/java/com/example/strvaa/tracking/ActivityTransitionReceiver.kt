package com.example.strvaa.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.strvaa.StrvaaApplication
import com.example.strvaa.model.ActivityMode
import com.google.android.gms.location.ActivityTransitionResult

class ActivityTransitionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != AutoDetectManager.ACTION_TRANSITION) return
        if (!ActivityTransitionResult.hasResult(intent)) return
        val result = ActivityTransitionResult.extractResult(intent) ?: return

        val app = context.applicationContext as? StrvaaApplication ?: return
        val settings = app.repository.settings.value
        if (!settings.autoDetectEnabled) return

        val events = result.transitionEvents.map { it.activityType to it.transitionType }
        val signal = AutoDetectLogic.interpretTransitions(events) ?: return
        val current = app.trackingManager.state.value

        when (signal) {
            AutoDetectSignal.START_WALK,
            AutoDetectSignal.START_RUN,
            -> {
                val mode = if (signal == AutoDetectSignal.START_RUN) {
                    ActivityMode.RUN
                } else {
                    ActivityMode.WALK
                }
                if (current.isActive) {
                    // Never interfere with a manually started, demo, or indoor session.
                    if (current.isAutoDetected && !current.isDemo && !current.isIndoor) {
                        LocationTrackingService.notifyAutoActivityResumed(app, mode)
                    }
                    return
                }
                if (current.countdownSeconds != null) return
                if (app.autoDetectManager.isInCooldown()) return
                if (!app.autoDetectManager.checkPermissions().isReady) return

                try {
                    LocationTrackingService.startAuto(app, mode)
                } catch (_: SecurityException) {
                    // Background location was revoked; wait until user re-grants it.
                    app.autoDetectManager.refreshStatus()
                } catch (_: IllegalStateException) {
                    // ForegroundServiceStartNotAllowedException on API 31+ if OS denied start.
                }
            }

            AutoDetectSignal.END_ACTIVITY -> {
                if (current.isActive && current.isAutoDetected && !current.isDemo && !current.isIndoor) {
                    LocationTrackingService.notifyAutoActivityEnded(app)
                }
            }
        }
    }
}
