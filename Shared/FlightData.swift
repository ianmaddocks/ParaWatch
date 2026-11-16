import Foundation

/// One snapshot of what the pilot sees on the watch. Sent phone -> watch as a plain dictionary.
struct FlightData: Equatable {
    var heightM: Double?        // above take-off (BLE) or above ground (Wi-Fi /api/status "agl")
    var altMslM: Double?
    var varioMs: Double?
    var batteryPct: Int?
    var source: String = "—"    // "BLE" or "Wi-Fi"
    var timestamp = Date()

    init() {}

    init(height: Double?, msl: Double?, vario: Double?, bat: Int?, src: String) {
        heightM = height; altMslM = msl; varioMs = vario; batteryPct = bat; source = src
    }

    init(dict d: [String: Any]) {
        heightM = d["h"] as? Double
        altMslM = d["msl"] as? Double
        varioMs = d["v"] as? Double
        batteryPct = d["bat"] as? Int
        source = d["src"] as? String ?? "—"
        timestamp = Date(timeIntervalSince1970: d["t"] as? Double ?? 0)
    }

    func toDict() -> [String: Any] {
        var d: [String: Any] = ["src": source, "t": timestamp.timeIntervalSince1970]
        if let heightM { d["h"] = heightM }
        if let altMslM { d["msl"] = altMslM }
        if let varioMs { d["v"] = varioMs }
        if let batteryPct { d["bat"] = batteryPct }
        return d
    }
}
