import SwiftUI
import WatchConnectivity

@main
struct ParaWatchWatchApp: App {
    @StateObject private var link = PhoneLink()
    var body: some Scene { WindowGroup { HeightView(link: link) } }
}

/// Receives FlightData from the phone.
final class PhoneLink: NSObject, ObservableObject, WCSessionDelegate {
    @Published var data = FlightData()

    override init() {
        super.init()
        WCSession.default.delegate = self
        WCSession.default.activate()
    }

    private func apply(_ d: [String: Any]) {
        DispatchQueue.main.async { self.data = FlightData(dict: d) }
    }

    func session(_ s: WCSession, activationDidCompleteWith st: WCSessionActivationState, error: Error?) {
        apply(s.receivedApplicationContext)
    }
    func session(_ s: WCSession, didReceiveMessage m: [String: Any]) { apply(m) }
    func session(_ s: WCSession, didReceiveApplicationContext c: [String: Any]) { apply(c) }
}

/// Big, glanceable height with climb underneath. Greys out when data is stale.
struct HeightView: View {
    @ObservedObject var link: PhoneLink

    var body: some View {
        TimelineView(.periodic(from: .now, by: 1)) { ctx in
            let d = link.data
            let stale = ctx.date.timeIntervalSince(d.timestamp) > 5
            VStack(spacing: 2) {
                Text("HEIGHT").font(.caption2).foregroundStyle(.secondary)
                Text(d.heightM.map { String(format: "%.0f", $0) } ?? "—")
                    .font(.system(size: 64, weight: .bold, design: .rounded))
                    .minimumScaleFactor(0.5)
                    .monospacedDigit()
                Text("m").font(.caption)
                if let v = d.varioMs {
                    Text(String(format: "%+.1f m/s", v))
                        .font(.title3.monospacedDigit())
                        .foregroundStyle(v >= 0 ? .green : .red)
                }
                Text(stale ? "no data" : d.source).font(.caption2).foregroundStyle(stale ? .orange : .secondary)
            }
            .opacity(stale ? 0.4 : 1)
        }
    }
}
