import SwiftUI

struct AltitudeView: View {
    @ObservedObject var model: FlightModel
    @ObservedObject var link: VarioLink
    @ObservedObject var workout: WorkoutKeeper

    var body: some View {
        VStack(spacing: 0) {
            Text(model.useFeet ? "AGL ft" : "AGL m").font(.headline).foregroundStyle(.secondary)
            Text(height)
                .font(.system(size: 76, weight: .bold, design: .rounded))
                .monospacedDigit()
                .lineLimit(1)
                .minimumScaleFactor(0.4)
                .opacity(model.fresh ? 1 : 0.35)
            if model.fresh, let p = model.packet, p.baroOk {
                Text(String(format: "%+.1f m/s", p.climbMs))
                    .font(.title3.monospacedDigit())
                    .foregroundStyle(p.climbMs >= 0 ? .green : .red)
            }
            Text(footer).font(.footnote).foregroundStyle(footerColour)
        }
    }

    private var height: String {
        guard model.fresh, let p = model.packet, p.aglOk else { return "--" }
        return String(format: "%.0f", model.useFeet ? p.aglM / 0.3048 : p.aglM)
    }

    /// The vario has a GPS module that has no position yet.
    private var gpsNotLocked: Bool {
        guard let p = model.packet else { return false }
        return p.gpsFitted && !p.gpsFix
    }

    private var footer: String {
        if model.demoRunning { return "DEMO - not real" }
        if !model.fresh { return link.status == "Connected" ? "No data" : link.status }
        if !workout.running { return "No session" }
        if gpsNotLocked { return "GPS not locked" }
        if model.armed { return "ALERT ARMED" }
        return model.hapticsOn ? "Connected" : "Haptics off"
    }

    private var footerColour: Color {
        if model.demoRunning || !model.fresh || !workout.running || gpsNotLocked || !model.hapticsOn { return .orange }
        return model.armed ? .yellow : .secondary
    }
}
