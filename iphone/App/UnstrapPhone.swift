import SwiftUI

@main
struct UnstrapPhone: App {
    @UIApplicationDelegateAdaptor private var delegate: AppDelegate
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            RootScreen()
                .environment(delegate.model)
                .preferredColorScheme(.dark)
                .tint(.mint)
        }
        .onChange(of: phase, initial: true) { _, now in
            if now == .active { delegate.model.setVisible(true) }
            if now == .background { delegate.model.setVisible(false) }
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    private(set) var model: StrapModel!

    /// Also runs when iOS starts the app in the background for the strap, with no window: the strap's side starts here.
    func application(
        _ application: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        model = StrapModel()
        return true
    }
}

struct RootScreen: View {
    @Environment(StrapModel.self) private var model

    var body: some View {
        NavigationStack {
            switch model.state?.stage {
            case nil: Color.black
            case .noStrap, .refused, .looking: PairScreen()
            default: StrapScreen()
            }
        }
    }
}
