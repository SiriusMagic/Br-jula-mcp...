package com.zirakusa.brujula.sensors

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * «Giro» is felt with the phone in the hand or on the arm: a short vibration near the goal, two long ones at it, and a
 * beep if the person turned the sound on. Needs only the VIBRATE permission (granted by Android, never asked).
 */
class Buzzer(private val context: Context) {
    private var tones: ToneGenerator? = null

    private val vibrator: Vibrator? get() = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)

    fun play(reached: Boolean, sound: Boolean) {
        vibrator?.takeIf { it.hasVibrator() }?.vibrate(
            if (reached) VibrationEffect.createWaveform(longArrayOf(0, 260, 90, 260), -1)
            else VibrationEffect.createOneShot(90, VibrationEffect.DEFAULT_AMPLITUDE))
        if (!sound) return
        // The phone may have no free audio: the vibration is enough then.
        runCatching {
            val t = tones ?: ToneGenerator(AudioManager.STREAM_MUSIC, 90).also { tones = it }
            t.startTone(if (reached) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP, if (reached) 400 else 120)
        }
    }

    fun release() { tones?.release(); tones = null }
}
