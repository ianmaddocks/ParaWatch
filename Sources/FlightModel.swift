import Combine
import Foundation
import WatchKit

/// Holds the latest reading and the watch's own settings, and plays the haptics.
final class FlightModel: ObservableObject {
    @Published private(set) var packet: WatchPacket?
    @Published private(set) var fresh = false
    @Published private(set) var demoRunning = false

    @Published var hapticsOn: Bool { didSet { save(hapticsOn, "haptics") } }
    @Published var useFeet: Bool { didSet { save(useFeet, "feet") } }
    @Published var thresholdMs: Double { didSet { save(thresholdMs, "threshold"); apply() } }
    @Published var ceilingFt: Int { didSet { save(ceilingFt, "ceiling"); apply() } }

    let link = VarioLink()
    let workout = WorkoutKeeper()

    private var alert = ClimbAlert()
    private var monitor = LinkMonitor()
    private var timer: Timer?
    private var demoTimer: Timer?
    private var lastAudibleMode = 1
    private var now: TimeInterval { ProcessInfo.processInfo.systemUptime }

    init() {
        let d = UserDefaults.standard
        d.register(defaults: ["haptics": true, "feet": true, "threshold": 0.3, "ceiling": 50])
        hapticsOn = d.bool(forKey: "haptics")
        useFeet = d.bool(forKey: "feet")
        thresholdMs = d.double(forKey: "threshold")
        ceilingFt = d.integer(forKey: "ceiling")
        apply()
        lastAudibleMode = d.object(forKey: "lastAudibleMode") as? Int ?? 1
        link.onPacket = { [weak self] in self?.receiveFromVario($0) }
        timer = repeating(0.5) { [weak self] in self?.checkStale() }
    }

    var armed: Bool {
        guard fresh, hapticsOn, workout.running, let packet else { return false }
        return alert.isArmed(packet)
    }

    func testBuzz() { WKInterfaceDevice.current().play(.notification) }

    /// Off mutes the vario; on puts back the mode (auto or on) it last had.
    func setVarioAudio(_ on: Bool) { link.setVarioMode(on ? lastAudibleMode : 0) }

    // MARK: Demo flight (DemoFlight.swift): the real alert logic and haptics, fed with made-up readings.

    func startDemo() {
        guard !demoRunning, !(fresh && packet?.flying == true) else { return }
        resetReadings()
        demoRunning = true
        var step = 0
        demoTimer = repeating(DemoFlight.step) { [weak self] in
            guard let self else { return }
            guard let p = DemoFlight.packet(step: step) else { return self.stopDemo() }
            step += 1
            self.receive(p)
        }
    }

    func stopDemo() {
        guard demoRunning else { return }
        demoTimer?.invalidate()
        demoTimer = nil
        demoRunning = false
        resetReadings()
    }

    private func resetReadings() {
        alert = ClimbAlert()
        apply()
        monitor = LinkMonitor()
        packet = nil
        fresh = false
    }

    // MARK: Readings

    private func receiveFromVario(_ p: WatchPacket) {
        if demoRunning {
            guard p.flying else { return }
            stopDemo()          // a real flight always wins
        }
        if p.varioMode != 0, p.varioMode != lastAudibleMode {
            lastAudibleMode = p.varioMode
            save(p.varioMode, "lastAudibleMode")
        }
        receive(p)
    }

    private func receive(_ p: WatchPacket) {
        let time = now
        packet = p
        fresh = true
        monitor.received(flying: p.flying, time: time)
        if alert.update(p, time: time), hapticsOn { WKInterfaceDevice.current().play(.notification) }
    }

    private func checkStale() {
        guard !demoRunning else { return }
        let warn = monitor.check(time: now)
        if fresh != monitor.fresh { fresh = monitor.fresh }
        if warn, hapticsOn { WKInterfaceDevice.current().play(.failure) }
    }

    private func apply() {
        alert.settings.thresholdMs = thresholdMs
        alert.settings.ceilingM = Double(ceilingFt) * 0.3048
    }

    private func save(_ value: Any, _ key: String) { UserDefaults.standard.set(value, forKey: key) }

    /// Keeps firing while a list is being scrolled.
    private func repeating(_ interval: TimeInterval, _ work: @escaping () -> Void) -> Timer {
        let t = Timer(timeInterval: interval, repeats: true) { _ in work() }
        RunLoop.main.add(t, forMode: .common)
        return t
    }
}
