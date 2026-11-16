import Foundation

/// Polls the vario's web API (src/comms/WebUi.cpp). GET /api/status returns "agl" (true height
/// above ground, which the BLE feed doesn't carry), "altMsl", "vario" and "flying".
/// Reachable at 192.168.4.1 when the phone is on the vario's own AP, or "paravario.local" (mDNS)
/// when the vario has joined the same network.
@MainActor
final class WifiSource: ObservableObject {
    @Published var state = "Idle"
    @Published var host = "192.168.4.1"
    /// agl (m), altitude MSL (m), vario (m/s)
    var onUpdate: ((Double?, Double?, Double?) -> Void)?

    private var task: Task<Void, Never>?
    private let session: URLSession = {
        let c = URLSessionConfiguration.ephemeral
        c.timeoutIntervalForRequest = 2
        c.waitsForConnectivity = false
        return URLSession(configuration: c)
    }()

    private struct Status: Decodable {
        let agl: Double?
        let altMsl: Double?
        let vario: Double?
        let flying: Bool?
    }

    func start(intervalS: Double = 1) {
        stop()
        task = Task { [weak self] in
            while !Task.isCancelled {
                await self?.poll()
                try? await Task.sleep(for: .seconds(intervalS))
            }
        }
    }

    func stop() { task?.cancel(); task = nil; state = "Idle" }

    private func poll() async {
        guard let url = URL(string: "http://\(host)/api/status") else { state = "Bad address"; return }
        do {
            let (data, _) = try await session.data(from: url)
            let s = try JSONDecoder().decode(Status.self, from: data)
            state = "Connected"
            onUpdate?(s.agl, s.altMsl, s.vario)
        } catch {
            state = "No reply from \(host)"
        }
    }
}
