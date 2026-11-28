import SwiftUI

struct WindView: View {
    @ObservedObject var model: FlightModel

    var body: some View {
        let p = model.fresh ? model.packet : nil
        let wind = p.flatMap { $0.windOk ? $0 : nil }
        VStack(alignment: .leading, spacing: 4) {
            row("Wind km/h", wind.map { kmh($0.windMs) } ?? "--")
            row("Wind from", wind.map { String(format: "%.0f° ", $0.windFromDeg) + compass($0.windFromDeg) } ?? "--")
            row("Ground km/h", p.flatMap { $0.speedOk ? kmh($0.groundSpeedMs) : nil } ?? "--")
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal)
    }

    private func row(_ title: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(title).font(.caption2).foregroundStyle(.secondary)
            Text(value).font(.system(size: 30, weight: .semibold, design: .rounded)).monospacedDigit()
        }
    }

    private func kmh(_ ms: Double) -> String { String(format: "%.0f", ms * 3.6) }

    private func compass(_ deg: Double) -> String {
        ["N", "NE", "E", "SE", "S", "SW", "W", "NW"][Int((deg + 22.5) / 45) % 8]
    }
}
