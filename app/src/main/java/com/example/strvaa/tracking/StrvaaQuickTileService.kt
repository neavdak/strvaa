package com.example.strvaa.tracking

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.strvaa.MainActivity
import com.example.strvaa.StrvaaApplication
import com.example.strvaa.domain.Formatters
import com.example.strvaa.model.TrackingStatus

class StrvaaQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileAppearance()
    }

    override fun onClick() {
        super.onClick()
        val app = application as? StrvaaApplication
        val active = app?.trackingManager?.state?.value?.isActive == true
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!active) {
                putExtra(MainActivity.EXTRA_OPEN_START, true)
            }
        }
        launchActivityFromTile(intent)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchActivityFromTile(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                TILE_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun updateTileAppearance() {
        val tile = qsTile ?: return
        val app = application as? StrvaaApplication ?: return
        val state = app.trackingManager.state.value
        val unit = app.repository.unit.value

        when (state.status) {
            TrackingStatus.RECORDING -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "Tracking ${state.mode.label}"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${Formatters.formatDistance(state.distanceMeters, unit)} · ${Formatters.formatDuration(state.elapsedMs)}"
                }
            }
            TrackingStatus.PAUSED -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "${state.mode.label} Paused"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Tap to open"
                }
            }
            TrackingStatus.IDLE -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "Strvaa Track"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Start ${state.mode.label.lowercase()}"
                }
            }
        }
        tile.updateTile()
    }

    companion object {
        private const val TILE_REQUEST_CODE = 4401

        fun requestUpdate(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, StrvaaQuickTileService::class.java),
                )
            }
        }
    }
}
