package com.example.strvaa.tracking

import android.content.Context
import android.speech.tts.TextToSpeech
import com.example.strvaa.domain.Formatters
import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.DistanceUnit
import com.example.strvaa.model.VoiceEvent
import java.util.Locale

class VoiceCoach(context: Context) {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pendingUtterance: String? = null

    fun speak(text: String) {
        if (text.isBlank()) return
        if (tts == null) {
            pendingUtterance = text
            tts = TextToSpeech(appContext) { status ->
                isReady = status == TextToSpeech.SUCCESS
                if (isReady) {
                    tts?.language = Locale.getDefault()
                    pendingUtterance?.let { queued ->
                        pendingUtterance = null
                        tts?.speak(queued, TextToSpeech.QUEUE_FLUSH, null, "strvaa_cue")
                    }
                }
            }
            return
        }
        if (isReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "strvaa_cue")
        } else {
            pendingUtterance = text
        }
    }

    fun announce(
        event: VoiceEvent,
        mode: ActivityMode,
        distanceMeters: Double,
        elapsedMs: Long,
        avgSpeedMps: Float,
        unit: DistanceUnit,
    ) {
        val activity = mode.label.lowercase(Locale.getDefault())
        val unitWord = if (unit == DistanceUnit.KM) "kilometers" else "miles"
        val paceUnit = if (unit == DistanceUnit.KM) "per kilometer" else "per mile"
        val message = when (event) {
            VoiceEvent.STARTED -> "Starting $activity."
            VoiceEvent.PAUSED -> "$activity paused."
            VoiceEvent.AUTO_PAUSED -> "Auto paused."
            VoiceEvent.RESUMED -> "Resuming $activity."
            VoiceEvent.FINISHED -> {
                val dist = Formatters.formatDistanceValue(distanceMeters, unit)
                "$activity complete. $dist $unitWord in ${spokenDuration(elapsedMs)}."
            }
            VoiceEvent.MILESTONE -> {
                val dist = Formatters.formatDistanceValue(distanceMeters, unit)
                val pace = Formatters.formatPace(avgSpeedMps, unit)
                val pacePart = if (pace == "--:--") {
                    ""
                } else {
                    val parts = pace.split(":")
                    " Average pace ${parts[0]} minutes ${parts[1]} seconds $paceUnit."
                }
                "$dist $unitWord. Time ${spokenDuration(elapsedMs)}.$pacePart"
            }
        }
        speak(message)
    }

    private fun spokenDuration(ms: Long): String {
        val totalSec = (ms / 1_000L).coerceAtLeast(0L)
        val hours = totalSec / 3_600L
        val mins = (totalSec % 3_600L) / 60L
        val secs = totalSec % 60L
        return buildString {
            if (hours > 0) append("$hours hour${if (hours == 1L) "" else "s"} ")
            if (mins > 0) append("$mins minute${if (mins == 1L) "" else "s"} ")
            if (hours == 0L && (secs > 0 || mins == 0L)) append("$secs seconds")
        }.trim()
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
    }
}
