import SwiftUI
import UnstrapShared

/// The first screen: the strap's key goes in, and the search starts.
struct PairScreen: View {
    @Environment(StrapModel.self) private var model
    @State private var key = ""

    private var looking: Bool { model.state?.stage == .looking }

    var body: some View {
        List {
            Section {} header: {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Pair your strap").font(.largeTitle.bold()).foregroundStyle(Color.white)
                    Text("First disconnect the strap in unstrap on your other phone. It can only be linked to one phone at a time.")
                        .font(.body)
                }
                .textCase(nil)
            }
            if model.state?.stage == .refused {
                Section {
                    Label("The strap didn't accept this key. Copy the current one from the Zepp account page in unstrap.", systemImage: "exclamationmark.triangle")
                        .foregroundStyle(.orange)
                }
            }
            Section {
                SecureField("Paste the strap's key", text: $key)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .disabled(looking)
                if looking {
                    HStack {
                        Text("Looking for the strap")
                        Spacer()
                        ProgressView()
                    }
                    Button("Stop", role: .cancel) { model.forget() }
                } else {
                    Button("Pair") { model.pair(key) }.disabled(!model.isKey(key))
                }
            } footer: {
                Text("32 letters and digits. It stays in this iPhone's Keychain.")
            }
            if let pretend = model.pretend, !looking {
                Section {
                    Button("Use the pretend strap") { model.pair(pretend.key) }
                    NavigationLink("Screens with made up readings") { SampleScreens(pretend: pretend) }
                } footer: {
                    Text("The simulator has no Bluetooth, so this strap is made up, and so are its readings.")
                }
            }
            Section { LogLink() }
        }
        .navigationTitle("unstrap")
        .navigationBarTitleDisplayMode(.inline)
    }
}
