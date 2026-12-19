package com.example.strvaa

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.strvaa.data.RunRepository
import com.example.strvaa.tracking.AutoDetectManager
import com.example.strvaa.tracking.DailyStepTracker
import com.example.strvaa.tracking.HealthConnectManager
import com.example.strvaa.tracking.TrackingSessionManager

class StrvaaApplication : Application() {

    lateinit var repository: RunRepository
        private set

    lateinit var trackingManager: TrackingSessionManager
        private set

    lateinit var dailyStepTracker: DailyStepTracker
        private set

    lateinit var autoDetectManager: AutoDetectManager
        private set

    lateinit var healthConnectManager: HealthConnectManager
        private set

    override fun onCreate() {
        super.onCreate()
        repository = RunRepository(this)
        trackingManager = TrackingSessionManager(
            context = this,
            settingsProvider = { repository.settings.value },
            unitProvider = { repository.unit.value },
        )
        dailyStepTracker = DailyStepTracker(this)
        autoDetectManager = AutoDetectManager(
            context = this,
            settingsProvider = { repository.settings.value },
        )
        healthConnectManager = HealthConnectManager(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val tracking = NotificationChannel(
                TRACKING_CHANNEL_ID,
                getString(R.string.tracking_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.tracking_channel_description)
                setShowBadge(false)
            }
            val autoSaved = NotificationChannel(
                AUTO_SAVED_CHANNEL_ID,
                getString(R.string.auto_saved_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = getString(R.string.auto_saved_channel_description)
            }
            nm.createNotificationChannel(tracking)
            nm.createNotificationChannel(autoSaved)
        }
    }

    companion object {
        const val TRACKING_CHANNEL_ID = "strvaa_tracking"
        const val AUTO_SAVED_CHANNEL_ID = "strvaa_auto_saved"
    }
}
