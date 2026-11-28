import Foundation

/// The wind as the pilot meets it. "Track" is the GPS direction of travel over the ground, not where the nose points.
struct RelativeWind: Equatable {
    static let minGroundSpeedMs = 1.5   // slower than this the GPS direction of travel means nothing

    let fromDeg: Double     // where it comes from, clockwise from the direction of travel, -180..180 (0 = headwind)

    /// The way the sock streams on a screen with the direction of travel up: 0 = up, clockwise, 0..360.
    var sockDeg: Double { (fromDeg + 540).truncatingRemainder(dividingBy: 360) }

    init?(_ p: WatchPacket) {
        guard p.windOk, p.speedOk, p.groundSpeedMs >= Self.minGroundSpeedMs else { return nil }
        var d = (p.windFromDeg - p.trackDeg).truncatingRemainder(dividingBy: 360)
        if d > 180 { d -= 360 }
        if d <= -180 { d += 360 }
        fromDeg = d
    }

    var label: String {
        let a = abs(fromDeg)
        if a <= 22.5 { return "Headwind" }
        if a >= 157.5 { return "Tailwind" }
        let side = fromDeg > 0 ? "right" : "left"
        if a < 67.5 { return "Front " + side }
        if a <= 112.5 { return "From " + side }
        return "Rear " + side
    }
}
