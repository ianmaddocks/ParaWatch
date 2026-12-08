package com.paravario.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// flags: 1 baro ok, 2 AGL ok, 4 flying
private fun packet(seq: Int, agl: Double = 10.0, climb: Double = 0.5, time: Int = 300, flags: Int = 7) =
    WatchPacket.decode(WatchPacket.encode(flags, seq = seq, aglM = agl, climbMs = climb, flightTimeS = time))!!

private fun run(n: Int, agl: Double = 10.0, climb: Double = 0.5, time: Int = 300, flags: Int = 7) =
    (0 until n).map { packet(it, agl, climb, time, flags) }

/** Number of buzzes for readings `step` seconds apart, after one reading coming down at the same height. */
private fun buzzes(packets: List<WatchPacket>, step: Double = 0.2, descendFirst: Boolean = true): Int {
    val alert = ClimbAlert()
    if (descendFirst) alert.update(packet(200, agl = packets[0].aglM, climb = -1.0), -step)
    return packets.withIndex().count { (i, p) -> alert.update(p, i * step) }
}

// The same bytes are checked against the firmware (vario project, test/host/watch_packet_test.cpp) and the Apple app.
private val golden = intArrayOf(
    0x01, 0x1f, 0x07, 0x55, 0xe7, 0xff, 0x7d, 0x00, 0x58, 0x02,
    0x0e, 0x01, 0x26, 0x02, 0xd2, 0x04, 0x5a, 0x00, 0x02, 0x00,
).map { it.toByte() }.toByteArray()

class FlightLogicTest {
    @Test
    fun goldenPacket() {
        val g = WatchPacket.decode(golden)!!
        assertEquals(
            WatchPacket(7, 85, true, true, true, true, true, -2.5, 1.25, 600, 270.0, 5.5, 12.34, 90.0, 2), g,
        )
        assertContentEquals(
            golden,
            WatchPacket.encode(31, 7, 85, -2.5, 1.25, 600, 270.0, 5.5, 12.34, 90.0, 2),
        )
    }

    @Test
    fun gpsFlags() {
        val basic = WatchPacket.decode(golden)!!
        assertEquals(false, basic.gpsFitted || basic.gpsFix)                 // a Basic vario: no GPS bits
        val noLock = WatchPacket.decode(WatchPacket.encode(31 or 64))!!
        assertEquals(true, noLock.gpsFitted && !noLock.gpsFix)               // "GPS not locked"
        val locked = WatchPacket.decode(WatchPacket.encode(31 or 64 or 128))!!
        assertEquals(true, locked.gpsFitted && locked.gpsFix)
    }

    @Test
    fun badPackets() {
        assertNull(WatchPacket.decode(byteArrayOf(1, 2, 3)))
        assertNull(WatchPacket.decode(golden.copyOf().also { it[0] = 2 }))
        val p = packet(1, agl = -2.5, climb = -1.25)
        assertEquals(-2.5, p.aglM)
        assertEquals(-1.25, p.climbMs)
    }

    @Test
    fun alertRules() {
        assertEquals(1, buzzes(run(2)), "two climbing readings buzz")
        assertEquals(0, buzzes(run(1)), "one reading does not")
        assertEquals(0, buzzes(listOf(packet(0), packet(1, climb = 0.0), packet(2))), "must be consecutive")
        assertEquals(0, buzzes(listOf(packet(0), packet(0))), "a repeated packet counts once")
        assertEquals(0, buzzes(run(2), step = 3.0), "a data gap breaks the run")
        assertEquals(2, buzzes(run(11)), "repeats once a second")
        assertEquals(0, buzzes(run(10, climb = 0.2)), "below the threshold")
        assertEquals(0, buzzes(run(10, climb = 12.0)), "impossible climb")
        assertEquals(0, buzzes(run(10, agl = 20.0)), "above 50 ft")
        assertEquals(0, buzzes(run(10, time = 120)), "first two minutes")
        assertEquals(0, buzzes(run(10, flags = 3)), "not flying")
        assertEquals(0, buzzes(run(10, flags = 5)), "ground height unknown")
        assertEquals(0, buzzes(listOf(packet(0, agl = 2.0), packet(1, agl = 12.0))), "height jump")
    }

    @Test
    fun onlyAfterComingDown() {
        assertEquals(0, buzzes(run(10), descendFirst = false), "level and low, then a climb: quiet")
        val level = run(60, climb = 0.0)              // 12 s level after coming down
        assertEquals(0, buzzes(level + run(5).map { packet(it.seq + 60) }), "descent too long ago")
        assertEquals(3, buzzes(run(11) + run(5).map { packet(it.seq + 11) }), "keeps buzzing while the climb lasts")
    }

    @Test
    fun alertBoundaries() {
        assertEquals(1, buzzes(run(2, climb = 0.3)), "exactly the threshold")
        assertEquals(1, buzzes(run(2, agl = 15.2)))
        assertEquals(0, buzzes(run(2, agl = 15.3)))
        assertEquals(1, buzzes(run(2, time = 121)))
        assertEquals(3, buzzes((250 until 262).map { packet(it) }), "sequence wrapping")
    }

    @Test
    fun demo() {
        val alert = ClimbAlert()
        val at = (0 until DemoFlight.STEPS)
            .filter { alert.update(DemoFlight.packet(it)!!, it * DemoFlight.STEP_S) }
            .map { it * DemoFlight.STEP_S }
        assertEquals(4, at.size, "$at")
        assertTrue(at.all { it > 12 && it < 16 }, "$at")
        assertNull(DemoFlight.packet(DemoFlight.STEPS))
    }

    @Test
    fun lostLink() {
        val link = LinkMonitor()
        assertFalse(link.check(100.0))
        assertFalse(link.fresh)
        link.received(flying = true, time = 100.0)
        assertFalse(link.check(101.9))
        assertTrue(link.fresh)
        assertTrue(link.check(102.1), "warns when data stops in flight")
        assertFalse(link.fresh)
        assertFalse(link.check(110.0), "warns only once")
        link.received(flying = false, time = 120.0)
        assertFalse(link.check(130.0), "no warning on the ground")
        assertFalse(link.fresh)
    }

    private fun wind(from: Double, track: Double, speed: Double = 10.0, flags: Int = 31) = RelativeWind.of(
        WatchPacket.decode(
            WatchPacket.encode(flags, windFromDeg = from, windMs = 4.0, groundSpeedMs = speed, trackDeg = track),
        )!!,
    )

    private fun markers(flags: Int, track: Double, lz: Double, speed: Double = 10.0) = RimMarkers.of(
        WatchPacket.decode(
            WatchPacket.encode(
                flags, windFromDeg = 0.0, windMs = 4.0, groundSpeedMs = speed, trackDeg = track, lzBearingDeg = lz,
            ),
        )!!,
    )

    @Test
    fun rimMarkers() {
        assertEquals(RimMarkers(270.0, 90.0), markers(63, track = 90.0, lz = 180.0))
        assertEquals(20.0, markers(63, track = 350.0, lz = 10.0).lzDeg, "across north")
        assertEquals(RimMarkers(270.0, null), markers(31, track = 90.0, lz = 180.0), "no landing zone")
        assertEquals(RimMarkers(null, null), markers(63, track = 90.0, lz = 180.0, speed = 1.0), "hardly moving")
        assertEquals(RimMarkers(null, null), markers(47, track = 90.0, lz = 180.0), "no speed")
        assertNull(WatchPacket.decode(golden)!!.lzBearingDeg, "older firmware sends none")
        assertEquals(280.0, DemoFlight.packet(0)!!.lzBearingDeg)
    }

    @Test
    fun relativeWind() {
        fun check(from: Double, label: String, sock: Double) {
            val w = wind(from, 90.0)!!
            assertEquals(label, w.label)
            assertEquals(sock, w.sockDeg)
        }
        check(90.0, "Headwind", 180.0)
        check(270.0, "Tailwind", 0.0)
        check(180.0, "From right", 270.0)
        check(0.0, "From left", 90.0)
        assertEquals(20.0, wind(10.0, 350.0)!!.fromDeg)
        assertEquals(-20.0, wind(350.0, 10.0)!!.fromDeg)
        assertEquals("Front right", wind(135.0, 90.0)!!.label)
        assertEquals("Rear right", wind(225.0, 90.0)!!.label)
        assertNull(wind(90.0, 90.0, speed = 1.0), "hardly moving")
        assertNull(wind(90.0, 90.0, flags = 7), "no wind or speed")
        val calm = WatchPacket.decode(WatchPacket.encode(63, windFromDeg = 90.0, windMs = 0.1, groundSpeedMs = 10.0, trackDeg = 0.0, lzBearingDeg = 40.0))!!
        assertNull(RelativeWind.of(calm), "0 km/h: no sock")
        assertEquals(RimMarkers(null, 40.0), RimMarkers.of(calm), "0 km/h: no wind arrow, landing zone still shown")
    }
}

class ClimbDisplayTest {
    @Test
    fun noFlickerAroundZero() {
        val d = ClimbDisplay()
        assertEquals("0.0 m/s", d.update(-0.04))
        assertEquals("0.0 m/s", d.update(0.04))
        assertEquals(ClimbDisplay.Trend.LEVEL, d.trend)
        assertEquals("+0.2 m/s", d.update(0.2))
        assertEquals(ClimbDisplay.Trend.UP, d.trend)
        d.update(0.15)
        assertEquals(ClimbDisplay.Trend.UP, d.trend, "stays green between the thresholds")
        d.update(0.05)
        assertEquals(ClimbDisplay.Trend.LEVEL, d.trend)
        d.update(-0.15)
        assertEquals(ClimbDisplay.Trend.LEVEL, d.trend, "not red yet")
        d.update(-0.3)
        assertEquals(ClimbDisplay.Trend.DOWN, d.trend)
    }
}

class AutoEndTest {
    @Test
    fun endsOnlyAfterTimeOnTheGround() {
        val a = AutoEnd(1200.0)
        a.start(0.0)
        a.packet(flying = false, time = 600.0)
        assertFalse(a.due(1199.0))
        assertTrue(a.due(1200.0), "20 minutes on the ground before take-off")
        a.start(0.0)
        a.packet(flying = true, time = 1000.0)
        assertFalse(a.due(5000.0), "never while flying, nor after data stops in flight")
        a.packet(flying = false, time = 5000.0)
        assertFalse(a.due(6000.0))
        assertTrue(a.due(6200.0), "20 minutes after landing")
        assertFalse(AutoEnd(null).also { it.start(0.0) }.due(1e9), "off")
    }
}
