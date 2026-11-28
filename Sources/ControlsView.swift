import SwiftUI

struct ControlsView: View {
    @ObservedObject var model: FlightModel
    @ObservedObject var workout: WorkoutKeeper

    var body: some View {
        List {
            // Shows what the vario reports, so it only moves once the vario has really changed.
            Toggle("Vario audio", isOn: Binding(
                get: { (model.packet?.varioMode ?? 0) != 0 },
                set: { model.setVarioAudio($0) }))
                .disabled(!model.fresh || model.demoRunning)
            Toggle("Haptics", isOn: $model.hapticsOn)

            Picker("Climb trigger", selection: $model.thresholdMs) {
                ForEach([0.2, 0.3, 0.4, 0.5, 0.7, 1.0], id: \.self) { Text(String(format: "%.1f m/s", $0)).tag($0) }
            }
            Picker("Alert below", selection: $model.ceilingFt) {
                ForEach([30, 50, 75, 100], id: \.self) { Text("\($0) ft").tag($0) }
            }
            Toggle("Height in feet", isOn: $model.useFeet)
            Button("Test buzz") { model.testBuzz() }
            Button(model.demoRunning ? "Stop demo" : "Demo flight (20 s)") {
                if model.demoRunning { model.stopDemo() } else { model.startDemo() }
            }
            Button(workout.running ? "End session" : "Start session") {
                if workout.running { workout.stop() } else { workout.start() }
            }
            if let problem = workout.problem { Text(problem).font(.footnote).foregroundStyle(.orange) }
            if let p = model.packet { Text("Vario battery \(p.batteryPct)%").font(.footnote) }
        }
    }
}
