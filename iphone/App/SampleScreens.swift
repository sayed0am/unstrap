import SwiftUI
import UnstrapShared

/// The screens both phones share, in the simulator with made up readings.
struct SampleScreens: View {
    let pretend: PretendControls

    var body: some View {
        Shared(pretend: pretend)
            .ignoresSafeArea()
            .toolbar(.hidden, for: .navigationBar)
    }

    private struct Shared: UIViewControllerRepresentable {
        let pretend: PretendControls

        func makeUIViewController(context: Context) -> UIViewController { pretend.screens() }
        func updateUIViewController(_ controller: UIViewController, context: Context) {}
    }
}
