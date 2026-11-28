// Logic tests, no Xcode project needed:
//   swiftc Sources/WatchPacket.swift Sources/ClimbAlert.swift Tests/main.swift -o /tmp/pwtest && /tmp/pwtest
import Foundation

var failures = 0
func check(_ ok: Bool, _ name: String) {
    print(ok ? "pass" : "FAIL", name)
    if !ok { failures += 1 }
}

// flags: 1 baro ok, 2 AGL ok, 4 flying
func packet(seq: Int, agl: Double = 10, climb: Double = 0.5, time: Int = 300, flags: UInt8 = 7) -> WatchPacket {
    var b = [UInt8](repeating: 0, count: 20)
    func put(_ i: Int, _ v: Int) {
        b[i] = UInt8(truncatingIfNeeded: v)
        b[i + 1] = UInt8(truncatingIfNeeded: v >> 8)
    }
    b[0] = 1
    b[1] = flags
    b[2] = UInt8(truncatingIfNeeded: seq)
    put(4, Int((agl * 10).rounded()))
    put(6, Int((climb * 100).rounded()))
    put(8, time)
    return WatchPacket(Data(b))!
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

print(failures == 0 ? "ALL PASSED" : "\(failures) FAILED")
exit(failures == 0 ? 0 : 1)
