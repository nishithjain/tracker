package com.example.dailymobilitytracker.data.timer

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.dailymobilitytracker.domain.timer.TimerSignalController

class AndroidTimerSignalController(
    context: Context
) : TimerSignalController {
    private val appContext = context.applicationContext
    private var toneGenerator: ToneGenerator? = null

    private fun tones(): ToneGenerator? {
        if (toneGenerator == null) {
            toneGenerator = runCatching {
                ToneGenerator(AudioManager.STREAM_MUSIC, 60)
            }.getOrNull()
        }
        return toneGenerator
    }

    private fun vibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(VibratorManager::class.java)
            manager?.defaultVibrator?.takeIf { it.hasVibrator() }
        } else {
            @Suppress("DEPRECATION")
            val vibrator = appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            vibrator?.takeIf { it.hasVibrator() }
        }
    }

    override fun playFinalThreeSecondWarning() {
        tones()?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
    }

    override fun playSideComplete() {
        tones()?.startTone(ToneGenerator.TONE_PROP_ACK, 180)
    }

    override fun playExerciseComplete() {
        tones()?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 350)
    }

    override fun vibrateFinalThreeSecondWarning() {
        vibrate(longArrayOf(0, 40), intArrayOf(0, 80))
    }

    override fun vibrateSideComplete() {
        vibrate(longArrayOf(0, 80, 40, 80), intArrayOf(0, 120, 0, 120))
    }

    override fun vibrateExerciseComplete() {
        vibrate(longArrayOf(0, 120, 60, 120, 60, 180), intArrayOf(0, 180, 0, 180, 0, 220))
    }

    private fun vibrate(timings: LongArray, amplitudes: IntArray) {
        val vibrator = vibrator() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(timings, -1)
        }
    }

    override fun release() {
        toneGenerator?.release()
        toneGenerator = null
    }
}
