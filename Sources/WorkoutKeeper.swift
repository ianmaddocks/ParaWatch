import HealthKit

/// A running workout session is what lets a watch app stay alive, keep Bluetooth data flowing and
/// play haptics with the wrist down. Nothing is saved to Health.
final class WorkoutKeeper: NSObject, ObservableObject, HKWorkoutSessionDelegate {
    @Published private(set) var running = false
    @Published private(set) var problem: String?

    private let store = HKHealthStore()
    private var session: HKWorkoutSession?

    func start() {
        guard session == nil else { return }
        store.requestAuthorization(toShare: [HKObjectType.workoutType()], read: []) { [weak self] _, error in
            DispatchQueue.main.async { self?.begin(error) }
        }
    }

    func stop() { session?.end() }

    private func begin(_ authError: Error?) {
        guard session == nil else { return }
        let config = HKWorkoutConfiguration()
        config.activityType = .other
        config.locationType = .outdoor
        do {
            let s = try HKWorkoutSession(healthStore: store, configuration: config)
            s.delegate = self
            s.startActivity(with: Date())
            session = s
            problem = nil
        } catch {
            problem = (authError ?? error).localizedDescription
        }
    }

    func workoutSession(_ workoutSession: HKWorkoutSession, didChangeTo toState: HKWorkoutSessionState,
                        from fromState: HKWorkoutSessionState, date: Date) {
        DispatchQueue.main.async {
            self.running = toState == .running
            if toState == .ended { self.session = nil }
        }
    }

    func workoutSession(_ workoutSession: HKWorkoutSession, didFailWithError error: Error) {
        DispatchQueue.main.async {
            self.running = false
            self.session = nil
            self.problem = error.localizedDescription
        }
    }
}
