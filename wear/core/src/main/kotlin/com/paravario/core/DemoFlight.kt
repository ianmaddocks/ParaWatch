package com.paravario.core

/**
 * A 20 second made-up flight, to see the screens and feel the alert on the ground.
 * With the default settings it buzzes four times, between seconds 12 and 16, and at no other time.
 */
object DemoFlight {
    const val STEP_S = 0.2      // seconds between readings
    const val STEPS = 100

    fun packet(step: Int): WatchPacket? {
        if (step < 0 || step >= STEPS) return null
        val t = step * STEP_S
        val (agl, climb) = when (step / 20) {
            0 -> 30.0 to 0.8                                    // climbing, but high: quiet
            1 -> 30 - (t - 4) * 5 to -5.0                       // coming down
            2 -> 10.0 to 0.0                                    // low and level: armed, quiet
            3 -> 10 + (t - 12) * 0.6 to 0.6                     // rising near the ground: BUZZ
            else -> 12.4 - (t - 16) * 0.6 to -0.6               // settling: quiet
        }
        return WatchPacket.decode(
            WatchPacket.encode(
                flags = 63, seq = step, battery = 80, aglM = agl, climbMs = climb, flightTimeS = 600 + t.toInt(),
                windFromDeg = 120.0, windMs = 3.0, groundSpeedMs = 11.0, trackDeg = 70.0, varioMode = 1, lzBearingDeg = 280.0,
            ),
        )
    }
}
