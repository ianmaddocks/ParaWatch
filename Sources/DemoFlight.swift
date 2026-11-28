import Foundation

/// A 20 second made-up flight, to see the screens and feel the alert on the ground or in the simulator.
/// With the default settings it buzzes four times, between seconds 12 and 16, and at no other time.
enum DemoFlight {
    static let step = 0.2           // seconds between readings
    static let steps = 100

    static func packet(step i: Int) -> WatchPacket? {
        guard i >= 0, i < steps else { return nil }
        let t = Double(i) * step
        let agl: Double, climb: Double
        switch i / 20 {
        case 0:  (agl, climb) = (30, 0.8)                           // climbing, but high: quiet
        case 1:  (agl, climb) = (30 - (t - 4) * 5, -5)              // coming down
        case 2:  (agl, climb) = (10, 0)                             // low and level: armed, quiet
        case 3:  (agl, climb) = (10 + (t - 12) * 0.6, 0.6)          // rising near the ground: BUZZ
        default: (agl, climb) = (12.4 - (t - 16) * 0.6, -0.6)       // settling: quiet
        }
        return WatchPacket(WatchPacket.encode(flags: 31, seq: i, battery: 80, aglM: agl, climbMs: climb,
                                              flightTimeS: 600 + Int(t), windFromDeg: 250, windMs: 3,
                                              groundSpeedMs: 11, trackDeg: 70, varioMode: 1))
    }
}
