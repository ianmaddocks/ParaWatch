import SwiftUI

@main
struct ParaWatchApp: App {
    @StateObject private var model = FlightModel()
    var body: some Scene {
        WindowGroup { ContentView(model: model, ble: model.ble, wifi: model.wifi) }
    }
}

struct ContentView: View {
    @ObservedObject var model: FlightModel
    @ObservedObject var ble: BleSource
    @ObservedObject var wifi: WifiSource

    var body: some View {
        Form {
            Section("Source") {
                Picker("Connect via", selection: $model.mode) {
                    ForEach(FlightModel.Mode.allCases) { Text($0.rawValue).tag($0) }
                }
                .pickerStyle(.segmented)

                if model.mode == .wifi {
                    TextField("Vario address", text: $wifi.host)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    Text("192.168.4.1 on the vario's own Wi-Fi, or paravario.local").font(.caption)
                }
                LabeledContent("Vario", value: model.mode == .ble ? ble.state : wifi.state)
                Text(model.watchState).foregroundStyle(.secondary)
            }
            Section("Now") {
                LabeledContent(model.mode == .ble ? "Height (above zero)" : "Height AGL", value: fmt(model.data.heightM, "m"))
                LabeledContent("Altitude MSL", value: fmt(model.data.altMslM, "m"))
                LabeledContent("Climb", value: fmt(model.data.varioMs, "m/s", 1))
                if let b = model.data.batteryPct { LabeledContent("Vario battery", value: "\(b)%") }
                if model.mode == .ble { Button("Zero height here") { model.zeroHeight() } }
            }
        }
    }

    private func fmt(_ v: Double?, _ unit: String, _ dp: Int = 0) -> String {
        guard let v else { return "—" }
        return String(format: "%.\(dp)f %@", v, unit)
    }
}
