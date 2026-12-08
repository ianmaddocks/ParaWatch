import Combine
import CoreBluetooth
import Foundation

/// Connects the watch directly to the vario: no phone involved.
final class VarioLink: NSObject, ObservableObject, CBCentralManagerDelegate, CBPeripheralDelegate {
    // The vario advertises the UART service (FlyGaggle's feed); the watch service sits beside it.
    private static let advertised = CBUUID(string: "6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    private static let service = CBUUID(string: "7A1E0001-5D3B-4C8E-9F21-6B0A2D9C4E10")
    private static let dataChar = CBUUID(string: "7A1E0002-5D3B-4C8E-9F21-6B0A2D9C4E10")
    private static let commandChar = CBUUID(string: "7A1E0003-5D3B-4C8E-9F21-6B0A2D9C4E10")

    @Published private(set) var status = "Starting"
    var onPacket: ((WatchPacket) -> Void)?

    private var central: CBCentralManager!
    private var vario: CBPeripheral?
    private var command: CBCharacteristic?
    private var notAVario = Set<UUID>()     // other serial gadgets that advertise the same UART service

    override init() {
        super.init()
        central = CBCentralManager(delegate: self, queue: .main)
    }

    func setVarioMode(_ mode: Int) {
        guard let vario, let command else { return }
        vario.writeValue(Data([1, UInt8(mode)]), for: command, type: .withResponse)
    }

    /// The watch's time to the vario (command 3, UTC seconds as 4 bytes, little-endian): its GPS finds satellites sooner, and its
    /// flight log can start before the GPS has the time.
    private func sendTime() {
        guard let vario, let command else { return }
        let t = UInt32(truncatingIfNeeded: Int(Date().timeIntervalSince1970))
        let bytes: [UInt8] = [3, UInt8(t & 0xff), UInt8((t >> 8) & 0xff), UInt8((t >> 16) & 0xff), UInt8((t >> 24) & 0xff)]
        vario.writeValue(Data(bytes), for: command, type: .withResponse)
    }

    private func scan() {
        guard central.state == .poweredOn else { return }
        vario = nil
        command = nil
        status = "Searching"
        central.scanForPeripherals(withServices: [Self.advertised])
    }

    func centralManagerDidUpdateState(_ c: CBCentralManager) {
        switch c.state {
        case .poweredOn:
            notAVario.removeAll()
            scan()
        case .unauthorized: status = "Allow Bluetooth in Settings"
        default: status = "Bluetooth off"
        }
    }

    func centralManager(_ c: CBCentralManager, didDiscover p: CBPeripheral,
                        advertisementData: [String: Any], rssi: NSNumber) {
        guard !notAVario.contains(p.identifier) else { return }
        c.stopScan()
        vario = p
        p.delegate = self
        status = "Connecting"
        c.connect(p)
    }

    func centralManager(_ c: CBCentralManager, didConnect p: CBPeripheral) {
        status = "Connected"
        p.discoverServices([Self.service])
    }

    func centralManager(_ c: CBCentralManager, didFailToConnect p: CBPeripheral, error: Error?) { scan() }

    func centralManager(_ c: CBCentralManager, didDisconnectPeripheral p: CBPeripheral, error: Error?) {
        command = nil
        if notAVario.contains(p.identifier) {
            scan()
            status = "Update vario firmware?"
        } else {
            status = "Link lost"
            c.connect(p)        // stays pending until the vario is back
        }
    }

    func peripheral(_ p: CBPeripheral, didDiscoverServices error: Error?) {
        if error != nil {
            central.cancelPeripheralConnection(p)      // reconnects through didDisconnect
            return
        }
        guard let s = p.services?.first(where: { $0.uuid == Self.service }) else {
            // Not a vario, or old firmware: let go and look for another.
            notAVario.insert(p.identifier)
            central.cancelPeripheralConnection(p)
            return
        }
        p.discoverCharacteristics([Self.dataChar, Self.commandChar], for: s)
    }

    func peripheral(_ p: CBPeripheral, didDiscoverCharacteristicsFor s: CBService, error: Error?) {
        for c in s.characteristics ?? [] {
            if c.uuid == Self.dataChar { p.setNotifyValue(true, for: c) }
            if c.uuid == Self.commandChar { command = c }
        }
        sendTime()
    }

    func peripheral(_ p: CBPeripheral, didUpdateValueFor c: CBCharacteristic, error: Error?) {
        if let data = c.value, let packet = WatchPacket(data) { onPacket?(packet) }
    }
}
