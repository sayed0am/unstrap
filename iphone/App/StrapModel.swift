import Observation
import UnstrapShared

/// What the screen shows, filled in by the Kotlin side. All of it runs on the main thread.
@MainActor @Observable
final class StrapModel {
    private(set) var state: StrapState?
    private(set) var log: [String] = []

    @ObservationIgnored private var app: UnstrapApp!

    init() {
        app = UnstrapApp(keys: KeychainSafe(), screen: Listener(model: self))
    }

    /// Only in the simulator.
    var pretend: PretendControls? { app.pretend }

    var logFile: URL { URL(fileURLWithPath: UnstrapApp.companion.logPath) }

    func isKey(_ key: String) -> Bool { app.isKey(key: key) }
    func pair(_ key: String) { app.pair(key: key) }
    func forget() { app.forget() }
    func syncNow() { app.syncNow() }
    func setVisible(_ visible: Bool) { app.setVisible(visible: visible) }

    /// The Kotlin side calls it on the main thread.
    @MainActor private final class Listener: @MainActor Screen {
        private weak var model: StrapModel?

        init(model: StrapModel) { self.model = model }

        func show(state: StrapState) { model?.state = state }

        func add(line: String) {
            guard let model else { return }
            model.log.append(line)
            if model.log.count > 500 { model.log.removeFirst(100) }
        }
    }
}
