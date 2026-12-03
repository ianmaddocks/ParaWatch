package com.paravario.core

/**
 * Ends the session after a time on the ground: landed, or no data after the vario was last seen on the ground.
 * Never after data that said "flying", so a long Bluetooth dropout in the air does not switch the alert off.
 */
class AutoEnd(var timeoutS: Double?) {     // null: never
    private var groundSince = 0.0
    private var lastFlying = false

    fun start(time: Double) {
        groundSince = time
        lastFlying = false
    }

    fun packet(flying: Boolean, time: Double) {
        if (lastFlying && !flying) groundSince = time    // just landed
        lastFlying = flying
    }

    /** True when the session should end now. */
    fun due(time: Double): Boolean {
        val t = timeoutS ?: return false
        return !lastFlying && time - groundSince >= t
    }
}
