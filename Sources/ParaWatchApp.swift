import SwiftUI

@main
struct ParaWatchApp: App {
    @StateObject private var model = FlightModel()

    var body: some Scene {
        WindowGroup {
            // Swipe left: altitude -> wind and speed -> switches.
            TabView {
                AltitudeView(model: model, link: model.link, workout: model.workout)
                WindView(model: model)
                ControlsView(model: model, workout: model.workout)
            }
            .tabViewStyle(.page)
            .onAppear { model.workout.start() }
        }
    }
}
