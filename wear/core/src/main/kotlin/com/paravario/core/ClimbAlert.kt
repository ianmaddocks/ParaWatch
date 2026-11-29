package com.paravario.core

import kotlin.math.abs
import kotlin.math.max

const val FOOT_M = 0.3048

/** Decides when a climb close to the ground should be felt on the wrist (rotor, or too much brake). */
class ClimbAlert(
    var thresholdMs: Double = 0.3,          // climb that counts
    var ceilingM: Double = 50 * FOOT_M,     // only below this height above ground
    var minFlightS: Int = 120,              // only after this long in the air
) {
    private var count = 0
    private var last: Reading? = null
    private var lastBuzz = Double.NEGATIVE_INFINITY

    private class Reading(val seq: Int, val aglM: Double, val time: Double)

    fun isArmed(p: WatchPacket): Boolean =
        p.baroOk && p.aglOk && p.flying && p.flightTimeS > minFlightS && p.aglM < ceilingM

    /** Feed every packet; `time` is in seconds on any steady clock. True means buzz now. */
    fun update(p: WatchPacket, time: Double): Boolean {
        val previous = last
        if (previous != null && previous.seq == p.seq && time - previous.time < MAX_GAP_S) return false  // same reading
        last = Reading(p.seq, p.aglM, time)

        if (previous != null) {
            val dt = time - previous.time
            if (dt > MAX_GAP_S) count = 0
            // A height step faster than 12 m/s (3 m minimum) is a sensor or reference jump, not flight.
            if (abs(p.aglM - previous.aglM) > max(3.0, 12 * dt)) {
                count = 0
                return false
            }
        }
        if (!isArmed(p) || p.climbMs < thresholdMs || p.climbMs >= 10) {
            count = 0
            return false
        }
        count += 1
        if (count < SAMPLES_NEEDED || time - lastBuzz < REPEAT_S - 0.05) return false
        lastBuzz = time
        return true
    }

    companion object {
        const val SAMPLES_NEEDED = 2    // consecutive readings, so one noisy value cannot buzz
        const val REPEAT_S = 1.0        // while the climb lasts
        const val MAX_GAP_S = 1.5       // readings further apart than this are not "consecutive"
    }
}

/** Silence must not look like "no climb": notices when the data stops, and says once whether to warn. */
class LinkMonitor {
    var fresh = false
        private set
    private var lastAt = 0.0
    private var wasFlying = false

    fun received(flying: Boolean, time: Double) {
        fresh = true
        lastAt = time
        wasFlying = flying
    }

    /** Call regularly. True once, when the data has just stopped in flight. */
    fun check(time: Double): Boolean {
        if (!fresh || time - lastAt <= STALE_S) return false
        fresh = false
        return wasFlying
    }

    companion object {
        const val STALE_S = 2.0
    }
}
