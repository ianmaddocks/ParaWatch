import CoreBluetooth
import Foundation

/// Subscribes to the vario's Nordic UART TX characteristic (see src/comms/BleFeed.cpp).
/// iOS shares one link per peripheral between apps, so this rides alongside FlyGaggle on the
/// same connection rather than using up the vario's second client slot.
final class BleSource: NSObject, ObservableObject, CBCentralManagerDelegate, CBPeripheralDelegate {
    static let nus = CBUUID(string: "6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    static let nusTx = CBUUID(string: "6E400003-B5A3-F393-E0A9-E50E24DCCA9E")

    @Published var state = "Idle"
    /// altitude MSL (m), vario (m/s), vario battery (%)
    var onUpdate: ((Double, Double?, Int?) -> Void)?

    private var central: CBCentralManager!
    private var vario: CBPeripheral?
    private var parser = NmeaParser()
    private var wanted = false

    override init() {
        super.init()
        central = CBCentralManager(delegate: self, queue: .main,
                                   options: [CBCentralManagerOptionRestoreIdentifierKey: "parawatch.central"])
    }

    func start() { wanted = true; connectOrScan() }

    func stop() {
        wanted = false
        central.stopScan()
        if let vario { central.cancelPeripheralConnection(vario) }   // only drops OUR use; FlyGaggle keeps its link
        state = "Idle"
    }

    private func connectOrScan() {
        guard wanted, central.state == .poweredOn else { return }
        // Already connected by another app (e.g. FlyGaggle)? Reuse that link.
        if let p = central.retrieveConnectedPeripherals(withServices: [Self.nus]).first {
            attach(p); return
        }
        state = "Scanning…"
        central.scanForPeripherals(withServices: [Self.nus])
    }

    private func attach(_ p: CBPeripheral) {
        central.stopScan()
        vario = p
        p.delegate = self
        state = "Connecting to \(p.name ?? "vario")…"
        central.connect(p)
    }

    // MARK: CBCentralManagerDelegate

    func centralManagerDidUpdateState(_ c: CBCentralManager) {
        if c.state == .poweredOn { connectOrScan() } else { state = "Bluetooth unavailable" }
    }

    func centralManager(_ c: CBCentralManager, willRestoreState dict: [String: Any]) {
        if let p = (dict[CBCentralManagerRestoredStatePeripheralsKey] as? [CBPeripheral])?.first {
            vario = p; p.delegate = self; wanted = true
        }
    }

    func centralManager(_ c: CBCentralManager, didDiscover p: CBPeripheral,
                        advertisementData: [String: Any], rssi: NSNumber) {
        attach(p)   // TODO: filter by name ("ParaVario…") if more than one vario may be around
    }

    func centralManager(_ c: CBCentralManager, didConnect p: CBPeripheral) {
        state = "Connected"
        p.discoverServices([Self.nus])
    }

    func centralManager(_ c: CBCentralManager, didDisconnectPeripheral p: CBPeripheral, error: Error?) {
        state = "Disconnected – waiting for vario"
        if wanted { central.connect(p) }   // pending connect: iOS completes it when the vario is back in range
    }

    func centralManager(_ c: CBCentralManager, didFailToConnect p: CBPeripheral, error: Error?) {
        state = "Connect failed"
        connectOrScan()
    }

    // MARK: CBPeripheralDelegate

    func peripheral(_ p: CBPeripheral, didDiscoverServices error: Error?) {
        p.services?.filter { $0.uuid == Self.nus }.forEach { p.discoverCharacteristics([Self.nusTx], for: $0) }
    }

    func peripheral(_ p: CBPeripheral, didDiscoverCharacteristicsFor s: CBService, error: Error?) {
        s.characteristics?.filter { $0.uuid == Self.nusTx }.forEach { p.setNotifyValue(true, for: $0) }
    }

    func peripheral(_ p: CBPeripheral, didUpdateValueFor ch: CBCharacteristic, error: Error?) {
        guard let data = ch.value else { return }
        for s in parser.feed(data) {
            if case let .lk8ex1(alt, vario, bat) = s { onUpdate?(alt, vario, bat) }
            // TODO: use .gga altitude as a fallback on varios without a barometer.
        }
    }
}
