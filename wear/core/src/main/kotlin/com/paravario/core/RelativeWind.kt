package com.paravario.core

import kotlin.math.abs

/**
 * Where the markers go round the edge of the screen: degrees clockwise from the direction of travel (top), 0..360.
 * Wind is where it comes FROM; lz is where the landing zone is. Null: do not draw it.
 */
data class RimMarkers(val windDeg: Double?, val lzDeg: Double?) {
    companion object {
        fun of(p: WatchPacket): RimMarkers {
            val moving = p.speedOk && p.groundSpeedMs >= RelativeWind.MIN_GROUND_SPEED_MS
            return RimMarkers(
                windDeg = RelativeWind.of(p)?.let { (it.fromDeg + 360) % 360 },
                lzDeg = p.lzBearingDeg?.takeIf { moving }?.let { ((it - p.trackDeg) % 360 + 360) % 360 },
            )
        }
    }
}

/** The wind as the pilot meets it. "Track" is the GPS direction of travel over the ground, not where the nose points. */
data class RelativeWind(
    val fromDeg: Double,    // where it comes from, clockwise from the direction of travel, -180..180 (0 = headwind)
) {
    /** The way the sock streams on a screen with the direction of travel up: 0 = up, clockwise, 0..360. */
    val sockDeg: Double get() = (fromDeg + 540) % 360

    val label: String
        get() {
            val a = abs(fromDeg)
            if (a <= 22.5) return "Headwind"
            if (a >= 157.5) return "Tailwind"
            val side = if (fromDeg > 0) "right" else "left"
            if (a < 67.5) return "Front $side"
            if (a <= 112.5) return "From $side"
            return "Rear $side"
        }

    companion object {
        const val MIN_GROUND_SPEED_MS = 1.5     // slower than this the GPS direction of travel means nothing

        /** The wind shows as 0 km/h: its direction means nothing, so none is drawn. */
        fun isCalm(p: WatchPacket) = p.windMs * 3.6 < 0.5

        fun of(p: WatchPacket): RelativeWind? {
            if (!p.windOk || isCalm(p) || !p.speedOk || p.groundSpeedMs < MIN_GROUND_SPEED_MS) return null
            var d = (p.windFromDeg - p.trackDeg) % 360
            if (d > 180) d -= 360
            if (d <= -180) d += 360
            return RelativeWind(d)
        }
    }
}
