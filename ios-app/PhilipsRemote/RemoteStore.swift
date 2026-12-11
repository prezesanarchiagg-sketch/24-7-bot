import SwiftUI
import UIKit

/// App state: the connected TV, pairing, and every button action.
@MainActor
final class RemoteStore: ObservableObject {
    enum Status { case unknown, ok, error }

    @Published private(set) var config: TVConfig?
    @Published var status: Status = .unknown
    @Published var toast: String?
    @Published var volume: Int?
    @Published var muted = false
    @Published var apps: [TVApp] = []
    @Published var appsError: String?
    @Published var pending: PendingPairing?
    @Published var busy = false
    @Published var setupMessage: String?
    @Published var foundTVs: [FoundTV] = []

    private let client = TVClient()
    private var ambilightOn = true
    private var toastTask: Task<Void, Never>?
    private let haptic = UIImpactFeedbackGenerator(style: .light)

    private static let configKey = "tvConfig"
    private static let passwordKey = "tvPassword"

    var isConfigured: Bool { config != nil }

    init() {
        if let data = UserDefaults.standard.data(forKey: Self.configKey),
           let cfg = try? JSONDecoder().decode(TVConfig.self, from: data) {
            config = cfg
            client.config = cfg
            client.password = Keychain.get(Self.passwordKey)
        }
        haptic.prepare()
    }

    private func save(_ cfg: TVConfig?, password: String?) {
        config = cfg
        client.config = cfg
        client.password = password
        if let cfg = cfg, let data = try? JSONEncoder().encode(cfg) {
            UserDefaults.standard.set(data, forKey: Self.configKey)
        } else {
            UserDefaults.standard.removeObject(forKey: Self.configKey)
        }
        Keychain.set(password, for: Self.passwordKey)
    }

    func show(_ text: String) {
        toast = text
        toastTask?.cancel()
        toastTask = Task {
            try? await Task.sleep(nanoseconds: 2_500_000_000)
            if !Task.isCancelled { toast = nil }
        }
    }

    private func run(_ action: @escaping @MainActor () async throws -> Void) {
        Task {
            do {
                try await action()
                status = .ok
            } catch {
                status = .error
                show(error.localizedDescription)
            }
        }
    }

    // MARK: - Buttons

    func press(_ key: String) {
        haptic.impactOccurred()
        guard isConfigured else { show("Set up your TV in Settings first"); return }
        run {
            try await self.client.call("POST", "input/key", ["key": key])
            if key.hasPrefix("Volume") || key == "Mute" { await self.refreshVolume() }
        }
    }

    func refreshVolume() async {
        guard let v = try? await client.call("GET", "audio/volume") else { return }
        volume = (v["current"] as? NSNumber)?.intValue
        muted = (v["muted"] as? Bool) ?? false
    }

    func sendText(_ text: String) {
        run { for ch in text { try await self.client.call("POST", "input/key", ["unicode": String(ch)]) } }
    }

    func power() {
        haptic.impactOccurred(intensity: 1)
        guard let cfg = config else { show("Set up your TV in Settings first"); return }
        Task {
            let state = (try? await client.call("GET", "powerstate"))?["powerstate"] as? String
            if state == "On" {
                do {
                    try await client.call("POST", "input/key", ["key": "Standby"])
                    show("TV going to standby")
                } catch { show(error.localizedDescription) }
            } else {
                if let mac = cfg.mac, !mac.isEmpty { WakeOnLan.send(mac: mac, tvIP: cfg.ip) }
                _ = try? await client.call("POST", "powerstate", ["powerstate": "On"])
                show("Turning TV on…")
            }
        }
    }

    func toggleAmbilight() {
        haptic.impactOccurred()
        ambilightOn.toggle()
        let on = ambilightOn
        run {
            try await self.client.call("POST", "ambilight/power", ["power": on ? "On" : "Off"])
            self.show("Ambilight \(on ? "on" : "off")")
        }
    }

    // MARK: - Apps

    func loadApps() async {
        guard isConfigured else { appsError = "Set up your TV in Settings first"; return }
        do {
            let data = try await client.call("GET", "applications")
            let list = (data["applications"] as? [[String: Any]]) ?? []
            apps = list.compactMap { a in
                guard a["intent"] != nil, let id = a["id"] as? String, let label = a["label"] as? String else { return nil }
                return TVApp(id: id, label: label)
            }.sorted { $0.label.localizedCaseInsensitiveCompare($1.label) == .orderedAscending }
            appsError = apps.isEmpty ? "Your TV didn't report any apps." : nil
        } catch {
            appsError = error.localizedDescription
        }
    }

    func launch(appID: String, label: String) {
        haptic.impactOccurred()
        run {
            let data = try await self.client.call("GET", "applications")
            let list = (data["applications"] as? [[String: Any]]) ?? []
            guard let app = list.first(where: { ($0["id"] as? String) == appID }), let intent = app["intent"] else {
                throw TVError.message("\(label) isn't installed on the TV")
            }
            try await self.client.call("POST", "activities/launch", ["intent": intent])
            self.show("Opening \(label)")
        }
    }

    /// Open an app by (part of) its name, e.g. "Netflix".
    func launch(named name: String) {
        haptic.impactOccurred()
        run {
            let data = try await self.client.call("GET", "applications")
            let list = (data["applications"] as? [[String: Any]]) ?? []
            guard let app = list.first(where: { (($0["label"] as? String) ?? "").localizedCaseInsensitiveContains(name) }),
                  let intent = app["intent"] else {
                throw TVError.message("\(name) isn't installed on the TV")
            }
            try await self.client.call("POST", "activities/launch", ["intent": intent])
            self.show("Opening \(app["label"] as? String ?? name)")
        }
    }

    // MARK: - Setup & pairing

    func discover() async {
        busy = true
        setupMessage = "Searching your Wi-Fi for Philips TVs…"
        foundTVs = []
        defer { busy = false }
        let candidates = await LocalNetwork.findTVCandidates()
        for ip in candidates {
            if let info = try? await client.detect(ip: ip) { foundTVs.append(FoundTV(ip: ip, name: info.name)) }
        }
        setupMessage = foundTVs.isEmpty
            ? "No TV found. Make sure it's on, and that Local Network access is allowed for this app in iPhone Settings. Or type the IP address."
            : "Tap your TV:"
    }

    func connect(ip rawIP: String) async {
        let ip = rawIP.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !ip.isEmpty else { setupMessage = "Enter the TV's IP address"; return }
        busy = true
        defer { busy = false }
        setupMessage = "Connecting…"
        do {
            let info = try await client.detect(ip: ip)
            if info.needsPairing {
                pending = try await client.startPairing(info)
                setupMessage = "A PIN is now showing on your TV. Type it below."
            } else {
                save(TVConfig(ip: ip, name: info.name, apiVersion: info.apiVersion, secure: false), password: nil)
                setupMessage = nil
                show("Connected to \(info.name)")
            }
        } catch {
            setupMessage = error.localizedDescription
        }
    }

    func pair(pin: String) async {
        guard let p = pending else { return }
        busy = true
        defer { busy = false }
        setupMessage = "Pairing…"
        do {
            let (cfg, pass) = try await client.finishPairing(p, pin: pin.trimmingCharacters(in: .whitespaces))
            pending = nil
            save(cfg, password: pass)
            setupMessage = nil
            status = .ok
            show("Connected to \(cfg.name) 🎉")
            await refreshVolume()
        } catch {
            setupMessage = error.localizedDescription
        }
    }

    func cancelPairing() {
        pending = nil
        setupMessage = nil
    }

    func setMac(_ mac: String) {
        guard var cfg = config else { return }
        cfg.mac = mac.trimmingCharacters(in: .whitespaces)
        save(cfg, password: client.password)
        show("Saved")
    }

    func forget() {
        save(nil, password: nil)
        apps = []
        status = .unknown
        volume = nil
    }
}

struct FoundTV: Hashable {
    var ip: String
    var name: String
}
