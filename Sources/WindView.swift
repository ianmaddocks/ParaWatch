import SwiftUI

/// Wind relative to the direction of travel (up), drawn as a wind sock, with wind and ground speed.
struct WindView: View {
    @ObservedObject var model: FlightModel

    var body: some View {
        let p = model.fresh ? model.packet : nil
        let wind = p.flatMap { $0.windOk ? $0 : nil }
        let relative = p.flatMap { RelativeWind($0) }
        VStack(spacing: 2) {
            Image(systemName: "arrowtriangle.up.fill")      // you, travelling up the screen
                .font(.caption2)
                .foregroundStyle(.secondary)
            ZStack {
                Circle().stroke(.gray.opacity(0.4), lineWidth: 1)
                if let relative {
                    WindSock().rotationEffect(.degrees(relative.sockDeg))
                } else {
                    Text("--").font(.title).foregroundStyle(.secondary)
                }
            }
            .aspectRatio(1, contentMode: .fit)
            Text(relative?.label ?? (wind == nil ? "No wind yet" : "Not moving"))
                .font(.headline)
            HStack {
                value("Wind km/h", wind.map { kmh($0.windMs) })
                Spacer()
                value("Ground km/h", p.flatMap { $0.speedOk ? kmh($0.groundSpeedMs) : nil })
            }
        }
        .padding(.horizontal)
    }

    private func value(_ title: String, _ text: String?) -> some View {
        VStack(spacing: 0) {
            Text(text ?? "--").font(.system(size: 28, weight: .semibold, design: .rounded)).monospacedDigit()
            Text(title).font(.caption2).foregroundStyle(.secondary)
        }
    }

    private func kmh(_ ms: Double) -> String { String(format: "%.0f", ms * 3.6) }
}

/// A striped sock pointing up the screen: wide mouth at the bottom, narrow tail at the top.
struct WindSock: View {
    var body: some View {
        Canvas { context, size in
            let s = min(size.width, size.height)
            let mid = size.width / 2
            let mouthY = size.height / 2 + s * 0.38
            let length = s * 0.76
            let stripes = 5
            func halfWidth(_ f: Double) -> Double { s * (0.17 - 0.11 * f) }
            for i in 0..<stripes {
                let a = Double(i) / Double(stripes), b = Double(i + 1) / Double(stripes)
                var path = Path()
                path.move(to: CGPoint(x: mid - halfWidth(a), y: mouthY - length * a))
                path.addLine(to: CGPoint(x: mid + halfWidth(a), y: mouthY - length * a))
                path.addLine(to: CGPoint(x: mid + halfWidth(b), y: mouthY - length * b))
                path.addLine(to: CGPoint(x: mid - halfWidth(b), y: mouthY - length * b))
                path.closeSubpath()
                context.fill(path, with: .color(i % 2 == 0 ? .orange : .white))
            }
        }
    }
}
