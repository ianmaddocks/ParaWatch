import Foundation
import WatchKit

/// Holds the latest reading and the watch's own settings, and plays the haptics.
final class FlightModel: ObservableObject {
    @Published private(set) var packet: WatchPacket?
    @Published private(set) var fresh = false

    @Published var hapticsOn: Bool { didSet { save(hapticsOn, "haptics") } }
    @Published var useFeet: Bool { didSet { save(useFeet, "feet") } }
    @Published var thresholdMs: Double { didSet { save(thresholdMs, "threshold"); apply() } }
    @Published var ceilingFt: Int { didSet { save(ceilingFt, "ceiling"); apply() } }

    let link = VarioLink()
    let workout = WorkoutKeeper()

    private var alert = ClimbAlert()
    private var lastPacketAt: TimeInterval = 0
    private var warnedLost = true
    private var timer: Timer?

    private static let staleS = 2.0
    private var now: TimeInterval { ProcessInfo.processInfo.systemUptime }

    init() {
        let d = UserDefaults.standard
        d.register(defaults: ["haptics": true, "feet": true, "threshold": 0.3, "ceiling": 50])
        hapticsOn = d.bool(forKey: "haptics")
        useFeet = d.bool(forKey: "feet")
        thresholdMs = d.double(forKey: "threshold")
        ceilingFt = d.integer(forKey: "ceiling")
        apply()
        link.onPacket = { [weak self] in self?.receive($0) }
        timer = Timer.scheduledTimer(withTimeInterval: 0.5, repeats: true) { [weak self] _ in self?.checkStale() }
    }

    var armed: Bool {
        guard fresh, hapticsOn, workout.running, let packet else { return false }
        return alert.isArmed(packet)
    }

    func testBuzz() { WKInterfaceDevice.current().play(.notification) }

    private func apply() {
        alert.settings.thresholdMs = thresholdMs
        alert.settings.ceilingM = Double(ceilingFt) * 0.3048
    }

    private func save(_ value: Any, _ key: String) { UserDefaults.standard.set(value, forKey: key) }

    private func receive(_ p: WatchPacket) {
        packet = p
        fresh = true
        lastPacketAt = now
        warnedLost = false
        if alert.update(p, time: lastPacketAt), hapticsOn { WKInterfaceDevice.current().play(.notification) }
    }

    /// Silence must not look like "no climb": say so once if the data stops in flight.
    private func checkStale() {
        guard fresh, now - lastPacketAt > Self.staleS else { return }
        fresh = false
        if hapticsOn, !warnedLost, packet?.flying == true {
            warnedLost = true
            WKInterfaceDevice.current().play(.failure)
        }
    }
}
