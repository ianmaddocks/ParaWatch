// Logic tests, no Xcode project needed:
//   sh run_tests.sh
import Foundation

var failures = 0
func check(_ ok: Bool, _ name: String) {
    print(ok ? "pass" : "FAIL", name)
    if !ok { failures += 1 }
}

// flags: 1 baro ok, 2 AGL ok, 4 flying
func packet(seq: Int, agl: Double = 10, climb: Double = 0.5, time: Int = 300, flags: UInt8 = 7) -> WatchPacket {
    WatchPacket(WatchPacket.encode(flags: flags, seq: seq, aglM: agl, climbMs: climb, flightTimeS: time))!
}

/// Number of buzzes for readings `step` seconds apart.
func buzzes(_ packets: [WatchPacket], step: Double = 0.2) -> Int {
    var alert = ClimbAlert()
    var n = 0
    for (i, p) in packets.enumerated() where alert.update(p, time: Double(i) * step) { n += 1 }
    return n
}

func run(_ n: Int, agl: Double = 10, climb: Double = 0.5, time: Int = 300, flags: UInt8 = 7) -> [WatchPacket] {
    (0..<n).map { packet(seq: $0, agl: agl, climb: climb, time: time, flags: flags) }
}

let decoded = packet(seq: 1, agl: -2.5, climb: -1.25)
check(decoded.aglM == -2.5 && decoded.climbMs == -1.25 && decoded.flying, "decodes signed values")
check(WatchPacket(Data([1, 2, 3])) == nil, "rejects a short packet")
check(buzzes(run(2)) == 1, "two climbing readings buzz")
check(buzzes(run(1)) == 0, "one reading does not")
check(buzzes([packet(seq: 0), packet(seq: 1, climb: 0), packet(seq: 2)]) == 0, "readings must be consecutive")
check(buzzes([packet(seq: 0), packet(seq: 0)]) == 0, "a repeated packet counts once")
check(buzzes(run(2), step: 3) == 0, "a data gap breaks the run")
check(buzzes(run(11)) == 2, "repeats once a second while climbing")
check(buzzes(run(10, climb: 0.2)) == 0, "below the threshold")
check(buzzes(run(10, climb: 12)) == 0, "impossible climb ignored")
check(buzzes(run(10, agl: 20)) == 0, "above 50 ft")
check(buzzes(run(10, time: 120)) == 0, "first two minutes")
check(buzzes(run(10, flags: 3)) == 0, "not flying")
check(buzzes(run(10, flags: 5)) == 0, "ground height unknown")
check(buzzes([packet(seq: 0, agl: 2), packet(seq: 1, agl: 12)]) == 0, "height jump ignored")

// The same bytes are checked against the firmware's packing (vario project, test/host/watch_packet_test.cpp).
let golden = Data([0x01, 0x1f, 0x07, 0x55, 0xe7, 0xff, 0x7d, 0x00, 0x58, 0x02,
                   0x0e, 0x01, 0x26, 0x02, 0xd2, 0x04, 0x5a, 0x00, 0x02, 0x00])
let g = WatchPacket(golden)!
check(g.seq == 7 && g.batteryPct == 85 && g.aglM == -2.5 && g.climbMs == 1.25 && g.flightTimeS == 600, "golden: height side")
check(g.windFromDeg == 270 && g.windMs == 5.5 && g.groundSpeedMs == 12.34 && g.trackDeg == 90 && g.varioMode == 2, "golden: wind side")
check(g.baroOk && g.aglOk && g.flying && g.windOk && g.speedOk, "golden: flags")
check(!g.gpsFitted && !g.gpsFix, "golden: no GPS flags (a Basic vario)")
let noLock = WatchPacket(WatchPacket.encode(flags: 31 | 64))!
check(noLock.gpsFitted && !noLock.gpsFix, "GPS fitted, no fix: GPS not locked")
let locked = WatchPacket(WatchPacket.encode(flags: 31 | 64 | 128))!
check(locked.gpsFitted && locked.gpsFix, "GPS fitted with a fix")
check(WatchPacket.encode(flags: 31, seq: 7, battery: 85, aglM: -2.5, climbMs: 1.25, flightTimeS: 600, windFromDeg: 270,
                         windMs: 5.5, groundSpeedMs: 12.34, trackDeg: 90, varioMode: 2) == golden, "watch encoder matches golden")
var wrongVersion = golden
wrongVersion[0] = 2
check(WatchPacket(wrongVersion) == nil, "rejects another version")

check(buzzes(run(2, climb: 0.3)) == 1, "exactly the threshold buzzes")
check(buzzes(run(2, agl: 15.2)) == 1 && buzzes(run(2, agl: 15.3)) == 0, "50 ft boundary")
check(buzzes(run(2, time: 121)) == 1, "armed just after two minutes")
check(buzzes((250..<262).map { packet(seq: $0) }) == 3, "sequence number wrapping is harmless")

// The demo flight through the real alert logic.
var demoAlert = ClimbAlert()
var demoBuzzes: [Double] = []
for i in 0..<DemoFlight.steps {
    let t = Double(i) * DemoFlight.step
    if demoAlert.update(DemoFlight.packet(step: i)!, time: t) { demoBuzzes.append(t) }
}
check(demoBuzzes.count == 4 && demoBuzzes.allSatisfy { $0 > 12 && $0 < 16 }, "demo buzzes 4 times, while rising low: \(demoBuzzes)")
check(DemoFlight.packet(step: DemoFlight.steps) == nil, "demo ends")

var link = LinkMonitor()
check(!link.check(time: 100) && !link.fresh, "no warning before any data")
link.received(flying: true, time: 100)
check(!link.check(time: 101.9) && link.fresh, "still fresh within 2 s")
check(link.check(time: 102.1) && !link.fresh, "warns when data stops in flight")
check(!link.check(time: 110), "warns only once")
link.received(flying: false, time: 120)
check(!link.check(time: 130) && !link.fresh, "no warning on the ground, but stale")

// Wind relative to the direction of travel. Flags 31: wind and speed known too.
func wind(from: Double, track: Double, speed: Double = 10, flags: UInt8 = 31) -> RelativeWind? {
    RelativeWind(WatchPacket(WatchPacket.encode(flags: flags, windFromDeg: from, windMs: 4,
                                                groundSpeedMs: speed, trackDeg: track))!)
}
check(wind(from: 90, track: 90)?.label == "Headwind" && wind(from: 90, track: 90)?.sockDeg == 180, "headwind: sock trails back")
check(wind(from: 270, track: 90)?.label == "Tailwind" && wind(from: 270, track: 90)?.sockDeg == 0, "tailwind: sock points ahead")
check(wind(from: 180, track: 90)?.label == "From right" && wind(from: 180, track: 90)?.sockDeg == 270, "from the right: sock points left")
check(wind(from: 0, track: 90)?.label == "From left" && wind(from: 0, track: 90)?.sockDeg == 90, "from the left: sock points right")
check(wind(from: 10, track: 350)?.fromDeg == 20 && wind(from: 350, track: 10)?.fromDeg == -20, "across north")
check(wind(from: 135, track: 90)?.label == "Front right" && wind(from: 225, track: 90)?.label == "Rear right", "quartering")
check(wind(from: 90, track: 90, speed: 1) == nil, "no sock when hardly moving")
check(wind(from: 90, track: 90, flags: 7) == nil, "no sock without wind and speed")

print(failures == 0 ? "ALL PASSED" : "\(failures) FAILED")
exit(failures == 0 ? 0 : 1)
