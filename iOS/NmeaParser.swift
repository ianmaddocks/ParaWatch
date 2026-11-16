import Foundation

/// Reassembles the vario's NUS byte stream into sentences (BleFeed.cpp sends them in MTU-sized
/// chunks, split on CR/LF like a serial port) and pulls out the fields we need.
/// Only sentences with a valid checksum are trusted.
struct NmeaParser {
    private var buffer = ""

    enum Sentence {
        case lk8ex1(altM: Double, varioMs: Double, batteryPct: Int?)   // $LK8EX1,pressPa,alt m,cm/s,temp,bat%
        case gga(altM: Double, fix: Bool)                              // $GPGGA field 9 = MSL alt
    }

    mutating func feed(_ data: Data) -> [Sentence] {
        buffer += String(decoding: data, as: UTF8.self)
        var out: [Sentence] = []
        while let r = buffer.rangeOfCharacter(from: .newlines) {
            let line = String(buffer[..<r.lowerBound]).trimmingCharacters(in: .whitespaces)
            buffer.removeSubrange(..<r.upperBound)
            if let s = Self.parse(line) { out.append(s) }
        }
        if buffer.count > 512 { buffer.removeAll() }   // junk guard
        return out
    }

    static func parse(_ line: String) -> Sentence? {
        guard line.hasPrefix("$"), let star = line.lastIndex(of: "*") else { return nil }
        let body = line[line.index(after: line.startIndex)..<star]
        let sum = body.utf8.reduce(UInt8(0), ^)
        guard UInt8(line[line.index(after: star)...], radix: 16) == sum else { return nil }
        let f = body.split(separator: ",", omittingEmptySubsequences: false).map(String.init)
        switch f.first {
        case "LK8EX1" where f.count >= 6:
            // 999999 pressure = no barometer fitted
            guard f[1] != "999999", let alt = Double(f[2]), let cms = Double(f[3]) else { return nil }
            return .lk8ex1(altM: alt, varioMs: cms / 100, batteryPct: Int(f[5]))
        case "GPGGA" where f.count >= 10:
            guard let alt = Double(f[9]) else { return nil }
            return .gga(altM: alt, fix: f[6] != "0")
        default:
            return nil
        }
    }
}
