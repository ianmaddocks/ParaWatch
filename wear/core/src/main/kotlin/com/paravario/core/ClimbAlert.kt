package com.paravario.core

import kotlin.math.abs
import kotlin.math.max

const val FOOT_M = 0.3048

/**
 * Tells the pilot that, coming down to land, a gust has lifted them (or they flared too hard): a climb close to
 * the ground that follows a descent. Climbs while flying level and low on purpose do not count.
 */
class ClimbAlert(
    var thresholdMs: Double = 0.3,          // climb that counts
    var ceilingM: Double = 50 * FOOT_M,     // only below this height above ground
    var minFlightS: Int = 120,              // only after this long in the air
) {
    private var count = 0
    private var last: Reading? = null
    private var lastBuzz = Double.NEGATIVE_INFINITY
    private var descendingAt = Double.NEGATIVE_INFINITY     // last reading that was coming down
    private var runFollowsDescent = false                   // decided when a climb starts, kept while it lasts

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
        if (p.climbMs <= DESCENT_MS) descendingAt = time
        if (!isArmed(p) || p.climbMs < thresholdMs || p.climbMs >= 10) {
            count = 0
            return false
        }
        if (count == 0) runFollowsDescent = time - descendingAt <= DESCENT_WINDOW_S
        count += 1
        if (!runFollowsDescent) return false
        if (count < SAMPLES_NEEDED || time - lastBuzz < REPEAT_S - 0.05) return false
        lastBuzz = time
        return true
    }

    companion object {
        const val SAMPLES_NEEDED = 2    // consecutive readings, so one noisy value cannot buzz
        const val REPEAT_S = 1.0        // while the climb lasts
        const val MAX_GAP_S = 1.5       // readings further apart than this are not "consecutive"
        const val DESCENT_MS = -0.3     // a reading at or below this is "coming down"
        const val DESCENT_WINDOW_S = 10.0   // a climb only counts if it starts within this time of coming down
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
