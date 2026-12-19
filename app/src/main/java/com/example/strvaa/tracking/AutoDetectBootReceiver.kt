package com.example.strvaa.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.strvaa.StrvaaApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.seconds

/**
 * Re-registers Activity Recognition Transition updates after a device reboot or app update.
 * Never launches a foreground service directly from BOOT_COMPLETED.
 */
class AutoDetectBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val app = context.applicationContext as? StrvaaApplication ?: return
        val settings = app.repository.settings.value

        val pendingResult = goAsync()
        val finished = AtomicBoolean(false)
        fun finishOnce() {
            if (finished.compareAndSet(false, true)) {
                pendingResult.finish()
            }
        }

        // Guard against hanging receivers if Play services does not respond promptly.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            delay(4.seconds)
            finishOnce()
        }

        if (settings.autoDetectEnabled) {
            app.autoDetectManager.syncWithSettings(settings, forceRegister = true) { _, _ ->
                finishOnce()
            }
        } else {
            finishOnce()
        }
    }
}
