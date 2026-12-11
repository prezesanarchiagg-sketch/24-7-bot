import SwiftUI

@main
struct PhilipsRemoteApp: App {
    @StateObject private var store = RemoteStore()

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(store)
                .preferredColorScheme(.dark)
        }
    }
}

struct ContentView: View {
    enum Tab { case remote, apps, settings }

    @EnvironmentObject var store: RemoteStore
    @State private var tab: Tab = .remote

    var body: some View {
        TabView(selection: $tab) {
            RemoteView(tab: $tab)
                .tabItem { Label("Remote", systemImage: "av.remote") }
                .tag(Tab.remote)
            AppsView()
                .tabItem { Label("Apps", systemImage: "square.grid.2x2") }
                .tag(Tab.apps)
            SettingsView()
                .tabItem { Label("Settings", systemImage: "gearshape") }
                .tag(Tab.settings)
        }
        .overlay(alignment: .top) {
            if let toast = store.toast {
                Text(toast)
                    .font(.subheadline.weight(.medium))
                    .padding(.horizontal, 16).padding(.vertical, 10)
                    .background(.ultraThinMaterial, in: Capsule())
                    .padding(.top, 4)
                    .transition(.move(edge: .top).combined(with: .opacity))
            }
        }
        .animation(.easeInOut(duration: 0.25), value: store.toast)
        .onAppear { if !store.isConfigured { tab = .settings } }
        .task { await store.refreshVolume() }
    }
}

// MARK: - Apps

struct AppsView: View {
    @EnvironmentObject var store: RemoteStore
    private let columns = [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)]

    var body: some View {
        NavigationStack {
            ScrollView {
                if let err = store.appsError, store.apps.isEmpty {
                    Text(err).foregroundStyle(.secondary).padding()
                }
                LazyVGrid(columns: columns, spacing: 12) {
                    ForEach(store.apps) { app in
                        Button { store.launch(appID: app.id, label: app.label) } label: {
                            Text(app.label)
                                .font(.body.weight(.medium))
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)
                                .frame(maxWidth: .infinity, minHeight: 60, alignment: .leading)
                                .padding(.horizontal, 14)
                                .background(RoundedRectangle(cornerRadius: 14).fill(Color(white: 0.16)))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(16)
            }
            .navigationTitle("Apps")
            .refreshable { await store.loadApps() }
            .task { if store.apps.isEmpty { await store.loadApps() } }
        }
    }
}

// MARK: - Settings / setup

struct SettingsView: View {
    @EnvironmentObject var store: RemoteStore
    @State private var ip = ""
    @State private var pin = ""
    @State private var mac = ""
    @State private var confirmForget = false

    var body: some View {
        NavigationStack {
            Form {
                if let cfg = store.config {
                    Section("Connected TV") {
                        LabeledContent("Name", value: cfg.name)
                        LabeledContent("IP address", value: cfg.ip)
                        LabeledContent("API", value: "JointSPACE v\(cfg.apiVersion)")
                    }
                    Section {
                        TextField("MAC address, e.g. 70:af:24:12:34:56", text: $mac)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                        Button("Save MAC address") { store.setMac(mac) }
                    } header: {
                        Text("Turning the TV on")
                    } footer: {
                        Text("On the TV, turn on Settings → Wireless & networks → Wired or Wi-Fi → “Switch on with Wi-Fi (WoL)”. Optionally add the TV's MAC address (shown in the TV's network settings).")
                    }
                    Section {
                        Button("Forget this TV", role: .destructive) { confirmForget = true }
                    }
                } else {
                    setupSections
                }
                Section("About") {
                    Text("Your iPhone controls the TV directly over Wi-Fi. Keep both on the same network.")
                        .font(.footnote).foregroundStyle(.secondary)
                }
            }
            .navigationTitle(store.config == nil ? "Connect TV" : "Settings")
            .onAppear { mac = store.config?.mac ?? "" }
            .confirmationDialog("Forget this TV? You will need to pair again.", isPresented: $confirmForget,
                                titleVisibility: .visible) {
                Button("Forget TV", role: .destructive) { store.forget() }
            }
        }
    }

    @ViewBuilder private var setupSections: some View {
        Section {
            Button {
                Task { await store.discover() }
            } label: {
                HStack {
                    Label("Find my TV", systemImage: "magnifyingglass")
                    Spacer()
                    if store.busy { ProgressView() }
                }
            }
            .disabled(store.busy)
            ForEach(store.foundTVs, id: \.ip) { tv in
                Button {
                    ip = tv.ip
                    Task { await store.connect(ip: tv.ip) }
                } label: {
                    Label("\(tv.name) — \(tv.ip)", systemImage: "tv")
                }
            }
        } header: {
            Text("1. Find your Philips TV")
        } footer: {
            Text("Turn the TV on first. If iPhone asks to allow Local Network access, tap Allow.")
        }

        Section {
            TextField("e.g. 192.168.1.50", text: $ip)
                .keyboardType(.decimalPad)
            Button("Connect") { Task { await store.connect(ip: ip) } }
                .disabled(store.busy)
        } header: {
            Text("…or type its IP address")
        } footer: {
            Text("On the TV: Settings → Wireless & networks → Wired or Wi-Fi → View network settings.")
        }

        if store.pending != nil {
            Section("2. Enter the PIN shown on the TV") {
                TextField("PIN", text: $pin)
                    .keyboardType(.numberPad)
                    .textContentType(.oneTimeCode)
                    .font(.title2.monospacedDigit())
                Button("Pair") { Task { await store.pair(pin: pin); pin = "" } }
                    .disabled(pin.isEmpty || store.busy)
                Button("Cancel", role: .cancel) { store.cancelPairing() }
            }
        }

        if let msg = store.setupMessage {
            Section { Text(msg).font(.callout) }
        }
    }
}
