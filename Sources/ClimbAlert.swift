import Foundation

/// Decides when a climb close to the ground should be felt on the wrist (rotor, or too much brake).
/// No Apple UI frameworks, so it can be tested on its own (Tests/main.swift).
struct ClimbAlert {
    struct Settings {
        var thresholdMs = 0.3           // climb that counts
        var ceilingM = 50 * 0.3048      // only below this height above ground
        var minFlightS = 120            // only after this long in the air
    }

    static let samplesNeeded = 2        // consecutive readings, so one noisy value cannot buzz
    static let repeatS = 1.0            // while the climb lasts
    static let maxGapS = 1.5            // readings further apart than this are not "consecutive"

    var settings = Settings()
    private var count = 0
    private var last: (seq: UInt8, aglM: Double, time: TimeInterval)?
    private var lastBuzz = -Double.infinity

    func isArmed(_ p: WatchPacket) -> Bool {
        p.baroOk && p.aglOk && p.flying && p.flightTimeS > settings.minFlightS && p.aglM < settings.ceilingM
    }

    /// Feed every packet; `time` is in seconds on any steady clock. True means buzz now.
    mutating func update(_ p: WatchPacket, time: TimeInterval) -> Bool {
        let previous = last
        if let previous, previous.seq == p.seq, time - previous.time < Self.maxGapS { return false }  // same reading
        last = (p.seq, p.aglM, time)

        if let previous {
            let dt = time - previous.time
            if dt > Self.maxGapS { count = 0 }
            // A height step faster than 12 m/s (3 m minimum) is a sensor or reference jump, not flight.
            if abs(p.aglM - previous.aglM) > max(3, 12 * dt) { count = 0; return false }
        }
        guard isArmed(p), p.climbMs >= settings.thresholdMs, p.climbMs < 10 else { count = 0; return false }
        count += 1
        guard count >= Self.samplesNeeded, time - lastBuzz >= Self.repeatS - 0.05 else { return false }
        lastBuzz = time
        return true
    }
}

/// Silence must not look like "no climb": notices when the data stops, and says once whether to warn.
struct LinkMonitor {
    static let staleS = 2.0
    private(set) var fresh = false
    private var lastAt: TimeInterval = 0
    private var wasFlying = false

    mutating func received(flying: Bool, time: TimeInterval) {
        fresh = true
        lastAt = time
        wasFlying = flying
    }

    /// Call regularly. True once, when the data has just stopped in flight.
    mutating func check(time: TimeInterval) -> Bool {
        guard fresh, time - lastAt > Self.staleS else { return false }
        fresh = false
        return wasFlying
    }
}
