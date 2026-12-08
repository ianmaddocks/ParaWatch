package com.paravario.core

import kotlin.math.roundToInt

/** The vario's 20-byte watch packet. Layout: src/comms/WatchPacket.h in the vario firmware (keep in step). */
data class WatchPacket(
    val seq: Int,
    val batteryPct: Int,
    val baroOk: Boolean,
    val aglOk: Boolean,
    val flying: Boolean,
    val windOk: Boolean,
    val speedOk: Boolean,
    val aglM: Double,
    val climbMs: Double,
    val flightTimeS: Int,
    val windFromDeg: Double,
    val windMs: Double,
    val groundSpeedMs: Double,
    val trackDeg: Double,
    val varioMode: Int,          // 0 off, 1 auto, 2 on
    val lzBearingDeg: Double? = null,   // to the landing zone; null if the vario cannot say
    val gpsFitted: Boolean = false,     // a GPS module is fitted ...
    val gpsFix: Boolean = false,        // ... and has a fix; fitted without a fix is "GPS not locked"
) {
    companion object {
        const val SIZE = 20

        /** Null if it is not a version 1 watch packet. */
        fun decode(b: ByteArray): WatchPacket? {
            if (b.size != SIZE || b[0].toInt() != 1) return null
            fun u8(i: Int) = b[i].toInt() and 0xff
            fun u16(i: Int) = u8(i) or (u8(i + 1) shl 8)
            fun i16(i: Int) = u16(i).toShort().toDouble()
            val f = u8(1)
            return WatchPacket(
                seq = u8(2), batteryPct = u8(3),
                baroOk = f and 1 != 0, aglOk = f and 2 != 0, flying = f and 4 != 0,
                windOk = f and 8 != 0, speedOk = f and 16 != 0,
                aglM = i16(4) / 10, climbMs = i16(6) / 100, flightTimeS = u16(8),
                windFromDeg = u16(10).toDouble(), windMs = u16(12) / 100.0,
                groundSpeedMs = u16(14) / 100.0, trackDeg = u16(16).toDouble(),
                varioMode = u8(18),
                lzBearingDeg = if (f and 32 != 0) u8(19) * 2.0 else null,
                gpsFitted = f and 64 != 0, gpsFix = f and 128 != 0,
            )
        }

        /** The firmware's packing, for the demo flight and the tests. */
        fun encode(
            flags: Int, seq: Int = 0, battery: Int = 0, aglM: Double = 0.0, climbMs: Double = 0.0,
            flightTimeS: Int = 0, windFromDeg: Double = 0.0, windMs: Double = 0.0,
            groundSpeedMs: Double = 0.0, trackDeg: Double = 0.0, varioMode: Int = 1,
            lzBearingDeg: Double = 0.0,
        ): ByteArray {
            val b = ByteArray(SIZE)
            fun put(i: Int, v: Double) {
                val n = v.roundToInt()
                b[i] = n.toByte()
                b[i + 1] = (n shr 8).toByte()
            }
            b[0] = 1
            b[1] = flags.toByte()
            b[2] = seq.toByte()
            b[3] = battery.toByte()
            put(4, aglM * 10)
            put(6, climbMs * 100)
            put(8, flightTimeS.toDouble())
            put(10, windFromDeg)
            put(12, windMs * 100)
            put(14, groundSpeedMs * 100)
            put(16, trackDeg)
            b[18] = varioMode.toByte()
            if (flags and 32 != 0) b[19] = ((lzBearingDeg / 2).roundToInt() % 180).toByte()
            return b
        }
    }
}
