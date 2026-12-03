package com.paravario.core

import java.util.Locale
import kotlin.math.abs

/**
 * How the climb is shown under the height: no "-0.0" / "+0.0" flicker, and the colour only changes
 * once the climb is clearly up or down (hysteresis), not with every bit of noise around zero.
 */
class ClimbDisplay {
    enum class Trend { LEVEL, UP, DOWN }

    var trend = Trend.LEVEL
        private set

    /** Feed each reading; returns the text to show. */
    fun update(climbMs: Double): String {
        trend = when {
            climbMs >= ENTER_MS -> Trend.UP
            climbMs <= -ENTER_MS -> Trend.DOWN
            abs(climbMs) < LEAVE_MS -> Trend.LEVEL
            else -> trend       // between the two: keep what it was
        }
        return if (abs(climbMs) < 0.05) "0.0 m/s" else String.format(Locale.UK, "%+.1f m/s", climbMs)
    }

    companion object {
        const val ENTER_MS = 0.2    // green or red from here
        const val LEAVE_MS = 0.1    // back to neutral below this
    }
}
