import Foundation

/// The vario's 20-byte watch packet. Layout: src/comms/WatchPacket.h in the vario firmware (keep in step).
struct WatchPacket: Equatable {
    var seq: UInt8
    var batteryPct: Int
    var baroOk, aglOk, flying, windOk, speedOk: Bool
    var gpsFitted, gpsFix: Bool     // a GPS module is fitted / has a fix; fitted without a fix is "GPS not locked"
    var aglM: Double
    var climbMs: Double
    var flightTimeS: Int
    var windFromDeg: Double
    var windMs: Double
    var groundSpeedMs: Double
    var trackDeg: Double
    var varioMode: Int          // 0 off, 1 auto, 2 on

    /// The firmware's packing, for the demo flight and the tests.
    static func encode(flags: UInt8, seq: Int = 0, battery: Int = 0, aglM: Double = 0, climbMs: Double = 0,
                       flightTimeS: Int = 0, windFromDeg: Double = 0, windMs: Double = 0,
                       groundSpeedMs: Double = 0, trackDeg: Double = 0, varioMode: Int = 1) -> Data {
        var b = [UInt8](repeating: 0, count: 20)
        func put(_ i: Int, _ v: Double) {
            let n = Int(v.rounded())
            b[i] = UInt8(truncatingIfNeeded: n)
            b[i + 1] = UInt8(truncatingIfNeeded: n >> 8)
        }
        b[0] = 1
        b[1] = flags
        b[2] = UInt8(truncatingIfNeeded: seq)
        b[3] = UInt8(truncatingIfNeeded: battery)
        put(4, aglM * 10)
        put(6, climbMs * 100)
        put(8, Double(flightTimeS))
        put(10, windFromDeg)
        put(12, windMs * 100)
        put(14, groundSpeedMs * 100)
        put(16, trackDeg)
        b[18] = UInt8(truncatingIfNeeded: varioMode)
        return Data(b)
    }

    init?(_ data: Data) {
        let b = [UInt8](data)
        guard b.count == 20, b[0] == 1 else { return nil }
        func u16(_ i: Int) -> UInt16 { UInt16(b[i]) | UInt16(b[i + 1]) << 8 }
        func i16(_ i: Int) -> Double { Double(Int16(bitPattern: u16(i))) }
        baroOk = b[1] & 1 != 0
        aglOk = b[1] & 2 != 0
        flying = b[1] & 4 != 0
        windOk = b[1] & 8 != 0
        speedOk = b[1] & 16 != 0
        gpsFitted = b[1] & 64 != 0
        gpsFix = b[1] & 128 != 0
        seq = b[2]
        batteryPct = Int(b[3])
        aglM = i16(4) / 10
        climbMs = i16(6) / 100
        flightTimeS = Int(u16(8))
        windFromDeg = Double(u16(10))
        windMs = Double(u16(12)) / 100
        groundSpeedMs = Double(u16(14)) / 100
        trackDeg = Double(u16(16))
        varioMode = Int(b[18])
    }
}
