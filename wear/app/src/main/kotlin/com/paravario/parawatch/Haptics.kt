package com.paravario.parawatch

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager

/** Full strength, and marked as an alarm so that it is allowed with the screen off. */
class Haptics(context: Context) {
    private val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
    private val alarm = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)

    /** Two sharp pulses: climbing near the ground. Over within the one second repeat. */
    fun climb() = play(longArrayOf(0, 250, 120, 250))

    /** Three long pulses: the data has stopped, alerts are off. */
    fun lost() = play(longArrayOf(0, 700, 250, 700, 250, 700))

    /** A short, light click for each bezel volume step: nothing like the alerts. */
    fun tick() = vibrator.vibrate(
        VibrationEffect.createOneShot(20, 90),
        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH),
    )

    private fun play(offOnMs: LongArray) {
        val strength = IntArray(offOnMs.size) { if (it % 2 == 0) 0 else 255 }
        vibrator.vibrate(VibrationEffect.createWaveform(offOnMs, strength, -1), alarm)
    }
}
