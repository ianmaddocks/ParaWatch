import Foundation
import WatchConnectivity

/// Owns the data sources, turns readings into FlightData, and forwards it to the watch.
@MainActor
final class FlightModel: NSObject, ObservableObject, WCSessionDelegate {
    enum Mode: String, CaseIterable, Identifiable {
        case ble = "Bluetooth", wifi = "Wi-Fi (fallback)"   // BLE is primary; Wi-Fi only for testing/fallback
        var id: String { rawValue }
    }

    @Published var mode: Mode = .ble { didSet { restart() } }
    @Published private(set) var data = FlightData()
    @Published private(set) var watchState = "Watch: not paired"

    let ble = BleSource()
    let wifi = WifiSource()

    /// BLE carries only altitude MSL, so height = MSL minus a reference taken at the first
    /// reading after connecting (or when the pilot taps "Zero height here" on take-off).
    private var takeoffAltM: Double?
    private var lastSent = Date.distantPast

    override init() {
        super.init()
        ble.onUpdate = { [weak self] alt, vario, bat in
            Task { @MainActor in self?.ingestBle(alt: alt, vario: vario, bat: bat) }
        }
        wifi.onUpdate = { [weak self] agl, msl, vario in
            self?.publish(FlightData(height: agl, msl: msl, vario: vario, bat: nil, src: "Wi-Fi"))
        }
        if WCSession.isSupported() {
            WCSession.default.delegate = self
            WCSession.default.activate()
        }
        restart()
    }

    func zeroHeight() { takeoffAltM = data.altMslM }

    private func restart() {
        ble.stop(); wifi.stop(); takeoffAltM = nil
        switch mode {
        case .ble: ble.start()
        case .wifi: wifi.start()
        }
    }

    private func ingestBle(alt: Double, vario: Double?, bat: Int?) {
        if takeoffAltM == nil { takeoffAltM = alt }
        publish(FlightData(height: alt - (takeoffAltM ?? alt), msl: alt, vario: vario, bat: bat, src: "BLE"))
    }

    private func publish(_ d: FlightData) {
        data = d
        // The vario sends 1–10 Hz; ~2 Hz is plenty for a wrist and kinder to both batteries.
        guard Date().timeIntervalSince(lastSent) >= 0.5 else { return }
        lastSent = Date()
        let s = WCSession.default
        guard s.activationState == .activated, s.isPaired, s.isWatchAppInstalled else { return }
        if s.isReachable {
            s.sendMessage(d.toDict(), replyHandler: nil)
        } else {
            try? s.updateApplicationContext(d.toDict())   // latest value only, delivered when the watch app wakes
        }
    }

    // MARK: WCSessionDelegate

    nonisolated func session(_ s: WCSession, activationDidCompleteWith st: WCSessionActivationState, error: Error?) {
        Task { @MainActor in self.updateWatchState() }
    }
    nonisolated func sessionReachabilityDidChange(_ s: WCSession) {
        Task { @MainActor in self.updateWatchState() }
    }
    nonisolated func sessionWatchStateDidChange(_ s: WCSession) {
        Task { @MainActor in self.updateWatchState() }
    }
    nonisolated func sessionDidBecomeInactive(_ s: WCSession) {}
    nonisolated func sessionDidDeactivate(_ s: WCSession) { s.activate() }

    private func updateWatchState() {
        let s = WCSession.default
        watchState = !s.isPaired ? "Watch: not paired"
            : !s.isWatchAppInstalled ? "Watch: app not installed"
            : s.isReachable ? "Watch: live" : "Watch: background updates"
    }
}
