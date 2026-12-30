package com.example.strvaa

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.ui.StrvaaApp
import com.example.strvaa.ui.theme.StrvaaTheme

data class QuickStartRequest(
    val mode: ActivityMode? = null,
    val indoor: Boolean? = null,
)

class MainActivity : ComponentActivity() {

    private var quickStartRequest by mutableStateOf<QuickStartRequest?>(null)
    private var openSessionIdRequested by mutableStateOf<String?>(null)
    private var openStepsRequested by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (savedInstanceState == null) {
            consumeLaunchExtras(intent)
        }
        setContent {
            StrvaaTheme {
                StrvaaApp(
                    quickStartRequest = quickStartRequest,
                    onQuickStartHandled = { quickStartRequest = null },
                    openSessionIdRequested = openSessionIdRequested,
                    onOpenSessionHandled = { openSessionIdRequested = null },
                    openStepsRequested = openStepsRequested,
                    onOpenStepsHandled = { openStepsRequested = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeLaunchExtras(intent)
    }

    private fun consumeLaunchExtras(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_START, false)) {
            val modeName = intent.getStringExtra(EXTRA_START_MODE)
            val mode = ActivityMode.entries.firstOrNull { it.name == modeName }
            val hasIndoor = intent.hasExtra(EXTRA_START_INDOOR)
            val indoor = if (hasIndoor) intent.getBooleanExtra(EXTRA_START_INDOOR, false) else null
            quickStartRequest = QuickStartRequest(mode = mode, indoor = indoor)
            intent.removeExtra(EXTRA_OPEN_START)
            intent.removeExtra(EXTRA_START_MODE)
            intent.removeExtra(EXTRA_START_INDOOR)
        }
        val sessionId = intent.getStringExtra(EXTRA_OPEN_SESSION_ID)
        if (!sessionId.isNullOrBlank()) {
            openSessionIdRequested = sessionId
            intent.removeExtra(EXTRA_OPEN_SESSION_ID)
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_STEPS, false)) {
            openStepsRequested = true
            intent.removeExtra(EXTRA_OPEN_STEPS)
        }
    }

    companion object {
        const val EXTRA_OPEN_START = "com.example.strvaa.extra.OPEN_START"
        const val EXTRA_START_MODE = "com.example.strvaa.extra.START_MODE"
        const val EXTRA_START_INDOOR = "com.example.strvaa.extra.START_INDOOR"
        const val EXTRA_OPEN_SESSION_ID = "com.example.strvaa.extra.OPEN_SESSION_ID"
        const val EXTRA_OPEN_STEPS = "com.example.strvaa.extra.OPEN_STEPS"
    }
}
