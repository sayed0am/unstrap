import SwiftUI
import UnstrapShared

/// The strap, its last syncs and what came from it. It answers one question in the morning: did the night arrive?
struct StrapScreen: View {
    @Environment(StrapModel.self) private var model
    @State private var forgetting = false

    var body: some View {
        if let state = model.state {
            List {
                Section { status(state) }
                Section("Last 24 hours") { day(state) }
                if !state.syncs.isEmpty {
                    Section("Syncs") { ForEach(Array(state.syncs.enumerated()), id: \.offset) { SyncRow(sync: $1) } }
                }
                if !state.received.isEmpty {
                    Section("From the strap") { ForEach(state.received, id: \.name) { KindRow(kind: $0) } }
                }
                if let pretend = model.pretend { PretendSection(pretend: pretend) }
                Section {
                    LogLink()
                    Button("Forget this strap", role: .destructive) { forgetting = true }
                }
            }
            .navigationTitle("unstrap")
            .navigationBarTitleDisplayMode(.inline)
            .confirmationDialog("Forget this strap?", isPresented: $forgetting, titleVisibility: .visible) {
                Button("Forget", role: .destructive) { model.forget() }
            } message: {
                Text("Its key and these numbers go from this iPhone. The strap keeps its own data.")
            }
        }
    }

    @ViewBuilder private func status(_ state: StrapState) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 8) {
                Circle().fill(state.stage == .connected ? Color.mint : .gray).frame(width: 10, height: 10)
                Text(title(state)).font(.title2.bold())
            }
            Text(detail(state)).foregroundStyle(.secondary)
        }
        .accessibilityElement(children: .combine)
        if state.stage == .connected {
            LabeledContent("Heart rate", value: state.bpm.map { "\($0) bpm" } ?? "No reading")
                .contentTransition(.numericText())
            LabeledContent("Battery", value: state.battery.map { "\($0)%\(state.charging ? ", charging" : "")" } ?? "Not known")
            LabeledContent("Firmware", value: state.firmware ?? "Not known")
        }
    }

    private func title(_ state: StrapState) -> String {
        switch state.stage {
        case .connected: "Connected"
        case .loggingIn: "Logging in"
        case .noBluetooth: state.bluetooth == .notAllowed ? "Bluetooth isn't allowed" : "Bluetooth is off"
        default: "Waiting for the strap"
        }
    }

    private func detail(_ state: StrapState) -> String {
        switch state.stage {
        case .connected, .loggingIn: "Amazfit Helio Strap"
        case .noBluetooth:
            state.bluetooth == .notAllowed ? "Allow it for unstrap in the iPhone's Settings." : "Turn it on to reach the strap."
        default: "It connects by itself when the strap is near and no other phone has it."
        }
    }

    @ViewBuilder private func day(_ state: StrapState) -> some View {
        LabeledContent("Minutes received", value: "\(state.dayMinutes.formatted()) of 1,440")
        if let last = state.lastMinute { LabeledContent("Up to", value: clock(last.int64Value)) }
        if let progress = state.syncProgress {
            ProgressView("Syncing", value: progress.doubleValue)
        } else {
            Button("Sync now") { model.syncNow() }.disabled(state.stage != .connected)
        }
    }
}

private struct SyncRow: View {
    let sync: SyncNote

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack {
                Text(clock(sync.at))
                Spacer()
                Text("\(sync.records.formatted()) \(sync.records == 1 ? "record" : "records") in \(sync.seconds) s").foregroundStyle(.secondary)
            }
            Text("\(reason), app \(sync.background ? "in the background" : "open")").font(.footnote).foregroundStyle(.secondary)
            if let problem = sync.problem { Text(problem).font(.footnote).foregroundStyle(.orange) }
        }
        .accessibilityElement(children: .combine)
    }

    private var reason: String {
        switch sync.why {
        case .asked: "You asked"
        case .opened: "App opened"
        case .connected: "Connected"
        case .catchUp: "Catching up"
        case .strapPing: "The strap asked"
        default: "The strap had something new"
        }
    }
}

private struct KindRow: View {
    let kind: ReceivedKind

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            LabeledContent(kind.name, value: kind.records.formatted())
            if let first = kind.first, let last = kind.last {
                Text("\(clock(first.int64Value)) to \(clock(last.int64Value))").font(.footnote).foregroundStyle(.secondary)
            }
        }
        .accessibilityElement(children: .combine)
    }
}

/// Moves the simulator's strap about, to see what the app does.
private struct PretendSection: View {
    let pretend: PretendControls
    @State private var near = true

    var body: some View {
        Section("Pretend strap") {
            Toggle("In reach", isOn: $near).onChange(of: near) { _, now in pretend.move(near: now) }
            Button("Sign of life") { pretend.ping() }
        }
    }
}

struct LogLink: View {
    @Environment(StrapModel.self) private var model

    var body: some View {
        NavigationLink("Log") {
            ScrollView {
                Text(model.log.joined(separator: "\n"))
                    .font(.caption2.monospaced())
                    .textSelection(.enabled)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding()
            }
            .defaultScrollAnchor(.bottom)
            .navigationTitle("Log")
            .toolbar { ShareLink(item: model.logFile) }
        }
    }
}

/// The day and the time, short.
private func clock(_ seconds: Int64) -> String {
    Date(timeIntervalSince1970: TimeInterval(seconds)).formatted(.dateTime.weekday(.abbreviated).hour().minute())
}
